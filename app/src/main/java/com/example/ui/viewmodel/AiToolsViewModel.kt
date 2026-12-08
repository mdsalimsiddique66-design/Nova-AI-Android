package com.example.ui.viewmodel

import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.FlashcardItem
import com.example.data.model.ImageAspectOption
import com.example.data.model.PresentationDeck
import com.example.data.model.QuizQuestion
import com.example.data.model.ResearchResult
import com.example.data.model.TextStreamState
import com.example.data.model.VoiceTurn
import com.example.data.model.detectLanguageCode
import com.example.data.repository.NovaToolsAiRepository
import com.example.util.AdaptivePerformanceRuntime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

private const val TAG = "AiToolsViewModel"

sealed interface ImageGenState {
    data object Idle : ImageGenState
    data class Loading(val prompt: String) : ImageGenState
    data class Success(val bitmap: Bitmap, val prompt: String) : ImageGenState
    data class Error(val message: String) : ImageGenState
}

sealed interface StructuredState<out T> {
    data object Idle : StructuredState<Nothing>
    data class Loading(val usingFallback: Boolean = false) : StructuredState<Nothing>
    data class Success<T>(val data: T) : StructuredState<T>
    data class Error(val message: String) : StructuredState<Nothing>
}

class AiToolsViewModel(
    private val aiRepo: NovaToolsAiRepository = NovaToolsAiRepository(),
) : ViewModel() {

    // 1. Photo Generator
    private val _photoState = MutableStateFlow<ImageGenState>(ImageGenState.Idle)
    val photoState: StateFlow<ImageGenState> = _photoState.asStateFlow()
    private val _isEnhancingPrompt = MutableStateFlow(false)
    val isEnhancingPrompt: StateFlow<Boolean> = _isEnhancingPrompt.asStateFlow()
    private var photoJob: Job? = null

    fun enhancePhotoPrompt(rawPrompt: String, onEnhanced: (String) -> Unit) {
        if (rawPrompt.isBlank() || _isEnhancingPrompt.value) return
        viewModelScope.launch {
            _isEnhancingPrompt.value = true
            try {
                val improved = aiRepo.enhanceImagePrompt(rawPrompt.trim())
                onEnhanced(improved)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Prompt enhance failed", e)
            } finally {
                _isEnhancingPrompt.value = false
            }
        }
    }

    fun generatePhoto(
        prompt: String,
        aspectOption: ImageAspectOption,
        referenceBitmap: Bitmap? = null,
    ) {
        val clean = prompt.trim()
        if (clean.isEmpty()) return
        photoJob?.cancel()
        photoJob = viewModelScope.launch {
            _photoState.value = ImageGenState.Loading(clean)
            try {
                val bitmap = aiRepo.generateImage(clean, aspectOption, referenceBitmap)
                _photoState.value = ImageGenState.Success(bitmap, clean)
            } catch (e: CancellationException) {
                throw e
            } catch (_: OutOfMemoryError) {
                AdaptivePerformanceRuntime.clearBitmapCache()
                _photoState.value = ImageGenState.Error(
                    "Device memory ran low while decoding the generated image. Try closing background apps or switching to Low performance mode.",
                )
            } catch (e: Exception) {
                Log.e(TAG, "Photo generation failed", e)
                _photoState.value = ImageGenState.Error(
                    aiRepo.formatUserError(e, isImageGeneration = true),
                )
            }
        }
    }

    fun cancelPhotoGeneration() {
        photoJob?.cancel()
        photoJob = null
        if (_photoState.value is ImageGenState.Loading) {
            _photoState.value = ImageGenState.Idle
        }
    }

    // 2. Video Studio (Honest storyboard + Veo prompt producer + optional keyframe preview)
    private val _videoStoryboardState = MutableStateFlow<TextStreamState>(TextStreamState.Idle)
    val videoStoryboardState: StateFlow<TextStreamState> = _videoStoryboardState.asStateFlow()
    private val _videoKeyframeState = MutableStateFlow<ImageGenState>(ImageGenState.Idle)
    val videoKeyframeState: StateFlow<ImageGenState> = _videoKeyframeState.asStateFlow()
    private var videoJob: Job? = null

    fun generateVideoStoryboard(
        concept: String,
        style: String,
        duration: String,
        aspect: String,
        referenceBitmap: Bitmap? = null,
    ) {
        val clean = concept.trim()
        if (clean.isEmpty()) return
        videoJob?.cancel()
        videoJob = viewModelScope.launch {
            _videoStoryboardState.value = TextStreamState.Loading(status = "Designing storyboard & shot list…")
            val system = """
                You are Nova AI Film Director & Storyboard Producer.
                Create a crisp, production-ready video plan with:
                - **Title & Logline**
                - **Scene-by-Scene Shot List** (timestamps, camera angle/motion, lighting, subject action, narration/dialogue, SFX/music cue)
                - **Ready-to-Use Text-to-Video Prompts** (formatted for Veo or server-side video renderers)
            """.trimIndent()
            val prompt = "Concept: $clean\nVisual style: $style\nTarget duration: $duration\nAspect ratio: $aspect"
            try {
                val result = if (referenceBitmap != null) {
                    aiRepo.streamWithImage(
                        bitmap = referenceBitmap,
                        systemInstruction = system,
                        prompt = "Use this reference image as the visual starting frame.\n$prompt",
                        onUsingFallback = {
                            _videoStoryboardState.value = TextStreamState.Loading(usingFallback = true)
                        },
                        onChunk = { _videoStoryboardState.value = TextStreamState.Streaming(it) },
                    )
                } else {
                    aiRepo.streamText(
                        systemInstruction = system,
                        prompt = prompt,
                        onUsingFallback = {
                            _videoStoryboardState.value = TextStreamState.Loading(usingFallback = true)
                        },
                        onChunk = { _videoStoryboardState.value = TextStreamState.Streaming(it) },
                    )
                }
                _videoStoryboardState.value = if (result.isNotBlank()) {
                    TextStreamState.Success(result)
                } else {
                    TextStreamState.Error("Empty storyboard returned. Please try again.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Video storyboard failed", e)
                _videoStoryboardState.value = TextStreamState.Error(aiRepo.formatUserError(e))
            }
        }
    }

    fun generateVideoKeyframe(concept: String, style: String, aspect: ImageAspectOption) {
        val clean = concept.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            _videoKeyframeState.value = ImageGenState.Loading(clean)
            try {
                val bitmap = aiRepo.generateImage(
                    prompt = "Cinematic film still keyframe ($style style): $clean. High production quality, expressive lighting, no text overlays.",
                    aspectOption = aspect,
                )
                _videoKeyframeState.value = ImageGenState.Success(bitmap, clean)
            } catch (e: CancellationException) {
                throw e
            } catch (_: OutOfMemoryError) {
                AdaptivePerformanceRuntime.clearBitmapCache()
                _videoKeyframeState.value = ImageGenState.Error(
                    "Device memory ran low while decoding the keyframe image. Free memory in Settings and retry.",
                )
            } catch (e: Exception) {
                Log.e(TAG, "Keyframe generation failed", e)
                _videoKeyframeState.value = ImageGenState.Error(
                    aiRepo.formatUserError(e, isImageGeneration = true),
                )
            }
        }
    }

    // 3. Voice Assistant
    private val _voiceTurns = MutableStateFlow<List<VoiceTurn>>(emptyList())
    val voiceTurns: StateFlow<List<VoiceTurn>> = _voiceTurns.asStateFlow()
    private val _voiceState = MutableStateFlow<TextStreamState>(TextStreamState.Idle)
    val voiceState: StateFlow<TextStreamState> = _voiceState.asStateFlow()
    private var voiceJob: Job? = null

    fun sendVoicePrompt(spokenText: String, onReplyReady: (reply: String, langCode: String) -> Unit) {
        val clean = spokenText.trim()
        if (clean.isEmpty()) return
        val priorHistory = _voiceTurns.value.map { it.isUser to it.text }
        val userLang = detectLanguageCode(clean)
        val maxTurns = AdaptivePerformanceRuntime.currentConfig().maxVoiceTurnsInMemory
        _voiceTurns.value = (_voiceTurns.value + VoiceTurn(
            id = UUID.randomUUID().toString(),
            isUser = true,
            text = clean,
            languageCode = userLang,
        )).takeLast(maxTurns)
        voiceJob?.cancel()
        voiceJob = viewModelScope.launch {
            _voiceState.value = TextStreamState.Loading(status = "Nova AI is thinking…")
            try {
                val reply = aiRepo.streamVoiceTurn(
                    historyPairs = priorHistory,
                    userMessage = clean,
                    onUsingFallback = { _voiceState.value = TextStreamState.Loading(usingFallback = true) },
                    onChunk = { _voiceState.value = TextStreamState.Streaming(it) },
                )
                if (reply.isNotBlank()) {
                    val replyLang = detectLanguageCode(reply)
                    val cap = AdaptivePerformanceRuntime.currentConfig().maxVoiceTurnsInMemory
                    _voiceTurns.value = (_voiceTurns.value + VoiceTurn(
                        id = UUID.randomUUID().toString(),
                        isUser = false,
                        text = reply,
                        languageCode = replyLang,
                    )).takeLast(cap)
                    _voiceState.value = TextStreamState.Idle
                    onReplyReady(reply, replyLang)
                } else {
                    _voiceState.value = TextStreamState.Error("Nova AI returned an empty reply.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Voice turn failed", e)
                _voiceState.value = TextStreamState.Error(aiRepo.formatUserError(e))
            }
        }
    }

    fun clearVoiceConversation() {
        voiceJob?.cancel()
        _voiceTurns.value = emptyList()
        _voiceState.value = TextStreamState.Idle
    }

    // 4. Image Understanding (Vision Q&A)
    private val _visionState = MutableStateFlow<TextStreamState>(TextStreamState.Idle)
    val visionState: StateFlow<TextStreamState> = _visionState.asStateFlow()
    private var visionJob: Job? = null

    fun analyzeImage(bitmap: Bitmap, question: String) {
        val clean = question.trim().ifEmpty { "Describe this image clearly with all key details." }
        visionJob?.cancel()
        visionJob = viewModelScope.launch {
            _visionState.value = TextStreamState.Loading(status = "Analyzing image with Gemini…")
            try {
                val reply = aiRepo.streamWithImage(
                    bitmap = bitmap,
                    systemInstruction = "You are Nova AI Vision. Give accurate, observant, well-structured descriptions and answers about images. Never invent details that are not clearly visible.",
                    prompt = clean,
                    onUsingFallback = { _visionState.value = TextStreamState.Loading(usingFallback = true) },
                    onChunk = { _visionState.value = TextStreamState.Streaming(it) },
                )
                _visionState.value = if (reply.isNotBlank()) {
                    TextStreamState.Success(reply)
                } else {
                    TextStreamState.Error("No visual analysis returned. Please try again.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Vision analysis failed", e)
                _visionState.value = TextStreamState.Error(aiRepo.formatUserError(e))
            }
        }
    }

    // 5. Coding Assistant
    private val _codingState = MutableStateFlow<TextStreamState>(TextStreamState.Idle)
    val codingState: StateFlow<TextStreamState> = _codingState.asStateFlow()
    private var codingJob: Job? = null

    fun runCodingTask(language: String, mode: String, input: String) {
        val clean = input.trim()
        if (clean.isEmpty()) return
        codingJob?.cancel()
        codingJob = viewModelScope.launch {
            _codingState.value = TextStreamState.Loading(status = "Writing $language solution…")
            val system = """
                You are Nova AI Senior Software Engineer specializing in $language.
                Always wrap complete code inside fenced markdown blocks labeled with the language (e.g. ```${language.lowercase()}).
                Produce clean, modern, secure, well-commented code with brief explanations.
            """.trimIndent()
            val prompt = when (mode) {
                "Explain" -> "Explain what this $language code does step by step in simple terms:\n\n$clean"
                "Debug" -> "Find any bugs, edge cases, or errors in this $language code/traceback, explain the root cause, and provide the fixed code:\n\n$clean"
                "Format" -> "Format, clean up, and refactor this $language code following best practices while preserving behavior:\n\n$clean"
                else -> "Generate clean, complete, production-ready $language code for:\n\n$clean"
            }
            try {
                val res = aiRepo.streamText(
                    systemInstruction = system,
                    prompt = prompt,
                    onUsingFallback = { _codingState.value = TextStreamState.Loading(usingFallback = true) },
                    onChunk = { _codingState.value = TextStreamState.Streaming(it) },
                )
                _codingState.value = if (res.isNotBlank()) {
                    TextStreamState.Success(res)
                } else {
                    TextStreamState.Error("Empty response received. Please retry.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Coding task failed", e)
                _codingState.value = TextStreamState.Error(aiRepo.formatUserError(e))
            }
        }
    }

    // 6. PDF Assistant
    private val _pdfState = MutableStateFlow<TextStreamState>(TextStreamState.Idle)
    val pdfState: StateFlow<TextStreamState> = _pdfState.asStateFlow()
    private var pdfJob: Job? = null

    fun analyzePdf(bytes: ByteArray, fileName: String, prompt: String) {
        val clean = prompt.trim().ifEmpty { "Summarize this PDF document clearly with key bullet points." }
        pdfJob?.cancel()
        pdfJob = viewModelScope.launch {
            _pdfState.value = TextStreamState.Loading(status = "Reading $fileName with Gemini…")
            try {
                val res = aiRepo.streamWithInlineFile(
                    bytes = bytes,
                    mimeType = "application/pdf",
                    systemInstruction = "You are Nova AI Document Assistant. Answer strictly based on the uploaded PDF content. If something is not found in the document, say so clearly.",
                    prompt = clean,
                    onUsingFallback = { _pdfState.value = TextStreamState.Loading(usingFallback = true) },
                    onChunk = { _pdfState.value = TextStreamState.Streaming(it) },
                )
                _pdfState.value = if (res.isNotBlank()) {
                    TextStreamState.Success(res)
                } else {
                    TextStreamState.Error("No summary returned. Please try again.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "PDF analysis failed", e)
                _pdfState.value = TextStreamState.Error(aiRepo.formatUserError(e))
            }
        }
    }

    // 7. Study Tools (Homework, Math Solver, Explain, Interactive Quiz, Interactive Flashcards)
    private val _studyTextState = MutableStateFlow<TextStreamState>(TextStreamState.Idle)
    val studyTextState: StateFlow<TextStreamState> = _studyTextState.asStateFlow()
    private val _quizState = MutableStateFlow<StructuredState<List<QuizQuestion>>>(StructuredState.Idle)
    val quizState: StateFlow<StructuredState<List<QuizQuestion>>> = _quizState.asStateFlow()
    private val _flashcardsState = MutableStateFlow<StructuredState<List<FlashcardItem>>>(StructuredState.Idle)
    val flashcardsState: StateFlow<StructuredState<List<FlashcardItem>>> = _flashcardsState.asStateFlow()
    private var studyJob: Job? = null

    fun runStudyText(mode: String, input: String, optionalPhoto: Bitmap? = null) {
        val clean = input.trim()
        if (clean.isEmpty() && optionalPhoto == null) return
        studyJob?.cancel()
        studyJob = viewModelScope.launch {
            _studyTextState.value = TextStreamState.Loading(status = "Preparing step-by-step help…")
            val system = when (mode) {
                "Math" -> "You are Nova AI Math Tutor. Solve math problems clearly step by step, verify your final calculation, and highlight the final answer."
                "Explain" -> "You are Nova AI Study Tutor. Explain concepts simply using analogies, bullet points, bold key terms, and one quick self-check question."
                else -> "You are Nova AI Homework Helper. Guide students step by step so they truly understand the method, not just the answer."
            }
            val prompt = clean.ifEmpty { "Solve and explain the problem shown in this image step by step." }
            try {
                val res = if (optionalPhoto != null) {
                    aiRepo.streamWithImage(
                        bitmap = optionalPhoto,
                        systemInstruction = system,
                        prompt = prompt,
                        onUsingFallback = { _studyTextState.value = TextStreamState.Loading(usingFallback = true) },
                        onChunk = { _studyTextState.value = TextStreamState.Streaming(it) },
                    )
                } else {
                    aiRepo.streamText(
                        systemInstruction = system,
                        prompt = prompt,
                        onUsingFallback = { _studyTextState.value = TextStreamState.Loading(usingFallback = true) },
                        onChunk = { _studyTextState.value = TextStreamState.Streaming(it) },
                    )
                }
                _studyTextState.value = if (res.isNotBlank()) {
                    TextStreamState.Success(res)
                } else {
                    TextStreamState.Error("Empty response received. Please retry.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Study text failed", e)
                _studyTextState.value = TextStreamState.Error(aiRepo.formatUserError(e))
            }
        }
    }

    fun generateQuiz(topic: String, count: Int, difficulty: String) {
        val clean = topic.trim()
        if (clean.isEmpty()) return
        studyJob?.cancel()
        studyJob = viewModelScope.launch {
            _quizState.value = StructuredState.Loading()
            try {
                val questions = aiRepo.generateQuiz(
                    topic = clean,
                    questionCount = count,
                    difficulty = difficulty,
                    onUsingFallback = { _quizState.value = StructuredState.Loading(usingFallback = true) },
                )
                _quizState.value = if (questions.isNotEmpty()) {
                    StructuredState.Success(questions)
                } else {
                    StructuredState.Error("Could not build quiz questions. Try another topic.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Quiz generation failed", e)
                _quizState.value = StructuredState.Error(aiRepo.formatUserError(e))
            }
        }
    }

    fun generateFlashcards(topic: String, count: Int) {
        val clean = topic.trim()
        if (clean.isEmpty()) return
        studyJob?.cancel()
        studyJob = viewModelScope.launch {
            _flashcardsState.value = StructuredState.Loading()
            try {
                val cards = aiRepo.generateFlashcards(
                    topic = clean,
                    cardCount = count,
                    onUsingFallback = { _flashcardsState.value = StructuredState.Loading(usingFallback = true) },
                )
                _flashcardsState.value = if (cards.isNotEmpty()) {
                    StructuredState.Success(cards)
                } else {
                    StructuredState.Error("Could not build flashcards. Try another topic.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Flashcard generation failed", e)
                _flashcardsState.value = StructuredState.Error(aiRepo.formatUserError(e))
            }
        }
    }

    // 8. Writing Tools
    private val _writingState = MutableStateFlow<TextStreamState>(TextStreamState.Idle)
    val writingState: StateFlow<TextStreamState> = _writingState.asStateFlow()
    private var writingJob: Job? = null

    fun runWritingTask(
        mode: String,
        tone: String,
        length: String,
        targetLanguage: String,
        input: String,
    ) {
        val clean = input.trim()
        if (clean.isEmpty()) return
        writingJob?.cancel()
        writingJob = viewModelScope.launch {
            _writingState.value = TextStreamState.Loading(status = "Crafting your $mode…")
            val system = "You are Nova AI Writing Studio, an eloquent multilingual writer, editor, and translator."
            val prompt = when (mode) {
                "Story" -> "Write an engaging $length story with a $tone tone based on:\n$clean"
                "Essay" -> "Write a well-structured $length essay (intro, clear arguments, conclusion) in a $tone tone about:\n$clean"
                "Email" -> "Draft a polished, ready-to-send $length email with a subject line in a $tone tone for:\n$clean"
                "Grammar" -> "Correct grammar, spelling, punctuation, and clarity in the text below. First show the **Corrected Version**, then briefly list **Key Improvements**:\n\n$clean"
                "Summarize" -> "Summarize the following text into a $length, scannable summary with key bullet points:\n\n$clean"
                "Translate" -> "Translate the following text accurately and naturally into $targetLanguage (preserve tone and meaning):\n\n$clean"
                else -> clean
            }
            try {
                val res = aiRepo.streamText(
                    systemInstruction = system,
                    prompt = prompt,
                    onUsingFallback = { _writingState.value = TextStreamState.Loading(usingFallback = true) },
                    onChunk = { _writingState.value = TextStreamState.Streaming(it) },
                )
                _writingState.value = if (res.isNotBlank()) {
                    TextStreamState.Success(res)
                } else {
                    TextStreamState.Error("Empty response received. Please retry.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Writing task failed", e)
                _writingState.value = TextStreamState.Error(aiRepo.formatUserError(e))
            }
        }
    }

    // 9. AI Research (Google Search Grounding)
    private val _researchState = MutableStateFlow<StructuredState<ResearchResult>>(StructuredState.Idle)
    val researchState: StateFlow<StructuredState<ResearchResult>> = _researchState.asStateFlow()
    private var researchJob: Job? = null

    fun runResearch(query: String, depth: String) {
        val clean = query.trim()
        if (clean.isEmpty()) return
        researchJob?.cancel()
        researchJob = viewModelScope.launch {
            _researchState.value = StructuredState.Loading()
            try {
                val result = aiRepo.runGroundedResearch(
                    query = clean,
                    depth = depth,
                    onUsingFallback = { _researchState.value = StructuredState.Loading(usingFallback = true) },
                )
                _researchState.value = StructuredState.Success(result)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Grounded research failed", e)
                _researchState.value = StructuredState.Error(aiRepo.formatUserError(e))
            }
        }
    }

    // 10. Audio Transcription & Lyrics/Music Composition
    private val _transcriptionState = MutableStateFlow<TextStreamState>(TextStreamState.Idle)
    val transcriptionState: StateFlow<TextStreamState> = _transcriptionState.asStateFlow()
    private val _lyricsState = MutableStateFlow<TextStreamState>(TextStreamState.Idle)
    val lyricsState: StateFlow<TextStreamState> = _lyricsState.asStateFlow()
    private var audioJob: Job? = null

    fun transcribeAudio(bytes: ByteArray, mimeType: String, mode: String) {
        audioJob?.cancel()
        audioJob = viewModelScope.launch {
            _transcriptionState.value = TextStreamState.Loading(status = "Transcribing audio with Gemini…")
            val prompt = when (mode) {
                "Summary" -> "Transcribe the core speech and provide a crisp bullet-point summary of this audio recording."
                "Action Items" -> "Extract key takeaways, decisions, and action items from this audio recording."
                else -> "Provide a clean, accurate, verbatim transcription of this audio recording in its original spoken language. Label speaker turns if multiple speakers are clearly audible."
            }
            try {
                val res = aiRepo.streamWithInlineFile(
                    bytes = bytes,
                    mimeType = mimeType,
                    systemInstruction = "You are Nova AI Audio Transcriber. Transcribe faithfully without inventing words. Mark unclear segments as [inaudible].",
                    prompt = prompt,
                    onUsingFallback = { _transcriptionState.value = TextStreamState.Loading(usingFallback = true) },
                    onChunk = { _transcriptionState.value = TextStreamState.Streaming(it) },
                )
                _transcriptionState.value = if (res.isNotBlank()) {
                    TextStreamState.Success(res)
                } else {
                    TextStreamState.Error("No transcription returned. Please try another audio clip.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Audio transcription failed", e)
                _transcriptionState.value = TextStreamState.Error(aiRepo.formatUserError(e))
            }
        }
    }

    fun composeLyrics(topic: String, genre: String, mood: String) {
        val clean = topic.trim()
        if (clean.isEmpty()) return
        audioJob?.cancel()
        audioJob = viewModelScope.launch {
            _lyricsState.value = TextStreamState.Loading(status = "Composing lyrics & chords…")
            val system = "You are Nova AI Songwriter & Music Producer. Create original song lyrics paired with suggested tempo (BPM), musical key, chord progressions, and instrumentation notes."
            val prompt = "Theme: $clean\nGenre: $genre\nMood: $mood\nProvide Verse 1, Chorus, Verse 2, Bridge, Outro, chords, BPM, and production cues."
            try {
                val res = aiRepo.streamText(
                    systemInstruction = system,
                    prompt = prompt,
                    onUsingFallback = { _lyricsState.value = TextStreamState.Loading(usingFallback = true) },
                    onChunk = { _lyricsState.value = TextStreamState.Streaming(it) },
                )
                _lyricsState.value = if (res.isNotBlank()) {
                    TextStreamState.Success(res)
                } else {
                    TextStreamState.Error("Empty composition returned. Please try again.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Lyrics composition failed", e)
                _lyricsState.value = TextStreamState.Error(aiRepo.formatUserError(e))
            }
        }
    }

    // 11. Presentation Maker
    private val _presentationState = MutableStateFlow<StructuredState<PresentationDeck>>(StructuredState.Idle)
    val presentationState: StateFlow<StructuredState<PresentationDeck>> = _presentationState.asStateFlow()
    private var presentationJob: Job? = null

    fun generatePresentation(topic: String, slideCount: Int, audience: String, style: String) {
        val clean = topic.trim()
        if (clean.isEmpty()) return
        presentationJob?.cancel()
        presentationJob = viewModelScope.launch {
            _presentationState.value = StructuredState.Loading()
            try {
                val deck = aiRepo.generatePresentation(
                    topic = clean,
                    slideCount = slideCount,
                    audience = audience,
                    style = style,
                    onUsingFallback = { _presentationState.value = StructuredState.Loading(usingFallback = true) },
                )
                _presentationState.value = StructuredState.Success(deck)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Presentation generation failed", e)
                _presentationState.value = StructuredState.Error(aiRepo.formatUserError(e))
            }
        }
    }

    fun stopActiveTextTasks() {
        videoJob?.cancel()
        voiceJob?.cancel()
        visionJob?.cancel()
        codingJob?.cancel()
        pdfJob?.cancel()
        studyJob?.cancel()
        writingJob?.cancel()
        researchJob?.cancel()
        audioJob?.cancel()
        presentationJob?.cancel()
    }

    /**
     * Safely releases references to large generated bitmaps when the OS signals memory pressure
     * or the user requests cache cleanup. Does not call Bitmap.recycle() directly so active
     * Compose frames never encounter recycled-bitmap draw exceptions.
     */
    fun releaseIdleMedia(keepPhoto: Boolean = false, keepVideoKeyframe: Boolean = false) {
        if (!keepPhoto && _photoState.value is ImageGenState.Success) {
            _photoState.value = ImageGenState.Idle
        }
        if (!keepVideoKeyframe && _videoKeyframeState.value is ImageGenState.Success) {
            _videoKeyframeState.value = ImageGenState.Idle
        }
    }

    override fun onCleared() {
        super.onCleared()
        photoJob?.cancel()
        stopActiveTextTasks()
        releaseIdleMedia()
    }
}
