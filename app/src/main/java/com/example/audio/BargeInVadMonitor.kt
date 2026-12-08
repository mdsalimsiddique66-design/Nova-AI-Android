package com.example.audio

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.sqrt

private const val TAG = "BargeInVadMonitor"
private const val SAMPLE_RATE_HZ = 16_000
private const val FRAME_SAMPLES = 800 // 50ms @ 16kHz -> ~1.6KB buffer (Galaxy A13 friendly)
private const val STARTUP_GRACE_MS = 450L // Ignore initial TTS onset burst & speaker ramp
private const val CONSECUTIVE_SPEECH_FRAMES = 4 // ~200ms sustained voice to ignore clicks/coughs
private const val BASE_RMS_THRESHOLD = 1950.0 // Tuned to avoid self-echo while catching normal speech

/**
 * Lightweight on-device Voice Activity Detector using [AudioRecord] with
 * [MediaRecorder.AudioSource.VOICE_COMMUNICATION] plus hardware [AcousticEchoCanceler]
 * and [NoiseSuppressor] when available.
 *
 * Used strictly while Nova Live is speaking so the user can interrupt mid-sentence (barge-in).
 * Audio samples are processed transiently in RAM and immediately discarded — never stored or uploaded.
 */
class BargeInVadMonitor(
    private val context: Context,
    private val scope: CoroutineScope,
) {
    private var monitorJob: Job? = null

    fun start(
        onAmplitude: (Float) -> Unit,
        onBargeInDetected: () -> Unit,
    ) {
        stop()
        val hasPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPermission) return

        monitorJob = scope.launch(Dispatchers.IO) {
            var recorder: AudioRecord? = null
            var aec: AcousticEchoCanceler? = null
            var ns: NoiseSuppressor? = null
            try {
                // Brief grace period before sampling so initial TTS click doesn't self-trigger
                delay(STARTUP_GRACE_MS)
                if (!isActive) return@launch

                val minBuf = AudioRecord.getMinBufferSize(
                    SAMPLE_RATE_HZ,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                )
                if (minBuf == AudioRecord.ERROR || minBuf == AudioRecord.ERROR_BAD_VALUE) {
                    return@launch
                }
                val bufferBytes = maxOf(minBuf, FRAME_SAMPLES * 4)

                @Suppress("MissingPermission")
                recorder = AudioRecord(
                    MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                    SAMPLE_RATE_HZ,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufferBytes,
                )
                if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                    return@launch
                }

                val sessionId = recorder.audioSessionId
                if (AcousticEchoCanceler.isAvailable()) {
                    aec = AcousticEchoCanceler.create(sessionId)?.apply { enabled = true }
                }
                if (NoiseSuppressor.isAvailable()) {
                    ns = NoiseSuppressor.create(sessionId)?.apply { enabled = true }
                }
                val hasHardwareAec = aec?.enabled == true
                // Slightly higher threshold if device lacks hardware echo cancellation
                val minThreshold = if (hasHardwareAec) BASE_RMS_THRESHOLD else BASE_RMS_THRESHOLD * 1.45

                recorder.startRecording()
                val pcm = ShortArray(FRAME_SAMPLES)
                var noiseFloor = 450.0
                var calibrationFrames = 0
                var hotFrames = 0

                while (isActive) {
                    val read = recorder.read(pcm, 0, pcm.size)
                    if (read <= 0) {
                        delay(20L)
                        continue
                    }

                    var sumSq = 0.0
                    for (i in 0 until read) {
                        val s = pcm[i].toDouble()
                        sumSq += s * s
                    }
                    val rms = sqrt(sumSq / read)
                    val normalized = (rms / 6000.0).toFloat().coerceIn(0f, 1f)
                    onAmplitude(normalized)

                    // First 6 frames (~300ms) calibrate ambient room + speaker leakage floor
                    if (calibrationFrames < 6) {
                        noiseFloor = noiseFloor * 0.6 + rms * 0.4
                        calibrationFrames++
                        continue
                    }

                    val dynamicThreshold = maxOf(minThreshold, noiseFloor * 2.55)
                    if (rms > dynamicThreshold) {
                        hotFrames++
                        if (hotFrames >= CONSECUTIVE_SPEECH_FRAMES) {
                            Log.d(TAG, "Barge-in voice detected (rms=${rms.toInt()}, thresh=${dynamicThreshold.toInt()}, aec=$hasHardwareAec)")
                            onBargeInDetected()
                            break
                        }
                    } else {
                        hotFrames = (hotFrames - 1).coerceAtLeast(0)
                        // Slowly track background drift downward/upward
                        noiseFloor = noiseFloor * 0.94 + rms * 0.06
                    }
                }
            } catch (e: SecurityException) {
                Log.w(TAG, "Mic permission revoked during barge-in monitoring", e)
            } catch (e: Exception) {
                Log.w(TAG, "Barge-in VAD stopped: ${e.localizedMessage}")
            } finally {
                try { aec?.release() } catch (_: Exception) {}
                try { ns?.release() } catch (_: Exception) {}
                try {
                    if (recorder?.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                        recorder.stop()
                    }
                } catch (_: Exception) {}
                try { recorder?.release() } catch (_: Exception) {}
                onAmplitude(0f)
            }
        }
    }

    fun stop() {
        monitorJob?.cancel()
        monitorJob = null
    }
}
