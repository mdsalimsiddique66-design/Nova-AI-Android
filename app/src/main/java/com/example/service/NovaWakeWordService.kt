package com.example.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.audio.WakeWordMatcher
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

private const val TAG = "NovaWakeWordService"
private const val CHANNEL_ID = "nova_wake_word_channel"
private const val NOTIFICATION_ID = 4201

data class WakeWordTrigger(
    val matchedPhrase: String,
    val trailingCommand: String,
    val timestampMs: Long = System.currentTimeMillis(),
)

sealed interface WakeWordServiceStatus {
    data object Stopped : WakeWordServiceStatus
    data class Listening(val isOnDevice: Boolean) : WakeWordServiceStatus
    data object PausedForLive : WakeWordServiceStatus
    data class Unavailable(val reason: String) : WakeWordServiceStatus
}

object WakeWordEventBus {
    private val _status = MutableStateFlow<WakeWordServiceStatus>(WakeWordServiceStatus.Stopped)
    val status: StateFlow<WakeWordServiceStatus> = _status.asStateFlow()

    private val _triggers = MutableSharedFlow<WakeWordTrigger>(extraBufferCapacity = 2)
    val triggers: SharedFlow<WakeWordTrigger> = _triggers.asSharedFlow()

    internal fun updateStatus(newStatus: WakeWordServiceStatus) {
        _status.value = newStatus
    }

    internal fun emitTrigger(trigger: WakeWordTrigger) {
        _triggers.tryEmit(trigger)
    }
}

/**
 * Android 14-compliant microphone foreground service that listens for the "Hey Nova" wake phrase.
 *
 * Privacy & Play Policy guarantees:
 * - Only runs when explicitly enabled by the user while the app is in the foreground.
 * - Requires RECORD_AUDIO runtime permission and shows a persistent notification with a Stop button.
 * - Prefers Android's on-device SpeechRecognizer (API 31+) whenever installed.
 * - Never records, saves, or continuously uploads raw audio files.
 * - Pauses automatically while Nova Live Assistant owns the microphone.
 */
class NovaWakeWordService : Service() {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var usingOnDevice = false
    private var isPaused = false
    private var isDestroyed = false
    private var isListeningCycleActive = false
    private var lastTriggerMs = 0L
    private var consecutiveErrors = 0

    private val restartRunnable = Runnable {
        if (!isDestroyed && !isPaused) {
            beginListeningCycle()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopSelfCleanly(stoppedByUser = true)
                return START_NOT_STICKY
            }
            ACTION_PAUSE -> {
                isPaused = true
                mainHandler.removeCallbacks(restartRunnable)
                cancelCurrentRecognition()
                WakeWordEventBus.updateStatus(WakeWordServiceStatus.PausedForLive)
                return START_NOT_STICKY
            }
            ACTION_RESUME -> {
                isPaused = false
                consecutiveErrors = 0
                if (ensureForegroundStarted()) {
                    scheduleRestart(350L)
                }
                return START_NOT_STICKY
            }
            else -> {
                isPaused = false
                consecutiveErrors = 0
                if (!ensureForegroundStarted()) {
                    return START_NOT_STICKY
                }
                if (!initializeRecognizer()) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                scheduleRestart(250L)
                return START_NOT_STICKY
            }
        }
    }

    private fun ensureForegroundStarted(): Boolean {
        val hasMic = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasMic) {
            WakeWordEventBus.updateStatus(
                WakeWordServiceStatus.Unavailable("Microphone permission is required for Hey Nova. Use tap-to-activate instead."),
            )
            stopSelf()
            return false
        }

        createNotificationChannel()
        val notification = buildListeningNotification()
        return try {
            val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            } else {
                0
            }
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
            true
        } catch (e: Exception) {
            // On Android 14+, starting a microphone FGS from the background throws SecurityException/ForegroundServiceStartNotAllowedException
            Log.w(TAG, "Cannot start microphone foreground service", e)
            WakeWordEventBus.updateStatus(
                WakeWordServiceStatus.Unavailable("Android 14 requires starting Hey Nova while the app is open. Tap Live AI to activate."),
            )
            stopSelf()
            false
        }
    }

    private fun initializeRecognizer(): Boolean {
        if (recognizer != null) return true
        val created = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                SpeechRecognizer.isOnDeviceRecognitionAvailable(this)
            ) {
                usingOnDevice = true
                SpeechRecognizer.createOnDeviceSpeechRecognizer(this)
            } else if (SpeechRecognizer.isRecognitionAvailable(this)) {
                usingOnDevice = false
                SpeechRecognizer.createSpeechRecognizer(this)
            } else {
                null
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed creating SpeechRecognizer for wake word", e)
            null
        }

        if (created == null) {
            WakeWordEventBus.updateStatus(
                WakeWordServiceStatus.Unavailable("Device speech recognition service is unavailable. Use the tap-to-activate Live button instead."),
            )
            return false
        }

        created.setRecognitionListener(
            object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    isListeningCycleActive = true
                    WakeWordEventBus.updateStatus(WakeWordServiceStatus.Listening(isOnDevice = usingOnDevice))
                }
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {
                    isListeningCycleActive = false
                }
                override fun onPartialResults(partialResults: Bundle?) {
                    val candidates = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                    inspectCandidates(candidates)
                }
                override fun onResults(results: Bundle?) {
                    isListeningCycleActive = false
                    consecutiveErrors = 0
                    val candidates = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                    val matched = inspectCandidates(candidates)
                    if (!matched && !isPaused && !isDestroyed) {
                        scheduleRestart(650L)
                    }
                }
                override fun onError(error: Int) {
                    isListeningCycleActive = false
                    if (isPaused || isDestroyed) return
                    when (error) {
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                            WakeWordEventBus.updateStatus(
                                WakeWordServiceStatus.Unavailable("Microphone permission was revoked."),
                            )
                            stopSelf()
                        }
                        SpeechRecognizer.ERROR_NO_MATCH,
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT, -> {
                            // Normal silence window — gently cycle without burning CPU/battery
                            consecutiveErrors = 0
                            scheduleRestart(900L)
                        }
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> {
                            scheduleRestart(1800L)
                        }
                        else -> {
                            consecutiveErrors++
                            val backoffMs = when {
                                consecutiveErrors == 1 -> 1500L
                                consecutiveErrors == 2 -> 3000L
                                else -> 5500L
                            }
                            if (consecutiveErrors >= 6) {
                                WakeWordEventBus.updateStatus(
                                    WakeWordServiceStatus.Unavailable("Wake-word listening paused due to recognizer errors (code $error). Use tap-to-activate."),
                                )
                                stopSelf()
                            } else {
                                scheduleRestart(backoffMs)
                            }
                        }
                    }
                }
                override fun onEvent(eventType: Int, params: Bundle?) {}
            },
        )
        recognizer = created
        return true
    }

    private fun inspectCandidates(candidates: List<String>): Boolean {
        val now = System.currentTimeMillis()
        if (now - lastTriggerMs < 2500L) return false

        for (text in candidates) {
            val match = WakeWordMatcher.match(text)
            if (match != null) {
                lastTriggerMs = now
                Log.d(TAG, "Wake phrase matched: '${match.matchedPhrase}' trailing='${match.trailingCommand}'")
                isPaused = true
                mainHandler.removeCallbacks(restartRunnable)
                cancelCurrentRecognition()
                WakeWordEventBus.updateStatus(WakeWordServiceStatus.PausedForLive)
                WakeWordEventBus.emitTrigger(
                    WakeWordTrigger(
                        matchedPhrase = match.matchedPhrase,
                        trailingCommand = match.trailingCommand,
                        timestampMs = now,
                    ),
                )
                bringAppToLiveMode(match.trailingCommand)
                return true
            }
        }
        return false
    }

    private fun bringAppToLiveMode(trailingCommand: String) {
        try {
            val launchIntent = Intent(this, MainActivity::class.java).apply {
                action = ACTION_OPEN_LIVE_FROM_WAKE
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                putExtra(EXTRA_LAUNCH_LIVE, true)
                if (trailingCommand.isNotBlank()) {
                    putExtra(EXTRA_INITIAL_COMMAND, trailingCommand)
                }
            }
            startActivity(launchIntent)
        } catch (e: Exception) {
            // Android 10–14 background activity launch restrictions may defer opening until notification tap
            Log.w(TAG, "Could not launch activity directly from wake service (OS restriction)", e)
        }
    }

    private fun beginListeningCycle() {
        val rec = recognizer ?: run {
            if (!initializeRecognizer()) return
            recognizer ?: return
        }
        if (isListeningCycleActive || isPaused || isDestroyed) return
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && usingOnDevice) {
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            }
        }
        try {
            rec.startListening(intent)
            WakeWordEventBus.updateStatus(WakeWordServiceStatus.Listening(isOnDevice = usingOnDevice))
        } catch (e: Exception) {
            Log.w(TAG, "startListening threw error", e)
            scheduleRestart(2500L)
        }
    }

    private fun cancelCurrentRecognition() {
        isListeningCycleActive = false
        try {
            recognizer?.cancel()
        } catch (_: Exception) {}
    }

    private fun scheduleRestart(delayMs: Long) {
        mainHandler.removeCallbacks(restartRunnable)
        mainHandler.postDelayed(restartRunnable, delayMs)
    }

    private fun stopSelfCleanly(stoppedByUser: Boolean) {
        mainHandler.removeCallbacks(restartRunnable)
        cancelCurrentRecognition()
        if (stoppedByUser) {
            WakeWordEventBus.updateStatus(WakeWordServiceStatus.Stopped)
        }
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        isDestroyed = true
        mainHandler.removeCallbacks(restartRunnable)
        try {
            recognizer?.cancel()
            recognizer?.destroy()
        } catch (_: Exception) {}
        recognizer = null
        if (WakeWordEventBus.status.value !is WakeWordServiceStatus.Unavailable) {
            WakeWordEventBus.updateStatus(WakeWordServiceStatus.Stopped)
        }
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java) ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.wake_word_notif_channel),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.wake_word_notif_body)
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildListeningNotification(): Notification {
        val openLiveIntent = Intent(this, MainActivity::class.java).apply {
            action = ACTION_OPEN_LIVE_FROM_WAKE
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(EXTRA_LAUNCH_LIVE, true)
        }
        val openPending = PendingIntent.getActivity(
            this,
            101,
            openLiveIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stopIntent = Intent(this, NovaWakeWordService::class.java).apply { action = ACTION_STOP }
        val stopPending = PendingIntent.getService(
            this,
            102,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.wake_word_notif_title))
            .setContentText(getString(R.string.wake_word_notif_body))
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(openPending)
            .addAction(0, getString(R.string.action_stop), stopPending)
            .build()
    }

    companion object {
        const val ACTION_START = "com.shisai.chatbot.action.WAKE_START"
        const val ACTION_STOP = "com.shisai.chatbot.action.WAKE_STOP"
        const val ACTION_PAUSE = "com.shisai.chatbot.action.WAKE_PAUSE"
        const val ACTION_RESUME = "com.shisai.chatbot.action.WAKE_RESUME"
        const val ACTION_OPEN_LIVE_FROM_WAKE = "com.shisai.chatbot.action.OPEN_LIVE"
        const val EXTRA_LAUNCH_LIVE = "extra_launch_live"
        const val EXTRA_INITIAL_COMMAND = "extra_initial_command"

        fun start(context: Context): Boolean {
            return try {
                val intent = Intent(context, NovaWakeWordService::class.java).apply { action = ACTION_START }
                ContextCompat.startForegroundService(context, intent)
                true
            } catch (e: Exception) {
                Log.w(TAG, "Failed starting wake-word foreground service", e)
                WakeWordEventBus.updateStatus(
                    WakeWordServiceStatus.Unavailable("Could not start wake-word service: ${e.localizedMessage ?: "OS restriction"}."),
                )
                false
            }
        }

        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, NovaWakeWordService::class.java))
            } catch (_: Exception) {}
            WakeWordEventBus.updateStatus(WakeWordServiceStatus.Stopped)
        }

        fun pause(context: Context) {
            if (WakeWordEventBus.status.value is WakeWordServiceStatus.Listening) {
                try {
                    val intent = Intent(context, NovaWakeWordService::class.java).apply { action = ACTION_PAUSE }
                    context.startService(intent)
                } catch (_: Exception) {}
            }
        }

        fun resume(context: Context) {
            if (WakeWordEventBus.status.value is WakeWordServiceStatus.PausedForLive) {
                try {
                    val intent = Intent(context, NovaWakeWordService::class.java).apply { action = ACTION_RESUME }
                    ContextCompat.startForegroundService(context, intent)
                } catch (_: Exception) {}
            }
        }
    }
}
