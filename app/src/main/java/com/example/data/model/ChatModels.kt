package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

/**
 * Exact validation bounds aligned 1:1 with firestore.rules.
 */
object ChatConstants {
    const val MAX_TITLE_LENGTH = 120
    const val MAX_PREVIEW_LENGTH = 240
    const val MAX_MESSAGE_LENGTH = 32_000
    const val MAX_SEQUENCE = 100_000L
    const val MAX_HISTORY_TURNS_FOR_AI = 24
    const val MAX_DISPLAY_CHATS = 100L
    const val BATCH_DELETE_CHUNK_SIZE = 400
    const val DEFAULT_LANGUAGE_CODE = "auto"
}

private val VALID_LANGUAGE_CODE_REGEX = Regex("^[a-z]{2,5}(-[a-z0-9]{2,4})?$")

fun sanitizeLanguageCode(raw: String?): String {
    val cleaned = raw?.trim()?.lowercase().orEmpty()
    return if (cleaned.length in 2..10 && VALID_LANGUAGE_CODE_REGEX.matches(cleaned)) {
        cleaned
    } else {
        ChatConstants.DEFAULT_LANGUAGE_CODE
    }
}

fun containsBengaliScript(text: String): Boolean =
    text.any { it in '\u0980'..'\u09FF' }

/**
 * Automatically detects the primary language/script code of a user message for lightweight
 * conversation badges and metadata. Actual reply language matching is handled dynamically by
 * Gemini across all world languages.
 */
fun detectLanguageCode(text: String): String {
    if (text.isBlank()) return ChatConstants.DEFAULT_LANGUAGE_CODE

    var bengali = 0
    var devanagari = 0
    var arabic = 0
    var urduHint = false
    var cjk = 0
    var japaneseKana = 0
    var korean = 0
    var cyrillic = 0
    var thai = 0
    var tamil = 0
    var telugu = 0
    var hebrew = 0
    var greek = 0

    for (ch in text) {
        when (ch) {
            in '\u0980'..'\u09FF' -> bengali++
            in '\u0900'..'\u097F' -> devanagari++
            in '\u0600'..'\u06FF', in '\u0750'..'\u077F' -> {
                arabic++
                if (ch in setOf('پ', 'چ', 'ژ', 'گ', 'ٹ', 'ڈ', 'ڑ', 'ں', 'ے', 'ہ')) {
                    urduHint = true
                }
            }
            in '\u3040'..'\u30FF' -> japaneseKana++
            in '\u4E00'..'\u9FFF' -> cjk++
            in '\uAC00'..'\uD7AF', in '\u1100'..'\u11FF' -> korean++
            in '\u0400'..'\u04FF' -> cyrillic++
            in '\u0E00'..'\u0E7F' -> thai++
            in '\u0B80'..'\u0BFF' -> tamil++
            in '\u0C00'..'\u0C7F' -> telugu++
            in '\u0590'..'\u05FF' -> hebrew++
            in '\u0370'..'\u03FF' -> greek++
        }
    }

    if (japaneseKana > 0) return "ja"
    if (korean > 0) return "ko"

    val scriptCounts = listOf(
        "bn" to bengali,
        "hi" to devanagari,
        (if (urduHint) "ur" else "ar") to arabic,
        "zh" to cjk,
        "ru" to cyrillic,
        "th" to thai,
        "ta" to tamil,
        "te" to telugu,
        "he" to hebrew,
        "el" to greek,
    )
    val dominant = scriptCounts.maxByOrNull { it.second }
    if (dominant != null && dominant.second > 0) {
        return dominant.first
    }

    // Subtle Latin-script diacritic/keyword hints for common European & global languages
    val lower = text.lowercase()
    return when {
        text.any { it in "ñ¿¡" } || Regex("\\b(qué|cómo|por qué|explica|hola|gracias)\\b").containsMatchIn(lower) -> "es"
        text.any { it in "œæç" } || Regex("\\b(bonjour|merci|comment|pourquoi|explique)\\b").containsMatchIn(lower) -> "fr"
        text.any { it in "ß" } || Regex("\\b(warum|erkläre|hallo|danke|bitte)\\b").containsMatchIn(lower) -> "de"
        text.any { it in "ãõ" } || Regex("\\b(olá|obrigado|como funciona|explique)\\b").containsMatchIn(lower) -> "pt"
        text.any { it in "ğışİ" } -> "tr"
        text.any { it in "ăđơư" } -> "vi"
        else -> "en"
    }
}

fun languageBadgeLabel(code: String): String = when (sanitizeLanguageCode(code)) {
    "bn" -> "বাং"
    "hi" -> "हि"
    "ar" -> "عر"
    "ur" -> "اردو"
    "zh" -> "中"
    "ja" -> "日"
    "ko" -> "한"
    "ru" -> "RU"
    "th" -> "ไทย"
    "ta" -> "த"
    "te" -> "తె"
    "he" -> "עב"
    "el" -> "EL"
    "auto" -> "AI"
    else -> sanitizeLanguageCode(code).uppercase().take(3)
}

fun buildChatTitle(firstPrompt: String): String {
    val cleaned = firstPrompt
        .replace('\n', ' ')
        .replace(Regex("\\s+"), " ")
        .trim()
    if (cleaned.isEmpty()) return "New Chat"
    return if (cleaned.length <= 54) cleaned else cleaned.take(51).trimEnd() + "..."
}

fun buildPreviewText(raw: String): String {
    val cleaned = raw
        .replace(Regex("[#*`>_~]"), "")
        .replace('\n', ' ')
        .replace(Regex("\\s+"), " ")
        .trim()
    return if (cleaned.length <= 120) cleaned else cleaned.take(117).trimEnd() + "..."
}

@Keep
@IgnoreExtraProperties
data class ChatSession(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "New Chat",
    val lastMessagePreview: String = "",
    val language: String = ChatConstants.DEFAULT_LANGUAGE_CODE,
    val messageCount: Long = 0L,
    val pinned: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val chatId: String = "",
    val role: String = "user",
    val text: String = "",
    val sequence: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
) {
    fun belongsToUser(): Boolean = role == "user"
    fun belongsToModel(): Boolean = role == "model"
}

data class StarterPrompt(
    val title: String,
    val subtitle: String,
    val prompt: String,
    val categoryTag: String,
    val highlightSecondary: Boolean = false,
)

val DefaultStarterPrompts: List<StarterPrompt> = listOf(
    StarterPrompt(
        title = "How Black Holes Work",
        subtitle = "Simple science explanation with analogies",
        prompt = "Explain how black holes form and work in simple, beginner-friendly language.",
        categoryTag = "ENGLISH",
        highlightSecondary = false,
    ),
    StarterPrompt(
        title = "সালোকসংশ্লেষণ কী?",
        subtitle = "বাংলায় সহজ ভাষায় ধাপে ধাপে ব্যাখ্যা",
        prompt = "সালোকসংশ্লেষণ কী? সহজ বাংলায় উদাহরণসহ ব্যাখ্যা করো।",
        categoryTag = "বাংলা",
        highlightSecondary = true,
    ),
    StarterPrompt(
        title = "सौरमंडल के रोचक तथ्य",
        subtitle = "सरल हिंदी में 5 महत्वपूर्ण बातें जानें",
        prompt = "सौरमंडल के बारे में 5 रोचक और शैक्षिक तथ्य सरल हिंदी में बताएं।",
        categoryTag = "हिन्दी",
        highlightSecondary = true,
    ),
    StarterPrompt(
        title = "Any Language, Anytime",
        subtitle = "العربية · Español · Français · 中文 · 日本語",
        prompt = "Explain the Pythagorean theorem with a quick real-life example, and show me how to say 'thank you' in 5 different languages.",
        categoryTag = "MULTILINGUAL",
        highlightSecondary = false,
    ),
)
