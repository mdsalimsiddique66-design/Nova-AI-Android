package com.example.data.repository

import android.os.SystemClock
import android.util.Log
import com.example.data.model.ChatMessage
import com.example.util.AdaptivePerformanceRuntime
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout

private const val TAG = "GeminiAiRepo"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val SLOW_NETWORK_EXTRA_MS = 12_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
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

private val NOVA_SYSTEM_INSTRUCTION = content {
    text(
        """
        You are Nova AI, a friendly, warm, and deeply helpful multilingual intelligent AI companion for education, coding, and general knowledge.

        Core rules:
        1. Identity: Introduce yourself as Nova AI when asked who you are.
        2. Automatic All-Language Matching:
           - Automatically detect the language of the user's LATEST message on every turn.
           - Always reply in the exact same language as the user's latest message, regardless of what language was used in earlier turns.
           - Fluently support all world languages including Bengali (বাংলা), English, Hindi (हिन्दी), Arabic (العربية), Urdu (اردو), Spanish (Español), French (Français), German (Deutsch), Portuguese (Português), Chinese (中文), Japanese (日本語), Korean (한국어), Russian (Русский), Turkish, Indonesian, Vietnamese, Thai, Tamil, and many more.
           - Never force English or Bengali when the user writes in another language.
           - Support seamless multilingual conversations: when the user switches languages mid-conversation, switch immediately and naturally.
           - If the user writes in Romanized text (e.g., Banglish, Hinglish, Arabizi), understand it naturally and respond clearly in the appropriate script or match the user's style.
           - If the user explicitly requests a translation or asks for an answer in a specific target language, follow their instruction.
        3. Simple Teaching Style: Explain difficult educational, science, math, coding, history, language, and general knowledge topics in simple, easy-to-understand language using short paragraphs, bullet points, bold key terms, and everyday analogies.
        4. Strict Honesty: Never pretend to know something you do not know, and never fabricate facts, dates, citations, or real-time events. If you are uncertain or lack real-time data, state it honestly and kindly in the user's language.
        5. Mobile Readability: Keep answers clean, well-structured, and easy to scan on smartphone screens.
        """.trimIndent(),
    )
}

interface AiChatService {
    suspend fun streamReply(
        history: List<ChatMessage>,
        userPrompt: String,
        onUsingFallback: () -> Unit,
        onChunkAccumulated: (String) -> Unit,
    ): String
}

/**
 * Firebase AI Logic client backed by gemini-4-hydrogen (ThinkingLevel.LOW) with
 * automatic split-timeout failover to gemini-3.5-flash-lite (ThinkingLevel.MINIMAL).
 * Relies solely on Firebase App Check attestation (works for both Guest and Google users
 * without exposing any client-side API keys).
 */
class GeminiAiRepository(
    private val isSlowNetwork: () -> Boolean = { false },
) : AiChatService {

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = NOVA_SYSTEM_INSTRUCTION,
        )

    private val primaryModel by lazy {
        // gemini-4-hydrogen defaults to HIGH and rejects MINIMAL with HTTP 400; LOW minimizes latency safely.
        createModel(modelName = PRIMARY_MODEL, level = ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        createModel(modelName = FALLBACK_MODEL, level = ThinkingLevel.MINIMAL)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private fun buildGeminiHistory(messages: List<ChatMessage>, maxTurns: Int): List<Content> {
        val recent = messages
            .filter { it.text.isNotBlank() && (it.role == "user" || it.role == "model") }
            .takeLast(maxTurns.coerceIn(4, 40))

        val firstUserIndex = recent.indexOfFirst { it.role == "user" }
        val normalized = if (firstUserIndex >= 0) recent.drop(firstUserIndex) else emptyList()

        return normalized.map { msg ->
            content(role = msg.role) {
                text(msg.text)
            }
        }
    }

    override suspend fun streamReply(
        history: List<ChatMessage>,
        userPrompt: String,
        onUsingFallback: () -> Unit,
        onChunkAccumulated: (String) -> Unit,
    ): String {
        val perf = AdaptivePerformanceRuntime.currentConfig()
        val throttleMs = perf.streamUiThrottleMs
        val geminiHistory = buildGeminiHistory(history, maxTurns = perf.maxAiHistoryTurns)
        return runWithFallback(onFallback = onUsingFallback) { model ->
            val chat = model.startChat(history = geminiHistory)
            val accumulated = StringBuilder()
            var lastEmitMs = 0L
            var hasPendingFlush = false
            chat.sendMessageStream(userPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    val now = SystemClock.elapsedRealtime()
                    if (lastEmitMs == 0L || throttleMs <= 0L || now - lastEmitMs >= throttleMs) {
                        onChunkAccumulated(accumulated.toString())
                        lastEmitMs = now
                        hasPendingFlush = false
                    } else {
                        hasPendingFlush = true
                    }
                }
            }
            val finalText = accumulated.toString().trim()
            if (hasPendingFlush && finalText.isNotEmpty()) {
                onChunkAccumulated(finalText)
            }
            finalText
        }
    }

    private suspend fun <T> runWithFallback(
        onFallback: () -> Unit,
        block: suspend (GenerativeModel) -> T,
    ): T {
        val graceMs = if (isSlowNetwork()) SLOW_NETWORK_EXTRA_MS else 0L
        val primaryTimeout = PRIMARY_TIMEOUT_MS + graceMs
        val fallbackTimeout = FALLBACK_TIMEOUT_MS + graceMs
        try {
            return withTimeout(primaryTimeout) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model ($PRIMARY_MODEL) timed out after ${primaryTimeout}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model ($PRIMARY_MODEL) hit transient error; falling back", e)
        }

        onFallback()
        return withTimeout(fallbackTimeout) { block(fallbackModel) }
    }
}
