package com.example.data.model

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Slideshow
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector

enum class MainTab {
    HOME,
    CHAT,
    CREATE,
    HISTORY,
    SETTINGS,
}

enum class ToolCategory(val label: String) {
    ALL("All"),
    MEDIA("Media"),
    LEARN("Learn & Write"),
    DOCS("Docs & Dev"),
    WEB("Voice & Web"),
}

enum class AiToolId {
    CHAT,
    LIVE_ASSISTANT,
    PHOTO_GENERATOR,
    VIDEO_GENERATOR,
    VOICE_ASSISTANT,
    IMAGE_UNDERSTANDING,
    CODING_ASSISTANT,
    PDF_ASSISTANT,
    STUDY_TOOLS,
    WRITING_TOOLS,
    RESEARCH,
    MUSIC_AUDIO,
    PRESENTATION_MAKER,
}

data class AiToolDescriptor(
    val id: AiToolId,
    val title: String,
    val shortTitle: String,
    val description: String,
    val badge: String,
    val category: ToolCategory,
    val icon: ImageVector,
    val accentStart: Color,
    val accentEnd: Color,
    val featured: Boolean = false,
)

val NovaAiTools: List<AiToolDescriptor> = listOf(
    AiToolDescriptor(
        id = AiToolId.CHAT,
        title = "AI Chat",
        shortTitle = "AI Chat",
        description = "Multilingual Gemini chat with auto language detection & history.",
        badge = "Live",
        category = ToolCategory.LEARN,
        icon = Icons.Rounded.AutoAwesome,
        accentStart = Color(0xFF2563EB),
        accentEnd = Color(0xFF8B5CF6),
        featured = true,
    ),
    AiToolDescriptor(
        id = AiToolId.LIVE_ASSISTANT,
        title = "Nova Live AI",
        shortTitle = "Nova Live",
        description = "Hands-free live voice chat with Hey Nova & instant interrupt.",
        badge = "Live",
        category = ToolCategory.WEB,
        icon = Icons.Rounded.RecordVoiceOver,
        accentStart = Color(0xFF06B6D4),
        accentEnd = Color(0xFFA855F7),
        featured = true,
    ),
    AiToolDescriptor(
        id = AiToolId.PHOTO_GENERATOR,
        title = "AI Photo Generator",
        shortTitle = "Photo AI",
        description = "Generate & edit crisp visuals with Gemini Nano Banana 2.1.",
        badge = "Blaze",
        category = ToolCategory.MEDIA,
        icon = Icons.Rounded.Image,
        accentStart = Color(0xFF0EA5E9),
        accentEnd = Color(0xFF6366F1),
        featured = true,
    ),
    AiToolDescriptor(
        id = AiToolId.VIDEO_GENERATOR,
        title = "AI Video Studio",
        shortTitle = "Video AI",
        description = "Scene-by-scene storyboard, Veo prompts & keyframe previews.",
        badge = "Storyboard",
        category = ToolCategory.MEDIA,
        icon = Icons.Rounded.Videocam,
        accentStart = Color(0xFF7C3AED),
        accentEnd = Color(0xFFEC4899),
        featured = false,
    ),
    AiToolDescriptor(
        id = AiToolId.VOICE_ASSISTANT,
        title = "AI Voice Assistant",
        shortTitle = "Voice AI",
        description = "Hands-free speech-to-text, Gemini replies & auto-locale TTS.",
        badge = "Voice",
        category = ToolCategory.WEB,
        icon = Icons.Rounded.Mic,
        accentStart = Color(0xFF06B6D4),
        accentEnd = Color(0xFF3B82F6),
        featured = true,
    ),
    AiToolDescriptor(
        id = AiToolId.IMAGE_UNDERSTANDING,
        title = "Image Understanding",
        shortTitle = "Vision AI",
        description = "Upload any photo for visual Q&A, OCR & diagram breakdowns.",
        badge = "Vision",
        category = ToolCategory.MEDIA,
        icon = Icons.Rounded.ImageSearch,
        accentStart = Color(0xFF3B82F6),
        accentEnd = Color(0xFF06B6D4),
        featured = true,
    ),
    AiToolDescriptor(
        id = AiToolId.CODING_ASSISTANT,
        title = "AI Coding Assistant",
        shortTitle = "Code AI",
        description = "Generate, explain, debug & format Kotlin, Python, JS & HTML.",
        badge = "Dev",
        category = ToolCategory.DOCS,
        icon = Icons.Rounded.Code,
        accentStart = Color(0xFF10B981),
        accentEnd = Color(0xFF2563EB),
        featured = true,
    ),
    AiToolDescriptor(
        id = AiToolId.PDF_ASSISTANT,
        title = "AI PDF Assistant",
        shortTitle = "PDF AI",
        description = "Upload PDFs to summarize, extract key points & ask questions.",
        badge = "Docs",
        category = ToolCategory.DOCS,
        icon = Icons.Rounded.PictureAsPdf,
        accentStart = Color(0xFFF43F5E),
        accentEnd = Color(0xFF7C3AED),
        featured = false,
    ),
    AiToolDescriptor(
        id = AiToolId.STUDY_TOOLS,
        title = "AI Study Tools",
        shortTitle = "Study AI",
        description = "Homework, math solver, interactive quizzes & flip flashcards.",
        badge = "Learn",
        category = ToolCategory.LEARN,
        icon = Icons.Rounded.School,
        accentStart = Color(0xFF6366F1),
        accentEnd = Color(0xFF0EA5E9),
        featured = false,
    ),
    AiToolDescriptor(
        id = AiToolId.WRITING_TOOLS,
        title = "AI Writing Tools",
        shortTitle = "Write AI",
        description = "Stories, essays, emails, grammar fixes, summaries & translate.",
        badge = "Write",
        category = ToolCategory.LEARN,
        icon = Icons.Rounded.EditNote,
        accentStart = Color(0xFF8B5CF6),
        accentEnd = Color(0xFFA855F7),
        featured = false,
    ),
    AiToolDescriptor(
        id = AiToolId.RESEARCH,
        title = "AI Web Research",
        shortTitle = "Research",
        description = "Google Search grounded answers with source links & fact checks.",
        badge = "Search",
        category = ToolCategory.WEB,
        icon = Icons.Rounded.TravelExplore,
        accentStart = Color(0xFF0284C7),
        accentEnd = Color(0xFF14B8A6),
        featured = true,
    ),
    AiToolDescriptor(
        id = AiToolId.MUSIC_AUDIO,
        title = "AI Music & Audio",
        shortTitle = "Audio AI",
        description = "Speech synthesis (WAV export), audio transcription & lyrics.",
        badge = "Audio",
        category = ToolCategory.MEDIA,
        icon = Icons.Rounded.GraphicEq,
        accentStart = Color(0xFFD946EF),
        accentEnd = Color(0xFF6366F1),
        featured = false,
    ),
    AiToolDescriptor(
        id = AiToolId.PRESENTATION_MAKER,
        title = "Presentation Maker",
        shortTitle = "Slides AI",
        description = "Build structured slide decks with speaker notes & PDF export.",
        badge = "PDF",
        category = ToolCategory.DOCS,
        icon = Icons.Rounded.Slideshow,
        accentStart = Color(0xFFF59E0B),
        accentEnd = Color(0xFF7C3AED),
        featured = false,
    ),
)

enum class ImageAspectOption(val label: String, val ratioHint: String) {
    SQUARE("1:1", "Square"),
    LANDSCAPE("16:9", "Wide"),
    PORTRAIT("9:16", "Story"),
    PHOTO_4_3("4:3", "Classic"),
    PHOTO_3_4("3:4", "Poster"),
}

sealed interface TextStreamState {
    data object Idle : TextStreamState
    data class Loading(val usingFallback: Boolean = false, val status: String = "Generating with Gemini…") : TextStreamState
    data class Streaming(val text: String, val usingFallback: Boolean = false) : TextStreamState
    data class Success(val text: String) : TextStreamState
    data class Error(val message: String) : TextStreamState
}

data class ResearchSource(
    val title: String,
    val uri: String,
)

data class ResearchResult(
    val answer: String,
    val sources: List<ResearchSource>,
    val searchQueries: List<String>,
    val isGrounded: Boolean,
)

data class QuizQuestion(
    val question: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String,
)

data class FlashcardItem(
    val front: String,
    val back: String,
    val hint: String = "",
)

data class PresentationSlide(
    val slideNumber: Int,
    val title: String,
    val bullets: List<String>,
    val speakerNotes: String,
    val visualSuggestion: String,
)

data class PresentationDeck(
    val title: String,
    val subtitle: String,
    val slides: List<PresentationSlide>,
)

data class VoiceTurn(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val languageCode: String,
)
