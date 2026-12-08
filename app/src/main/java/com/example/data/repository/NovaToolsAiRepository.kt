package com.example.data.repository

import android.graphics.Bitmap
import android.util.Log
import com.example.data.model.FlashcardItem
import com.example.data.model.ImageAspectOption
import com.example.data.model.PresentationDeck
import com.example.data.model.PresentationSlide
import com.example.data.model.QuizQuestion
import com.example.data.model.ResearchResult
import com.example.data.model.ResearchSource
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ImageSize
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "NovaToolsAiRepo"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val IMAGE_MODEL = "gemini-nano-banana-2.1"

private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val IMAGE_TIMEOUT_MS = 60_000L
private const val RESEARCH_PRIMARY_TIMEOUT_MS = 28_000L
private const val RESEARCH_FALLBACK_TIMEOUT_MS = 32_000L

private const val MAX_INLINE_BYTES = 18 * 1024 * 1024 // Stay safely below Firebase AI Logic 20MB cap

private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

private val MULTILINGUAL_RULE = """
Always detect the language of the user's input automatically and reply in that exact same language (unless the user explicitly requests a different output language such as a translation).
Never fabricate facts, citations, or real-time events. If you are uncertain, state it honestly.
""".trimIndent()

/**
 * Central Firebase AI Logic repository powering all Nova AI Super App tools.
 * Uses App Check attestation with zero client-side API keys.
 * Never returns fake/mock responses; all real errors surface to the UI.
 */
class NovaToolsAiRepository {

    private fun buildTextModel(
        modelName: String,
        level: ThinkingLevel,
        systemInstructionText: String? = null,
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        },
        systemInstruction = systemInstructionText?.let { inst ->
            content { text("$inst\n\n$MULTILINGUAL_RULE") }
        },
    )

    private val fastLiteModel by lazy {
        buildTextModel(
            modelName = FALLBACK_MODEL,
            level = ThinkingLevel.MINIMAL,
        )
    }

    private fun buildResearchModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            tools = listOf(Tool.googleSearch()),
            systemInstruction = content {
                text(
                    """
                    You are Nova AI Web Research, a rigorous fact-checking research assistant.
                    Structure every answer clearly using these sections (translated into the user's language):
                    1. **Executive Summary** — concise overview answering the query directly.
                    2. **Verified Facts** — key findings supported by reliable search sources.
                    3. **Uncertain or Developing Details** — points with limited consensus, conflicting reports, or missing recent confirmation.
                    4. **Key Takeaways** — short, scannable bullet points.
                    $MULTILINGUAL_RULE
                    """.trimIndent(),
                )
            },
        )

    private val primaryResearchModel by lazy {
        buildResearchModel(PRIMARY_MODEL, ThinkingLevel.LOW)
    }

    private val fallbackResearchModel by lazy {
        buildResearchModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL)
    }

    private val quizSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "questions" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "question" to Schema.string("Clear quiz question"),
                            "options" to Schema.array(Schema.string(), "Exactly 4 answer choices"),
                            "correctIndex" to Schema.integer("0-based index (0..3) of the correct option"),
                            "explanation" to Schema.string("Short educational explanation of why the answer is right"),
                        ),
                    ),
                    description = "List of multiple-choice quiz questions",
                ),
            ),
        )
    }

    private val flashcardsSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "cards" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "front" to Schema.string("Concise term, question, or concept prompt"),
                            "back" to Schema.string("Clear answer or definition"),
                            "hint" to Schema.string("Short memory cue or clue"),
                        ),
                        optionalProperties = listOf("hint"),
                    ),
                    description = "List of study flashcards",
                ),
            ),
        )
    }

    private val presentationSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "title" to Schema.string("Presentation deck title"),
                "subtitle" to Schema.string("Short deck subtitle or tagline"),
                "slides" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "slideNumber" to Schema.integer("1-based slide index"),
                            "title" to Schema.string("Crisp slide headline"),
                            "bullets" to Schema.array(Schema.string(), "3 to 5 concise bullet points"),
                            "speakerNotes" to Schema.string("Helpful presenter talking points"),
                            "visualSuggestion" to Schema.string("Brief chart, diagram, or image suggestion"),
                        ),
                    ),
                    description = "Ordered presentation slides",
                ),
            ),
        )
    }

    private fun buildJsonModel(
        modelName: String,
        level: ThinkingLevel,
        schema: Schema,
        maxTokens: Int,
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            responseMimeType = "application/json"
            responseSchema = schema
            maxOutputTokens = maxTokens
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        },
        systemInstruction = content {
            text("You are Nova AI. $MULTILINGUAL_RULE")
        },
    )

    private val primaryQuizModel by lazy {
        buildJsonModel(PRIMARY_MODEL, ThinkingLevel.LOW, quizSchema, 4096)
    }
    private val fallbackQuizModel by lazy {
        buildJsonModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, quizSchema, 4096)
    }

    private val primaryFlashcardsModel by lazy {
        buildJsonModel(PRIMARY_MODEL, ThinkingLevel.LOW, flashcardsSchema, 4096)
    }
    private val fallbackFlashcardsModel by lazy {
        buildJsonModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, flashcardsSchema, 4096)
    }

    private val primaryPresentationModel by lazy {
        buildJsonModel(PRIMARY_MODEL, ThinkingLevel.LOW, presentationSchema, 6144)
    }
    private val fallbackPresentationModel by lazy {
        buildJsonModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, presentationSchema, 6144)
    }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) ||
                TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        primaryTimeoutMs: Long = PRIMARY_TIMEOUT_MS,
        fallbackTimeoutMs: Long = FALLBACK_TIMEOUT_MS,
        onUsingFallback: () -> Unit = {},
        block: suspend (GenerativeModel) -> T,
    ): T {
        try {
            return withTimeout(primaryTimeoutMs) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${primaryTimeoutMs}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "Primary model transient error; falling back", e)
        }
        onUsingFallback()
        return withTimeout(fallbackTimeoutMs) { block(fallback) }
    }

    suspend fun streamText(
        systemInstruction: String,
        prompt: String,
        onUsingFallback: () -> Unit,
        onChunk: (String) -> Unit,
    ): String {
        val primary = buildTextModel(PRIMARY_MODEL, ThinkingLevel.LOW, systemInstruction)
        val fallback = buildTextModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, systemInstruction)
        return runWithFallback(primary, fallback, onUsingFallback = onUsingFallback) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onChunk(buffer.toString())
                }
            }
            buffer.toString().trim()
        }
    }

    suspend fun streamVoiceTurn(
        historyPairs: List<Pair<Boolean, String>>,
        userMessage: String,
        onUsingFallback: () -> Unit,
        onChunk: (String) -> Unit,
    ): String {
        val system = """
            You are Nova AI Voice Assistant. Keep answers warm, conversational, concise (2 to 5 natural sentences unless asked for detail), and easy to listen to when spoken aloud. Avoid heavy markdown tables or excessive symbols.
        """.trimIndent()
        val primary = buildTextModel(PRIMARY_MODEL, ThinkingLevel.LOW, system)
        val fallback = buildTextModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, system)
        val geminiHistory = historyPairs
            .filter { it.second.isNotBlank() }
            .takeLast(14)
            .let { list ->
                val firstUser = list.indexOfFirst { it.first }
                if (firstUser >= 0) list.drop(firstUser) else emptyList()
            }
            .map { (isUser, msg) ->
                content(role = if (isUser) "user" else "model") { text(msg) }
            }

        return runWithFallback(primary, fallback, onUsingFallback = onUsingFallback) { model ->
            val chat = model.startChat(history = geminiHistory)
            val buffer = StringBuilder()
            chat.sendMessageStream(userMessage).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onChunk(buffer.toString())
                }
            }
            buffer.toString().trim()
        }
    }

    /**
     * Ultra-low-latency streaming turn for Nova Live Assistant.
     * Uses gemini-3.5-flash-lite (ThinkingLevel.MINIMAL, 12s timeout) primary with automatic
     * failover to gemini-4-hydrogen (ThinkingLevel.LOW, 24s timeout).
     * Emits incremental text deltas so sentences can be spoken immediately while generating.
     */
    suspend fun streamLiveVoiceTurn(
        historyPairs: List<Pair<Boolean, String>>,
        userMessage: String,
        lastTurnInterrupted: Boolean,
        onUsingFallback: () -> Unit,
        onDelta: (String) -> Unit,
    ): String {
        val interruptHint = if (lastTurnInterrupted) {
            " The user interrupted your previous spoken reply — respond naturally and directly to their new message without apologizing excessively or repeating what was already cut off."
        } else {
            ""
        }
        val system = """
            You are Nova Live, a friendly, fast, natural hands-free AI voice companion.
            Speak in crisp, warm, natural sentences (typically 1 to 4 sentences unless the user asks for a full explanation).
            Never output markdown tables, code fences, bullet symbols, or raw asterisks that sound awkward when read aloud.$interruptHint
        """.trimIndent()
        val fastPrimary = buildTextModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, system)
        val smartFallback = buildTextModel(PRIMARY_MODEL, ThinkingLevel.LOW, system)
        val geminiHistory = historyPairs
            .filter { it.second.isNotBlank() }
            .takeLast(16)
            .let { list ->
                val firstUser = list.indexOfFirst { it.first }
                if (firstUser >= 0) list.drop(firstUser) else emptyList()
            }
            .map { (isUser, msg) ->
                content(role = if (isUser) "user" else "model") { text(msg) }
            }

        return runWithFallback(
            primary = fastPrimary,
            fallback = smartFallback,
            primaryTimeoutMs = 12_000L,
            fallbackTimeoutMs = 24_000L,
            onUsingFallback = onUsingFallback,
        ) { model ->
            val chat = model.startChat(history = geminiHistory)
            val buffer = StringBuilder()
            chat.sendMessageStream(userMessage).collect { chunk ->
                currentCoroutineContext().ensureActive()
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onDelta(delta)
                }
            }
            buffer.toString().trim()
        }
    }

    suspend fun streamWithImage(
        bitmap: Bitmap,
        systemInstruction: String,
        prompt: String,
        onUsingFallback: () -> Unit,
        onChunk: (String) -> Unit,
    ): String {
        val primary = buildTextModel(PRIMARY_MODEL, ThinkingLevel.LOW, systemInstruction)
        val fallback = buildTextModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, systemInstruction)
        val request: Content = content {
            image(bitmap)
            text(prompt)
        }
        return runWithFallback(primary, fallback, onUsingFallback = onUsingFallback) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(request).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onChunk(buffer.toString())
                }
            }
            buffer.toString().trim()
        }
    }

    suspend fun streamWithInlineFile(
        bytes: ByteArray,
        mimeType: String,
        systemInstruction: String,
        prompt: String,
        onUsingFallback: () -> Unit,
        onChunk: (String) -> Unit,
    ): String {
        require(bytes.isNotEmpty()) { "Selected file is empty." }
        require(bytes.size <= MAX_INLINE_BYTES) {
            "File exceeds the 18 MB inline limit for mobile upload. Please pick a smaller file."
        }
        val primary = buildTextModel(PRIMARY_MODEL, ThinkingLevel.LOW, systemInstruction)
        val fallback = buildTextModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, systemInstruction)
        val request: Content = content {
            inlineData(bytes = bytes, mimeType = mimeType)
            text(prompt)
        }
        return runWithFallback(primary, fallback, onUsingFallback = onUsingFallback) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(request).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onChunk(buffer.toString())
                }
            }
            buffer.toString().trim()
        }
    }

    suspend fun enhanceImagePrompt(rawPrompt: String): String {
        val instruction = """
            Rewrite the user's brief idea into one rich, vivid, high-craft image generation prompt (lighting, composition, lens/art style, color mood, fine textures). Output ONLY the improved prompt text in a single concise paragraph with no quotes or preamble. Keep it under 75 words.
        """.trimIndent()
        return withTimeout(20_000L) {
            val response = fastLiteModel.generateContent("$instruction\n\nIdea: $rawPrompt")
            response.text?.trim().orEmpty().ifEmpty { rawPrompt }
        }
    }

    /**
     * Generates or edits a real image using Gemini Nano Banana 2.1 (Firebase Blaze plan required).
     * Never falls back to fake procedural placeholders.
     */
    suspend fun generateImage(
        prompt: String,
        aspectOption: ImageAspectOption,
        referenceBitmap: Bitmap? = null,
    ): Bitmap {
        val ratio = when (aspectOption) {
            ImageAspectOption.SQUARE -> AspectRatio.SQUARE_1x1
            ImageAspectOption.LANDSCAPE -> AspectRatio.LANDSCAPE_16x9
            ImageAspectOption.PORTRAIT -> AspectRatio.PORTRAIT_9x16
            ImageAspectOption.PHOTO_4_3 -> AspectRatio.LANDSCAPE_4x3
            ImageAspectOption.PHOTO_3_4 -> AspectRatio.PORTRAIT_3x4
        }
        // NOTE: gemini-nano-banana-2.1 rejects ThinkingLevel.LOW with HTTP 400; omit thinkingConfig or use MINIMAL.
        val config = generationConfig {
            responseModalities = listOf(ResponseModality.IMAGE)
            imageConfig = ImageConfig.builder()
                .setAspectRatio(ratio)
                .setImageSize(ImageSize.SIZE_1K)
                .build()
        }
        val imageModel = Firebase.ai.generativeModel(
            modelName = IMAGE_MODEL,
            generationConfig = config,
        )
        return withTimeout(IMAGE_TIMEOUT_MS) {
            val response = if (referenceBitmap != null) {
                imageModel.generateContent(
                    content {
                        image(referenceBitmap)
                        text(prompt)
                    },
                )
            } else {
                imageModel.generateContent(prompt)
            }
            val bitmap = response.candidates.firstOrNull()
                ?.content?.parts?.filterIsInstance<ImagePart>()
                ?.firstOrNull()?.image
            bitmap ?: throw IllegalStateException(
                "The image model completed without returning an image. Try rephrasing your prompt.",
            )
        }
    }

    suspend fun generateQuiz(
        topic: String,
        questionCount: Int,
        difficulty: String,
        onUsingFallback: () -> Unit,
    ): List<QuizQuestion> {
        val prompt = """
            Create a $difficulty multiple-choice quiz with exactly $questionCount questions about: "$topic".
            Write questions, 4 distinct answer choices, and brief explanations in the same language as the topic.
            Ensure correctIndex is 0, 1, 2, or 3 matching the exact correct option.
        """.trimIndent()
        val jsonText = runWithFallback(
            primary = primaryQuizModel,
            fallback = fallbackQuizModel,
            onUsingFallback = onUsingFallback,
        ) { model ->
            val buf = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buf.append(chunk.text.orEmpty())
            }
            buf.toString().trim()
        }
        require(jsonText.isNotEmpty()) { "Model returned empty quiz data." }
        val root = JSONObject(jsonText)
        val arr = root.getJSONArray("questions")
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val optsArr = obj.getJSONArray("options")
                val opts = (0 until optsArr.length()).map { optsArr.getString(it) }
                if (opts.size >= 2) {
                    val idx = obj.optInt("correctIndex", 0).coerceIn(0, opts.lastIndex)
                    add(
                        QuizQuestion(
                            question = obj.getString("question"),
                            options = opts,
                            correctIndex = idx,
                            explanation = obj.optString("explanation", ""),
                        ),
                    )
                }
            }
        }
    }

    suspend fun generateFlashcards(
        topic: String,
        cardCount: Int,
        onUsingFallback: () -> Unit,
    ): List<FlashcardItem> {
        val prompt = """
            Create exactly $cardCount high-value study flashcards about: "$topic".
            Keep the front concise and the back clear and memorable. Include a brief hint when helpful.
            Match the exact language of the topic.
        """.trimIndent()
        val jsonText = runWithFallback(
            primary = primaryFlashcardsModel,
            fallback = fallbackFlashcardsModel,
            onUsingFallback = onUsingFallback,
        ) { model ->
            val buf = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buf.append(chunk.text.orEmpty())
            }
            buf.toString().trim()
        }
        require(jsonText.isNotEmpty()) { "Model returned empty flashcard data." }
        val root = JSONObject(jsonText)
        val arr = root.getJSONArray("cards")
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                add(
                    FlashcardItem(
                        front = obj.getString("front"),
                        back = obj.getString("back"),
                        hint = obj.optString("hint", ""),
                    ),
                )
            }
        }
    }

    suspend fun generatePresentation(
        topic: String,
        slideCount: Int,
        audience: String,
        style: String,
        onUsingFallback: () -> Unit,
    ): PresentationDeck {
        val prompt = """
            Design a polished $slideCount-slide presentation about: "$topic".
            Target audience: $audience. Tone/style: $style.
            Include an impactful title slide concept, well-paced content slides (3 to 5 crisp bullets each), speaker notes for presenting, and visual layout suggestions.
            Match the exact language of the topic.
        """.trimIndent()
        val jsonText = runWithFallback(
            primary = primaryPresentationModel,
            fallback = fallbackPresentationModel,
            onUsingFallback = onUsingFallback,
        ) { model ->
            val buf = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buf.append(chunk.text.orEmpty())
            }
            buf.toString().trim()
        }
        require(jsonText.isNotEmpty()) { "Model returned empty presentation data." }
        val root = JSONObject(jsonText)
        val slidesArr = root.getJSONArray("slides")
        val slides = buildList {
            for (i in 0 until slidesArr.length()) {
                val obj = slidesArr.getJSONObject(i)
                val bulletsArr = obj.getJSONArray("bullets")
                val bullets = (0 until bulletsArr.length()).map { bulletsArr.getString(it) }
                add(
                    PresentationSlide(
                        slideNumber = obj.optInt("slideNumber", i + 1),
                        title = obj.getString("title"),
                        bullets = bullets,
                        speakerNotes = obj.optString("speakerNotes", ""),
                        visualSuggestion = obj.optString("visualSuggestion", ""),
                    ),
                )
            }
        }
        return PresentationDeck(
            title = root.optString("title", topic),
            subtitle = root.optString("subtitle", ""),
            slides = slides,
        )
    }

    /**
     * Web research powered by Gemini Google Search grounding via Firebase AI Logic.
     * Returns verified source titles & URLs from groundingMetadata when present.
     */
    suspend fun runGroundedResearch(
        query: String,
        depth: String,
        onUsingFallback: () -> Unit,
    ): ResearchResult {
        val prompt = "Research depth: $depth.\nQuestion: $query"
        return runWithFallback(
            primary = primaryResearchModel,
            fallback = fallbackResearchModel,
            primaryTimeoutMs = RESEARCH_PRIMARY_TIMEOUT_MS,
            fallbackTimeoutMs = RESEARCH_FALLBACK_TIMEOUT_MS,
            onUsingFallback = onUsingFallback,
        ) { model ->
            val response = model.generateContent(prompt)
            val answer = response.text?.trim().orEmpty()
            require(answer.isNotEmpty()) { "Research returned an empty response." }

            val candidate = response.candidates.firstOrNull()
            val grounding = candidate?.groundingMetadata
            val sources = grounding?.groundingChunks
                .orEmpty()
                .mapNotNull { chunk ->
                    val web = chunk.web ?: return@mapNotNull null
                    val uri = web.uri?.trim().orEmpty()
                    if (uri.startsWith("https://") || uri.startsWith("http://")) {
                        ResearchSource(
                            title = web.title?.trim().orEmpty().ifEmpty { uri },
                            uri = uri,
                        )
                    } else {
                        null
                    }
                }
                .distinctBy { it.uri }

            val queries = grounding?.webSearchQueries.orEmpty()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinct()

            ResearchResult(
                answer = answer,
                sources = sources,
                searchQueries = queries,
                isGrounded = sources.isNotEmpty() || queries.isNotEmpty(),
            )
        }
    }

    fun formatUserError(error: Throwable, isImageGeneration: Boolean = false): String {
        if (error is TimeoutCancellationException) {
            return if (isImageGeneration) {
                "Image generation timed out after 60 seconds. Please try again with a simpler prompt."
            } else {
                "Request timed out. Please check your connection and try again."
            }
        }
        val raw = error.localizedMessage?.trim().orEmpty()
        val lower = raw.lowercase()
        return when {
            error is QuotaExceededException || "quota" in lower || "429" in lower || "rate limit" in lower -> {
                if (isImageGeneration) {
                    "Quota exceeded or billing required. Image generation (gemini-nano-banana-2.1) requires the Firebase Blaze pay-as-you-go plan and available quota. Details: $raw"
                } else {
                    "API quota or rate limit reached. Please wait a moment and retry. Details: $raw"
                }
            }
            "billing" in lower || "blaze" in lower -> {
                "This model requires an active Firebase Blaze billing plan. Details: $raw"
            }
            "app check" in lower || "403" in lower -> {
                "Firebase App Check verification failed (403). Please ensure the app is properly provisioned and retry. Details: $raw"
            }
            else -> raw.ifEmpty { "Something went wrong while contacting Nova AI. Please retry." }
        }
    }
}
