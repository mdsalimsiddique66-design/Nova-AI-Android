package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.NovaTtsController
import com.example.audio.SpeechTextProcessor
import com.example.data.model.detectLanguageCode
import com.example.data.repository.NovaToolsAiRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong

enum class LivePhase {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING,
    MUTED,
    INTERRUPTED,
    RECONNECTING,
    ERROR,
}

data class LiveTurn(
    val id: String = UUID.randomUUID().toString(),
    val isUser: Boolean,
    val text: String,
    val languageCode: String,
    val interrupted: Boolean = false,
    val timestampMs: Long = System.currentTimeMillis(),
)

data class LiveUiState(
    val phase: LivePhase = LivePhase.IDLE,
    val transcript: List<LiveTurn> = emptyList(),
    val partialUserText: String = "",
    val liveCaptionText: String = "",
    val detectedLanguageCode: String = "en",
    val isSpeakerOn: Boolean = true,
    val isMuted: Boolean = false,
    val isUsingFallback: Boolean = false,
    val micAmplitude: Float = 0f,
    val errorMessage: String? = null,
    val canRetry: Boolean = false,
    val listenRequestId: Long = 0L,
)

/**
 * Coordinates real-time hands-free voice turns for Nova Live Assistant:
 * - Progressive sentence-by-sentence streaming TTS via [NovaTtsController]
 * - Monotonic turn tokens to prevent overlapping audio or stale callbacks
 * - Instant barge-in interruption preserving partial AI turns in conversation history
 */
class LiveAssistantViewModel(
    private val aiRepository: NovaToolsAiRepository = NovaToolsAiRepository(),
) : ViewModel() {

    private val _uiState = MutableStateFlow(LiveUiState())
    val uiState: StateFlow<LiveUiState> = _uiState.asStateFlow()

    private val turnToken = AtomicLong(0L)
    private var activeJob: Job? = null
    private var inProgressAiText = StringBuilder()
    private var inProgressAiLang: String = "en"
    private var lastTurnWasInterrupted: Boolean = false
    private var lastUserPrompt: String = ""

    fun onListeningStarted() {
        _uiState.update { state ->
            if (state.isMuted) state
            else state.copy(
                phase = LivePhase.LISTENING,
                partialUserText = "",
                errorMessage = null,
                canRetry = false,
            )
        }
    }

    fun onPartialSpeech(text: String) {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return
        val lang = detectLanguageCode(cleaned)
        _uiState.update { state ->
            state.copy(
                phase = if (state.isMuted) LivePhase.MUTED else LivePhase.LISTENING,
                partialUserText = cleaned,
                detectedLanguageCode = lang,
            )
        }
    }

    fun onAmplitudeChanged(amplitude: Float) {
        val clamped = amplitude.coerceIn(0f, 1f)
        _uiState.update { it.copy(micAmplitude = clamped) }
    }

    fun onSpeechSilenceOrIdle() {
        _uiState.update { state ->
            if (state.phase == LivePhase.LISTENING || state.phase == LivePhase.INTERRUPTED) {
                state.copy(
                    phase = if (state.isMuted) LivePhase.MUTED else LivePhase.IDLE,
                    partialUserText = "",
                    micAmplitude = 0f,
                )
            } else {
                state
            }
        }
    }

    fun onRecognizerError(message: String) {
        _uiState.update { state ->
            if (state.phase == LivePhase.THINKING || state.phase == LivePhase.SPEAKING) {
                state
            } else {
                state.copy(
                    phase = LivePhase.ERROR,
                    errorMessage = message,
                    canRetry = false,
                    micAmplitude = 0f,
                )
            }
        }
    }

    fun requestStartListening() {
        _uiState.update { state ->
            if (state.isMuted) {
                state.copy(isMuted = false, errorMessage = null, listenRequestId = state.listenRequestId + 1L)
            } else {
                state.copy(errorMessage = null, listenRequestId = state.listenRequestId + 1L)
            }
        }
    }

    fun toggleMute(ttsController: NovaTtsController) {
        val nowMuted = !_uiState.value.isMuted
        if (nowMuted) {
            _uiState.update { state ->
                val nextPhase = when (state.phase) {
                    LivePhase.LISTENING, LivePhase.IDLE, LivePhase.INTERRUPTED -> LivePhase.MUTED
                    else -> state.phase
                }
                state.copy(isMuted = true, phase = nextPhase, partialUserText = "", micAmplitude = 0f)
            }
        } else {
            val currentPhase = _uiState.value.phase
            _uiState.update { state ->
                val shouldListen = currentPhase == LivePhase.MUTED || currentPhase == LivePhase.IDLE || currentPhase == LivePhase.ERROR
                state.copy(
                    isMuted = false,
                    phase = if (shouldListen) LivePhase.LISTENING else state.phase,
                    errorMessage = null,
                    listenRequestId = if (shouldListen) state.listenRequestId + 1L else state.listenRequestId,
                )
            }
        }
    }

    fun toggleSpeaker(ttsController: NovaTtsController) {
        val nowOn = !_uiState.value.isSpeakerOn
        if (!nowOn) {
            ttsController.stop()
            _uiState.update { state ->
                val nextPhase = if (state.phase == LivePhase.SPEAKING) {
                    if (state.isMuted) LivePhase.MUTED else LivePhase.IDLE
                } else {
                    state.phase
                }
                state.copy(isSpeakerOn = false, phase = nextPhase)
            }
        } else {
            _uiState.update { it.copy(isSpeakerOn = true) }
        }
    }

    /**
     * Submits recognized speech (or typed fallback text) to Gemini and speaks complete
     * sentences progressively as tokens arrive.
     */
    fun submitUserInput(rawText: String, ttsController: NovaTtsController) {
        val prompt = rawText.trim()
        if (prompt.isEmpty()) return

        // Cancel any previous in-flight generation / speech cleanly before starting a new turn
        activeJob?.cancel()
        ttsController.stop()
        commitInterruptedAiTurnIfNeeded()

        val token = turnToken.incrementAndGet()
        val langCode = detectLanguageCode(prompt)
        lastUserPrompt = prompt

        val userTurn = LiveTurn(isUser = true, text = prompt, languageCode = langCode)
        val historySnapshot = _uiState.value.transcript.map { turn ->
            val annotated = if (!turn.isUser && turn.interrupted) {
                "${turn.text} [interrupted by user]"
            } else {
                turn.text
            }
            turn.isUser to annotated
        }
        val wasInterrupted = lastTurnWasInterrupted
        lastTurnWasInterrupted = false

        inProgressAiText = StringBuilder()
        inProgressAiLang = langCode

        _uiState.update { state ->
            state.copy(
                phase = LivePhase.THINKING,
                transcript = state.transcript + userTurn,
                partialUserText = "",
                liveCaptionText = "",
                detectedLanguageCode = langCode,
                isUsingFallback = false,
                errorMessage = null,
                canRetry = false,
                micAmplitude = 0f,
            )
        }

        activeJob = viewModelScope.launch {
            var sentenceBuffer = StringBuilder()
            var spokenAnySentence = false
            var ttsSessionToken = if (_uiState.value.isSpeakerOn) {
                ttsController.startLiveStreamSession {
                    onTtsQueueCompleted(token)
                }
            } else {
                -1L
            }

            try {
                val fullReply = aiRepository.streamLiveVoiceTurn(
                    historyPairs = historySnapshot,
                    userMessage = prompt,
                    lastTurnInterrupted = wasInterrupted,
                    onUsingFallback = {
                        if (token != turnToken.get()) return@streamLiveVoiceTurn
                        // Reset cleanly so partial text from primary never mixes with fallback
                        inProgressAiText = StringBuilder()
                        sentenceBuffer = StringBuilder()
                        spokenAnySentence = false
                        if (_uiState.value.isSpeakerOn) {
                            ttsSessionToken = ttsController.startLiveStreamSession {
                                onTtsQueueCompleted(token)
                            }
                        }
                        _uiState.update {
                            it.copy(
                                phase = LivePhase.RECONNECTING,
                                isUsingFallback = true,
                                liveCaptionText = "",
                            )
                        }
                    },
                    onDelta = { delta ->
                        if (token != turnToken.get()) return@streamLiveVoiceTurn
                        inProgressAiText.append(delta)
                        sentenceBuffer.append(delta)
                        val accumulated = inProgressAiText.toString()
                        val replyLang = if (accumulated.length >= 16) detectLanguageCode(accumulated) else langCode
                        inProgressAiLang = replyLang

                        val readySentence = SpeechTextProcessor.extractCompleteSentence(sentenceBuffer)
                        if (readySentence != null && _uiState.value.isSpeakerOn && ttsSessionToken > 0L) {
                            spokenAnySentence = true
                            ttsController.enqueueLiveSentence(ttsSessionToken, readySentence, replyLang)
                            _uiState.update {
                                it.copy(
                                    phase = LivePhase.SPEAKING,
                                    liveCaptionText = accumulated,
                                    detectedLanguageCode = replyLang,
                                )
                            }
                        } else {
                            _uiState.update {
                                it.copy(
                                    liveCaptionText = accumulated,
                                    detectedLanguageCode = replyLang,
                                )
                            }
                        }
                    },
                )

                if (token != turnToken.get()) return@launch

                val finalCleanText = fullReply.ifBlank { inProgressAiText.toString().trim() }
                val finalLang = detectLanguageCode(finalCleanText.ifBlank { prompt })
                inProgressAiText.clear()

                if (finalCleanText.isNotEmpty()) {
                    val aiTurn = LiveTurn(
                        isUser = false,
                        text = finalCleanText,
                        languageCode = finalLang,
                        interrupted = false,
                    )
                    _uiState.update { state ->
                        state.copy(
                            transcript = state.transcript + aiTurn,
                            liveCaptionText = finalCleanText,
                            detectedLanguageCode = finalLang,
                            isUsingFallback = false,
                        )
                    }

                    if (_uiState.value.isSpeakerOn && ttsSessionToken > 0L) {
                        val leftover = SpeechTextProcessor.sanitizeMarkdownForSpeech(sentenceBuffer.toString())
                        if (leftover.isNotBlank()) {
                            spokenAnySentence = true
                            ttsController.enqueueLiveSentence(ttsSessionToken, leftover, finalLang)
                        } else if (!spokenAnySentence) {
                            val wholeClean = SpeechTextProcessor.sanitizeMarkdownForSpeech(finalCleanText)
                            if (wholeClean.isNotBlank()) {
                                spokenAnySentence = true
                                ttsController.enqueueLiveSentence(ttsSessionToken, wholeClean, finalLang)
                            }
                        }
                        if (spokenAnySentence) {
                            _uiState.update { it.copy(phase = LivePhase.SPEAKING) }
                            ttsController.markLiveStreamInputComplete(ttsSessionToken)
                        } else {
                            onTtsQueueCompleted(token)
                        }
                    } else {
                        // Speaker muted — brief pause then resume listening hands-free
                        delay(450L)
                        onTtsQueueCompleted(token)
                    }
                } else {
                    ttsController.stop()
                    _uiState.update {
                        it.copy(
                            phase = LivePhase.ERROR,
                            errorMessage = "Nova returned an empty reply. Please retry.",
                            canRetry = true,
                        )
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                if (token != turnToken.get()) return@launch
                ttsController.stop()
                inProgressAiText.clear()
                _uiState.update {
                    it.copy(
                        phase = LivePhase.ERROR,
                        errorMessage = aiRepository.formatUserError(e),
                        canRetry = lastUserPrompt.isNotBlank(),
                        isUsingFallback = false,
                        micAmplitude = 0f,
                    )
                }
            }
        }
    }

    private fun onTtsQueueCompleted(token: Long) {
        if (token != turnToken.get()) return
        viewModelScope.launch {
            // Brief acoustic settling gap so speaker tail doesn't bleed into SpeechRecognizer
            delay(280L)
            if (token != turnToken.get()) return@launch
            _uiState.update { state ->
                if (state.isMuted) {
                    state.copy(phase = LivePhase.MUTED, micAmplitude = 0f)
                } else {
                    state.copy(
                        phase = LivePhase.LISTENING,
                        micAmplitude = 0f,
                        listenRequestId = state.listenRequestId + 1L,
                    )
                }
            }
        }
    }

    /**
     * Instant barge-in interruption: halts TTS audio immediately, cancels active Gemini streaming,
     * preserves partial spoken turn as interrupted in transcript, and opens the mic for the user.
     */
    fun interruptNow(ttsController: NovaTtsController, resumeListening: Boolean = true) {
        val prevPhase = _uiState.value.phase
        turnToken.incrementAndGet()
        activeJob?.cancel()
        activeJob = null
        ttsController.stop()

        val committedPartial = commitInterruptedAiTurnIfNeeded()
        if (!committedPartial && prevPhase == LivePhase.SPEAKING) {
            // Mark the last AI turn (already finalized in transcript while TTS was reading it) as interrupted
            _uiState.update { state ->
                val list = state.transcript.toMutableList()
                val lastIdx = list.lastIndex
                if (lastIdx >= 0 && !list[lastIdx].isUser && !list[lastIdx].interrupted) {
                    list[lastIdx] = list[lastIdx].copy(interrupted = true)
                    lastTurnWasInterrupted = true
                }
                state.copy(transcript = list)
            }
        }

        _uiState.update { state ->
            val shouldListen = resumeListening && !state.isMuted
            state.copy(
                phase = when {
                    shouldListen -> LivePhase.INTERRUPTED
                    state.isMuted -> LivePhase.MUTED
                    else -> LivePhase.IDLE
                },
                partialUserText = "",
                isUsingFallback = false,
                micAmplitude = 0f,
                errorMessage = null,
                listenRequestId = if (shouldListen) state.listenRequestId + 1L else state.listenRequestId,
            )
        }
    }

    private fun commitInterruptedAiTurnIfNeeded(): Boolean {
        val partial = inProgressAiText.toString().trim()
        inProgressAiText.clear()
        if (partial.isEmpty()) return false
        lastTurnWasInterrupted = true
        val partialTurn = LiveTurn(
            isUser = false,
            text = partial,
            languageCode = inProgressAiLang,
            interrupted = true,
        )
        _uiState.update { state ->
            state.copy(transcript = state.transcript + partialTurn)
        }
        return true
    }

    fun retryLastTurn(ttsController: NovaTtsController) {
        val prompt = lastUserPrompt.trim()
        if (prompt.isEmpty()) return
        // Avoid duplicating the last user bubble on retry
        _uiState.update { state ->
            val trimmed = if (state.transcript.lastOrNull()?.let { it.isUser && it.text == prompt } == true) {
                state.transcript.dropLast(1)
            } else {
                state.transcript
            }
            state.copy(transcript = trimmed, errorMessage = null, canRetry = false)
        }
        submitUserInput(prompt, ttsController)
    }

    fun clearSession(ttsController: NovaTtsController) {
        turnToken.incrementAndGet()
        activeJob?.cancel()
        activeJob = null
        inProgressAiText.clear()
        lastTurnWasInterrupted = false
        lastUserPrompt = ""
        ttsController.stop()
        _uiState.value = LiveUiState()
    }

    fun endSession(ttsController: NovaTtsController) {
        turnToken.incrementAndGet()
        activeJob?.cancel()
        activeJob = null
        ttsController.stop()
        _uiState.update { it.copy(phase = LivePhase.IDLE, micAmplitude = 0f, partialUserText = "") }
    }

    fun buildTranscriptExport(): String {
        val turns = _uiState.value.transcript
        if (turns.isEmpty()) return ""
        return turns.joinToString("\n\n") { turn ->
            val speaker = if (turn.isUser) "You" else "Nova AI"
            val suffix = if (turn.interrupted) " (interrupted)" else ""
            "$speaker$suffix: ${turn.text}"
        }
    }

    override fun onCleared() {
        activeJob?.cancel()
        super.onCleared()
    }
}
