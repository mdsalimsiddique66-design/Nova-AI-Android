package com.example.audio

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import com.example.data.model.detectLanguageCode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

private const val TAG = "NovaTtsController"

enum class TtsStatus {
    IDLE,
    PREPARING,
    PLAYING,
    PAUSED,
    ERROR,
}

data class VoiceOption(
    val name: String,
    val displayLabel: String,
    val languageTag: String,
    val languageDisplay: String,
    val isOffline: Boolean,
    val isHighQuality: Boolean,
)

data class TtsPlaybackState(
    val activeItemId: String? = null,
    val status: TtsStatus = TtsStatus.IDLE,
    val currentChunkText: String = "",
    val activeWord: String = "",
    val activeWordRange: IntRange? = null,
    val chunkIndex: Int = 0,
    val totalChunks: Int = 0,
    val detectedLanguageCode: String = "",
    val activeVoiceLabel: String = "",
    val missingLanguageWarning: String? = null,
    val errorMessage: String? = null,
) {
    val isActive: Boolean get() = status == TtsStatus.PLAYING || status == TtsStatus.PAUSED || status == TtsStatus.PREPARING
    val progress: Float get() = if (totalChunks <= 0) 0f else ((chunkIndex + 1).toFloat() / totalChunks).coerceIn(0f, 1f)
}

/**
 * Production Android TextToSpeech manager with:
 * - Sentence-chunked playback (unlimited length, true Pause/Resume, zero truncation)
 * - Word-level highlight callbacks via UtteranceProgressListener.onRangeStart (API 26+)
 * - Automatic language detection & highest-quality voice selection (including bn-BD / bn-IN)
 * - AudioManager audio focus handling (ducking background music cleanly)
 * - Streaming sentence queue mode with generation IDs for instant Live AI barge-in
 */
class NovaTtsController(context: Context) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private val _state = MutableStateFlow(TtsPlaybackState())
    val state: StateFlow<TtsPlaybackState> = _state.asStateFlow()

    private val _availableVoices = MutableStateFlow<List<VoiceOption>>(emptyList())
    val availableVoices: StateFlow<List<VoiceOption>> = _availableVoices.asStateFlow()

    private var engine: TextToSpeech? = null
    private var isEngineReady = false
    private var isInitializing = false
    private var pendingInitAction: (() -> Unit)? = null

    private var speed: Float = 1.0f
    private var pitch: Float = 1.0f
    private var preferredVoiceName: String = ""

    // Standard message playback queue
    private var activeItemId: String? = null
    private var chunks: List<SpeechChunk> = emptyList()
    private var currentChunkIdx: Int = 0
    private var currentLangCode: String = "en"
    private var isPaused: Boolean = false

    // Streaming Live mode state
    private var isLiveStreamMode: Boolean = false
    private var liveQueueFinishedCallback: (() -> Unit)? = null
    private val livePendingSentences = ArrayDeque<Pair<String, String>>() // (sentence, langCode)
    private var isLiveSpeakingUtterance = false
    private var liveStreamInputEnded = false

    // Monotonic session token prevents stale callbacks or overlapping utterances after barge-in
    private val generationCounter = AtomicLong(0L)

    private var audioFocusRequest: AudioFocusRequest? = null
    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT, -> {
                mainHandler.post {
                    if (_state.value.status == TtsStatus.PLAYING) {
                        if (isLiveStreamMode) stop() else pause()
                    }
                }
            }
        }
    }

    fun updateSettings(newSpeed: Float, newPitch: Float, newPreferredVoiceName: String) {
        speed = newSpeed.coerceIn(0.5f, 2.0f)
        pitch = newPitch.coerceIn(0.5f, 1.5f)
        preferredVoiceName = newPreferredVoiceName.trim()
        engine?.let { tts ->
            if (isEngineReady) {
                tts.setSpeechRate(speed)
                tts.setPitch(pitch)
            }
        }
    }

    /** Pre-warms TTS engine & loads installed device voices (safe to call lazily). */
    fun ensureInitialized(onReady: (() -> Unit)? = null) {
        if (isEngineReady && engine != null) {
            onReady?.invoke()
            return
        }
        if (onReady != null) pendingInitAction = onReady
        if (isInitializing) return
        isInitializing = true

        try {
            engine = TextToSpeech(appContext) { status ->
                mainHandler.post {
                    isInitializing = false
                    if (status == TextToSpeech.SUCCESS) {
                        isEngineReady = true
                        configureAudioAttributes()
                        attachProgressListener()
                        refreshAvailableVoices()
                        val action = pendingInitAction
                        pendingInitAction = null
                        action?.invoke()
                    } else {
                        isEngineReady = false
                        pendingInitAction = null
                        _state.value = TtsPlaybackState(
                            activeItemId = activeItemId,
                            status = TtsStatus.ERROR,
                            errorMessage = "Text-to-Speech engine failed to initialize on this device. Install Google Speech Recognition & Synthesis in Settings.",
                        )
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to create TextToSpeech", e)
            isInitializing = false
            pendingInitAction = null
            _state.value = TtsPlaybackState(
                status = TtsStatus.ERROR,
                errorMessage = "Text-to-Speech is unavailable on this device (${e.localizedMessage ?: "error"}).",
            )
        }
    }

    private fun configureAudioAttributes() {
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANT)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        engine?.setAudioAttributes(attrs)
    }

    private fun attachProgressListener() {
        engine?.setOnUtteranceProgressListener(
            object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    val token = parseGeneration(utteranceId) ?: return
                    mainHandler.post {
                        if (token != generationCounter.get()) return@post
                        if (isLiveStreamMode) {
                            _state.value = _state.value.copy(
                                status = TtsStatus.PLAYING,
                                errorMessage = null,
                            )
                        } else {
                            val idx = parseChunkIndex(utteranceId) ?: currentChunkIdx
                            val chunk = chunks.getOrNull(idx)
                            currentChunkIdx = idx
                            _state.value = _state.value.copy(
                                status = TtsStatus.PLAYING,
                                chunkIndex = idx,
                                currentChunkText = chunk?.text.orEmpty(),
                                activeWord = "",
                                activeWordRange = null,
                                errorMessage = null,
                            )
                        }
                    }
                }

                override fun onRangeStart(utteranceId: String?, start: Int, end: Int, frame: Int) {
                    val token = parseGeneration(utteranceId) ?: return
                    mainHandler.post {
                        if (token != generationCounter.get()) return@post
                        val currentText = _state.value.currentChunkText
                        if (start >= 0 && end > start && end <= currentText.length) {
                            val word = currentText.substring(start, end).trim()
                            _state.value = _state.value.copy(
                                activeWord = word,
                                activeWordRange = start until end,
                            )
                        }
                    }
                }

                override fun onDone(utteranceId: String?) {
                    val token = parseGeneration(utteranceId) ?: return
                    mainHandler.post {
                        if (token != generationCounter.get()) return@post
                        if (isLiveStreamMode) {
                            isLiveSpeakingUtterance = false
                            pumpNextLiveSentence(token)
                        } else if (!isPaused) {
                            val nextIdx = currentChunkIdx + 1
                            if (nextIdx < chunks.size) {
                                currentChunkIdx = nextIdx
                                speakCurrentChunk(token)
                            } else {
                                finishPlaybackCleanly()
                            }
                        }
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    handleUtteranceError(utteranceId, -1)
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    handleUtteranceError(utteranceId, errorCode)
                }
            },
        )
    }

    private fun handleUtteranceError(utteranceId: String?, errorCode: Int) {
        val token = parseGeneration(utteranceId) ?: return
        mainHandler.post {
            if (token != generationCounter.get()) return@post
            Log.w(TAG, "TTS utterance error code=$errorCode id=$utteranceId")
            abandonAudioFocus()
            if (isLiveStreamMode) {
                isLiveSpeakingUtterance = false
                livePendingSentences.clear()
                _state.value = _state.value.copy(
                    status = TtsStatus.ERROR,
                    errorMessage = "Speech playback failed (error $errorCode). Check your device TTS voice settings.",
                )
                val cb = liveQueueFinishedCallback
                liveQueueFinishedCallback = null
                cb?.invoke()
            } else {
                _state.value = _state.value.copy(
                    status = TtsStatus.ERROR,
                    errorMessage = "Unable to play speech (code $errorCode). Try installing voice data in Settings.",
                )
            }
        }
    }

    fun refreshAvailableVoices() {
        val tts = engine ?: return
        if (!isEngineReady) return
        try {
            val rawVoices = tts.voices.orEmpty()
            val mapped = rawVoices
                .filter { v ->
                    val features = v.features.orEmpty()
                    !features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)
                }
                .sortedWith(
                    compareBy<Voice>(
                        { voicePriorityBucket(it.locale.language) },
                        { it.locale.displayLanguage },
                        { -it.quality },
                        { it.isNetworkConnectionRequired },
                    ),
                )
                .map { v ->
                    val tag = v.locale.toLanguageTag()
                    val langDisplay = v.locale.getDisplayName(Locale.getDefault())
                    val shortId = v.name.substringAfterLast("-").take(10)
                    val qualityBadge = if (v.quality >= Voice.QUALITY_HIGH) "HD" else "Std"
                    val offlineBadge = if (!v.isNetworkConnectionRequired) "Offline" else "Online"
                    VoiceOption(
                        name = v.name,
                        displayLabel = "$langDisplay · $shortId ($qualityBadge, $offlineBadge)",
                        languageTag = tag,
                        languageDisplay = langDisplay,
                        isOffline = !v.isNetworkConnectionRequired,
                        isHighQuality = v.quality >= Voice.QUALITY_HIGH,
                    )
                }
                .distinctBy { it.name }
            _availableVoices.value = mapped
        } catch (e: Exception) {
            Log.w(TAG, "Could not enumerate TTS voices", e)
        }
    }

    private fun voicePriorityBucket(lang: String): Int = when (lang.lowercase()) {
        "bn" -> 0
        "en" -> 1
        "hi" -> 2
        "ar", "ur" -> 3
        else -> 4
    }

    /** Toggles Play / Pause / Resume for a given message or item ID. */
    fun toggleSpeakMessage(itemId: String, rawText: String) {
        val current = _state.value
        if (current.activeItemId == itemId) {
            when (current.status) {
                TtsStatus.PLAYING, TtsStatus.PREPARING -> { pause(); return }
                TtsStatus.PAUSED -> { resume(); return }
                else -> Unit
            }
        }
        speakText(itemId, rawText)
    }

    /** Speaks complete Markdown or plain text from the start with auto language detection. */
    fun speakText(itemId: String, rawText: String, overrideLangCode: String? = null) {
        val builtChunks = SpeechTextProcessor.splitIntoSpeechChunks(rawText)
        if (builtChunks.isEmpty()) {
            _state.value = TtsPlaybackState(
                activeItemId = itemId,
                status = TtsStatus.ERROR,
                errorMessage = "Nothing readable to speak in this message.",
            )
            return
        }

        val token = generationCounter.incrementAndGet()
        isLiveStreamMode = false
        livePendingSentences.clear()
        liveQueueFinishedCallback = null
        isPaused = false
        activeItemId = itemId
        chunks = builtChunks
        currentChunkIdx = 0
        currentLangCode = (overrideLangCode?.takeIf { it.isNotBlank() && it != "auto" })
            ?: detectLanguageCode(builtChunks.joinToString(" ") { it.text })

        _state.value = TtsPlaybackState(
            activeItemId = itemId,
            status = TtsStatus.PREPARING,
            currentChunkText = builtChunks.first().text,
            chunkIndex = 0,
            totalChunks = builtChunks.size,
            detectedLanguageCode = currentLangCode,
        )

        ensureInitialized {
            if (token != generationCounter.get()) return@ensureInitialized
            engine?.stop()
            val voiceResult = selectBestVoiceForLanguage(currentLangCode)
            requestAudioFocus()
            _state.value = _state.value.copy(
                activeVoiceLabel = voiceResult.voiceLabel,
                missingLanguageWarning = voiceResult.missingWarning,
            )
            speakCurrentChunk(token)
        }
    }

    fun pause() {
        val current = _state.value
        if (current.status != TtsStatus.PLAYING && current.status != TtsStatus.PREPARING) return
        if (isLiveStreamMode) {
            stop()
            return
        }
        generationCounter.incrementAndGet()
        isPaused = true
        engine?.stop()
        abandonAudioFocus()
        _state.value = current.copy(status = TtsStatus.PAUSED)
    }

    fun resume() {
        val current = _state.value
        if (current.status != TtsStatus.PAUSED || chunks.isEmpty()) return
        val token = generationCounter.incrementAndGet()
        isPaused = false
        ensureInitialized {
            if (token != generationCounter.get()) return@ensureInitialized
            selectBestVoiceForLanguage(currentLangCode)
            requestAudioFocus()
            speakCurrentChunk(token)
        }
    }

    /** Immediately halts all speech and clears queue (used by Stop and Live barge-in). */
    fun stop() {
        generationCounter.incrementAndGet()
        isPaused = false
        isLiveStreamMode = false
        isLiveSpeakingUtterance = false
        liveStreamInputEnded = false
        livePendingSentences.clear()
        liveQueueFinishedCallback = null
        activeItemId = null
        chunks = emptyList()
        currentChunkIdx = 0
        try {
            engine?.stop()
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping TTS", e)
        }
        abandonAudioFocus()
        _state.value = TtsPlaybackState()
    }

    // ---- Progressive Streaming Mode for Nova Live Assistant ----

    fun startLiveStreamSession(onAllSpoken: () -> Unit): Long {
        val token = generationCounter.incrementAndGet()
        isPaused = false
        isLiveStreamMode = true
        isLiveSpeakingUtterance = false
        liveStreamInputEnded = false
        livePendingSentences.clear()
        liveQueueFinishedCallback = onAllSpoken
        activeItemId = "nova_live"
        try {
            engine?.stop()
        } catch (_: Exception) {}
        _state.value = TtsPlaybackState(activeItemId = "nova_live", status = TtsStatus.PREPARING)
        return token
    }

    fun enqueueLiveSentence(sessionToken: Long, sentence: String, languageCode: String) {
        val clean = sentence.trim()
        if (clean.isEmpty()) return
        mainHandler.post {
            if (sessionToken != generationCounter.get() || !isLiveStreamMode) return@post
            livePendingSentences.addLast(clean to languageCode)
            if (!isLiveSpeakingUtterance) {
                pumpNextLiveSentence(sessionToken)
            }
        }
    }

    fun markLiveStreamInputComplete(sessionToken: Long) {
        mainHandler.post {
            if (sessionToken != generationCounter.get() || !isLiveStreamMode) return@post
            liveStreamInputEnded = true
            if (!isLiveSpeakingUtterance && livePendingSentences.isEmpty()) {
                val cb = liveQueueFinishedCallback
                liveQueueFinishedCallback = null
                finishPlaybackCleanly()
                cb?.invoke()
            }
        }
    }

    private fun pumpNextLiveSentence(sessionToken: Long) {
        if (sessionToken != generationCounter.get() || !isLiveStreamMode) return
        val next = livePendingSentences.removeFirstOrNull()
        if (next == null) {
            if (liveStreamInputEnded) {
                val cb = liveQueueFinishedCallback
                liveQueueFinishedCallback = null
                finishPlaybackCleanly()
                cb?.invoke()
            }
            return
        }
        val (sentence, langCode) = next
        isLiveSpeakingUtterance = true
        val resolvedLang = if (langCode.isBlank() || langCode == "auto") detectLanguageCode(sentence) else langCode

        ensureInitialized {
            if (sessionToken != generationCounter.get() || !isLiveStreamMode) return@ensureInitialized
            val voiceRes = selectBestVoiceForLanguage(resolvedLang)
            requestAudioFocus()
            _state.value = _state.value.copy(
                activeItemId = "nova_live",
                status = TtsStatus.PLAYING,
                currentChunkText = sentence,
                activeWord = "",
                activeWordRange = null,
                detectedLanguageCode = resolvedLang,
                activeVoiceLabel = voiceRes.voiceLabel,
                missingLanguageWarning = voiceRes.missingWarning,
            )
            val tts = engine ?: return@ensureInitialized
            tts.setSpeechRate(speed)
            tts.setPitch(pitch)
            val utteranceId = "g${sessionToken}_live_${System.nanoTime()}"
            val params = Bundle().apply {
                putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_MUSIC)
            }
            val code = tts.speak(sentence, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
            if (code != TextToSpeech.SUCCESS) {
                handleUtteranceError(utteranceId, code)
            }
        }
    }

    private fun speakCurrentChunk(token: Long) {
        val tts = engine ?: return
        val chunk = chunks.getOrNull(currentChunkIdx) ?: run {
            finishPlaybackCleanly()
            return
        }
        tts.setSpeechRate(speed)
        tts.setPitch(pitch)
        val utteranceId = "g${token}_c${currentChunkIdx}"
        val params = Bundle().apply {
            putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_MUSIC)
        }
        _state.value = _state.value.copy(
            status = TtsStatus.PLAYING,
            chunkIndex = currentChunkIdx,
            totalChunks = chunks.size,
            currentChunkText = chunk.text,
            activeWord = "",
            activeWordRange = null,
        )
        val result = tts.speak(chunk.text, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
        if (result != TextToSpeech.SUCCESS) {
            handleUtteranceError(utteranceId, result)
        }
    }

    private fun finishPlaybackCleanly() {
        isLiveStreamMode = false
        isLiveSpeakingUtterance = false
        liveStreamInputEnded = false
        isPaused = false
        activeItemId = null
        chunks = emptyList()
        currentChunkIdx = 0
        abandonAudioFocus()
        _state.value = TtsPlaybackState()
    }

    private data class VoiceSelectionResult(
        val voiceLabel: String,
        val missingWarning: String?,
    )

    private fun selectBestVoiceForLanguage(langCode: String): VoiceSelectionResult {
        val tts = engine ?: return VoiceSelectionResult("Default", null)
        val baseLang = langCode.lowercase().substringBefore('-').ifBlank { "en" }

        val installedVoices = try {
            tts.voices.orEmpty().filter { v ->
                !v.features.orEmpty().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)
            }
        } catch (_: Exception) {
            emptyList()
        }

        // 1. Honor user's preferred voice if it matches this language
        if (preferredVoiceName.isNotBlank()) {
            val preferred = installedVoices.firstOrNull { it.name == preferredVoiceName }
            if (preferred != null && preferred.locale.language.equals(baseLang, ignoreCase = true)) {
                tts.voice = preferred
                return VoiceSelectionResult(
                    voiceLabel = preferred.locale.getDisplayName(Locale.getDefault()),
                    missingWarning = null,
                )
            }
        }

        // 2. Pick highest-quality installed voice matching the detected language (prefer bn-BD for Bengali)
        val matching = installedVoices.filter { it.locale.language.equals(baseLang, ignoreCase = true) }
        if (matching.isNotEmpty()) {
            val best = matching.sortedWith(
                compareByDescending<Voice> { it.quality }
                    .thenBy { it.isNetworkConnectionRequired }
                    .thenBy {
                        if (baseLang == "bn" && it.locale.country.equals("BD", ignoreCase = true)) 0 else 1
                    },
            ).first()
            tts.voice = best
            return VoiceSelectionResult(
                voiceLabel = best.locale.getDisplayName(Locale.getDefault()),
                missingWarning = null,
            )
        }

        // 3. Fallback via setLanguage with regional candidates
        val candidateLocales = when (baseLang) {
            "bn" -> listOf(Locale("bn", "BD"), Locale("bn", "IN"), Locale("bn"))
            "hi" -> listOf(Locale("hi", "IN"), Locale("hi"))
            "en" -> listOf(Locale.US, Locale.UK, Locale.ENGLISH)
            "ar" -> listOf(Locale("ar", "SA"), Locale("ar"))
            "zh" -> listOf(Locale.SIMPLIFIED_CHINESE, Locale.CHINESE)
            else -> listOf(Locale.forLanguageTag(langCode), Locale(baseLang))
        }
        for (loc in candidateLocales) {
            val res = tts.setLanguage(loc)
            if (res == TextToSpeech.LANG_AVAILABLE ||
                res == TextToSpeech.LANG_COUNTRY_AVAILABLE ||
                res == TextToSpeech.LANG_COUNTRY_VAR_AVAILABLE
            ) {
                return VoiceSelectionResult(
                    voiceLabel = loc.getDisplayName(Locale.getDefault()),
                    missingWarning = null,
                )
            }
        }

        // 4. Language pack missing — gracefully fall back to device default & surface actionable note
        val missingName = Locale(baseLang).getDisplayLanguage(Locale.getDefault())
            .replaceFirstChar { it.uppercase() }
        val fallback = Locale.getDefault()
        tts.setLanguage(fallback)
        return VoiceSelectionResult(
            voiceLabel = "${fallback.displayLanguage} (fallback)",
            missingWarning = "$missingName voice pack isn't installed on this device. Tap Install Voice to download it.",
        )
    }

    private fun requestAudioFocus() {
        val am = audioManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANT)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(attrs)
                .setOnAudioFocusChangeListener(focusChangeListener)
                .build()
            audioFocusRequest = req
            am.requestAudioFocus(req)
        } else {
            @Suppress("DEPRECATION")
            am.requestAudioFocus(
                focusChangeListener,
                AudioManager.STREAM_MUSIC,
                AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK,
            )
        }
    }

    private fun abandonAudioFocus() {
        val am = audioManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            audioFocusRequest?.let { am.abandonAudioFocusRequest(it) }
            audioFocusRequest = null
        } else {
            @Suppress("DEPRECATION")
            am.abandonAudioFocus(focusChangeListener)
        }
    }

    fun dismissWarning() {
        _state.value = _state.value.copy(missingLanguageWarning = null, errorMessage = null)
    }

    fun shutdown() {
        stop()
        try {
            engine?.shutdown()
        } catch (e: Exception) {
            Log.w(TAG, "Error shutting down TTS", e)
        }
        engine = null
        isEngineReady = false
        isInitializing = false
    }

    private fun parseGeneration(utteranceId: String?): Long? {
        if (utteranceId == null || !utteranceId.startsWith("g")) return null
        val sep = utteranceId.indexOf('_')
        if (sep <= 1) return null
        return utteranceId.substring(1, sep).toLongOrNull()
    }

    private fun parseChunkIndex(utteranceId: String?): Int? {
        if (utteranceId == null) return null
        val marker = utteranceId.indexOf("_c")
        if (marker < 0) return null
        return utteranceId.substring(marker + 2).toIntOrNull()
    }

    companion object {
        /** Opens Android's official TTS voice pack installer (or TTS settings fallback). */
        fun openInstallTtsData(context: Context): Boolean {
            return try {
                val intent = Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                true
            } catch (_: Exception) {
                try {
                    val fallback = Intent("com.android.settings.TTS_SETTINGS").apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(fallback)
                    true
                } catch (_: Exception) {
                    false
                }
            }
        }
    }
}
