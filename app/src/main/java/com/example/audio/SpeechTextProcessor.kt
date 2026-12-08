package com.example.audio

/**
 * Single sentence-level speech unit used by [NovaTtsController] to support
 * unlimited response lengths, accurate pause/resume, and real-time highlighting.
 */
data class SpeechChunk(
    val index: Int,
    val text: String,
    val startOffset: Int,
    val endOffset: Int,
)

data class WakeWordMatch(
    val matchedPhrase: String,
    val trailingCommand: String,
)

object SpeechTextProcessor {
    private val FENCED_CODE_REGEX = Regex("```([a-zA-Z0-9_+#.-]*)\\s*[\\r\\n]+([\\s\\S]*?)```")
    private val MARKDOWN_LINK_REGEX = Regex("\\[([^\\]]+)]\\([^)]+\\)")
    private val HEADING_PREFIX_REGEX = Regex("(?m)^\\s{0,3}#{1,6}\\s+")
    private val BULLET_PREFIX_REGEX = Regex("(?m)^\\s*([-*•]|\\d+\\.|[০-৯]+\\.)\\s+")
    private val INLINE_FORMATTING_REGEX = Regex("(\\*\\*|__|~~|`)")
    private val EMPHASIS_STAR_REGEX = Regex("(?<!\\S)\\*(?=\\S)|(?<=\\S)\\*(?!\\S)")
    private val MULTI_SPACE_REGEX = Regex("[ \\t]+")
    private val MULTI_NEWLINE_REGEX = Regex("\\n{2,}")

    /**
     * Converts Markdown-formatted AI responses into clean, natural-sounding plain text
     * while keeping wording faithful so spoken sentences highlight cleanly inside chat bubbles.
     */
    fun sanitizeMarkdownForSpeech(raw: String): String {
        if (raw.isBlank()) return ""
        var text = raw.replace("\r\n", "\n")

        // Replace long fenced code blocks with a concise spoken cue
        text = FENCED_CODE_REGEX.replace(text) { match ->
            val lang = match.groupValues[1].trim()
            val body = match.groupValues[2].trim()
            if (body.length <= 80 && !body.contains('\n')) {
                body
            } else if (lang.isNotEmpty()) {
                "\nCode block in $lang.\n"
            } else {
                "\nCode block.\n"
            }
        }

        text = MARKDOWN_LINK_REGEX.replace(text, "$1")
        text = HEADING_PREFIX_REGEX.replace(text, "")
        text = BULLET_PREFIX_REGEX.replace(text, "")
        text = INLINE_FORMATTING_REGEX.replace(text, "")
        text = EMPHASIS_STAR_REGEX.replace(text, "")
        text = text.replace("> ", "")
        text = MULTI_SPACE_REGEX.replace(text, " ")
        text = MULTI_NEWLINE_REGEX.replace(text, "\n")
        return text.trim()
    }

    /**
     * Splits sanitized text into sentence-sized chunks suitable for Android TextToSpeech
     * (safely under the 4,000-character engine limit) across English, Bengali (।),
     * Hindi (।), Arabic (؟), CJK (。！？), and other scripts.
     */
    fun splitIntoSpeechChunks(raw: String, maxChunkChars: Int = 360): List<SpeechChunk> {
        val cleaned = sanitizeMarkdownForSpeech(raw)
        if (cleaned.isEmpty()) return emptyList()

        val pieces = mutableListOf<String>()
        val paragraphs = cleaned.split('\n').map { it.trim() }.filter { it.isNotEmpty() }

        for (para in paragraphs) {
            val current = StringBuilder()
            var i = 0
            while (i < para.length) {
                val ch = para[i]
                current.append(ch)
                val isTerminal = isSentenceTerminator(ch)
                val nextIsBoundary = (i + 1 == para.length) || para[i + 1].isWhitespace() || isWideTerminator(ch)
                // Avoid splitting abbreviations or decimal numbers like "3.14"
                val isDecimalDot = ch == '.' && i > 0 && i + 1 < para.length && para[i - 1].isDigit() && para[i + 1].isDigit()

                if (isTerminal && nextIsBoundary && !isDecimalDot && current.length >= 12) {
                    appendBounded(pieces, current.toString().trim(), maxChunkChars)
                    current.clear()
                }
                i++
            }
            val leftover = current.toString().trim()
            if (leftover.isNotEmpty()) {
                appendBounded(pieces, leftover, maxChunkChars)
            }
        }

        var cursor = 0
        return pieces.mapIndexed { idx, sentence ->
            val start = cursor
            val end = start + sentence.length
            cursor = end + 1
            SpeechChunk(index = idx, text = sentence, startOffset = start, endOffset = end)
        }
    }

    /**
     * Extracts the first complete sentence from a streaming token buffer so Live AI
     * can start speaking immediately while Gemini is still generating the rest.
     */
    fun extractCompleteSentence(buffer: StringBuilder, minChars: Int = 24): String? {
        val content = buffer.toString()
        if (content.length < minChars) return null

        for (i in minChars - 1 until content.length) {
            val ch = content[i]
            val isDecimal = ch == '.' && i > 0 && i + 1 < content.length &&
                content[i - 1].isDigit() && content[i + 1].isDigit()
            val isTerminator = (isSentenceTerminator(ch) && !isDecimal &&
                (i + 1 == content.length || content[i + 1].isWhitespace() || isWideTerminator(ch))) ||
                (ch == '\n' && i >= minChars)

            if (isTerminator) {
                val candidate = content.substring(0, i + 1).trim()
                buffer.delete(0, i + 1)
                val clean = sanitizeMarkdownForSpeech(candidate)
                if (clean.isNotBlank()) return clean
                return null
            }
        }

        // Flush on clause comma/semicolon if a very long sentence exceeds 180 chars
        if (content.length >= 180) {
            val splitIdx = content.lastIndexOfAny(charArrayOf(',', ';', '،', '、', ' '), startIndex = 175)
            if (splitIdx >= 60) {
                val candidate = content.substring(0, splitIdx + 1).trim()
                buffer.delete(0, splitIdx + 1)
                val clean = sanitizeMarkdownForSpeech(candidate)
                if (clean.isNotBlank()) return clean
            }
        }
        return null
    }

    private fun isSentenceTerminator(ch: Char): Boolean =
        ch == '.' || ch == '!' || ch == '?' || ch == '।' || ch == '؟' || ch == '。' || ch == '！' || ch == '？'

    private fun isWideTerminator(ch: Char): Boolean =
        ch == '।' || ch == '。' || ch == '！' || ch == '？'

    private fun appendBounded(out: MutableList<String>, text: String, maxChars: Int) {
        if (text.length <= maxChars) {
            out.add(text)
            return
        }
        var remaining = text
        while (remaining.length > maxChars) {
            var cut = remaining.lastIndexOfAny(charArrayOf(',', ';', ':', '—', '–', ' '), startIndex = maxChars)
            if (cut < maxChars / 3) cut = maxChars
            val head = remaining.substring(0, cut).trim()
            if (head.isNotEmpty()) out.add(head)
            remaining = remaining.substring(cut).trimStart(' ', ',', ';', ':')
        }
        if (remaining.isNotEmpty()) out.add(remaining)
    }
}

/**
 * Matches the "Hey Nova" wake phrase across English, Bengali, Hindi, and close ASR transcriptions,
 * extracting any immediate follow-up spoken command (e.g., "Hey Nova explain black holes").
 */
object WakeWordMatcher {
    private val WAKE_PATTERNS: List<Regex> = listOf(
        // Primary English wake phrases + close SpeechRecognizer homophones
        Regex("""(?:^|[\s,.;:!?])(hey\s+nova|hi\s+nova|hello\s+nova|ok(?:ay)?\s+nova|hey\s+noba|hey\s+nava|hey\s+noah)(?:[\s,.;:!?]+(.*)|$)""", RegexOption.IGNORE_CASE),
        // Bengali script variants ("হে নোভা", "হেই নোভা", "হাই নোভা", "ওকে নোভা")
        Regex("""(?:^|[\s,.;:!?।])(হেই?\s*নোভা|হাই\s*নোভা|ওকে\s*নোভা|হ্যালো\s*নোভা)(?:[\s,.;:!?।]+(.*)|$)"""),
        // Hindi Devanagari variants ("हे नोवा", "हाय नोवा", "ओके नोवा")
        Regex("""(?:^|[\s,.;:!?।])(हे\s*नोवा|हाय\s*नोवा|ओके\s*नोवा|हेलो\s*नोवा)(?:[\s,.;:!?।]+(.*)|$)"""),
    )

    fun match(rawTranscript: String): WakeWordMatch? {
        val normalized = rawTranscript.replace(Regex("\\s+"), " ").trim()
        if (normalized.length < 4) return null

        for (pattern in WAKE_PATTERNS) {
            val found = pattern.find(normalized)
            if (found != null) {
                val phrase = found.groupValues[1].trim()
                val trailing = found.groupValues.getOrElse(2) { "" }
                    .trimStart(' ', ',', '.', ':', ';', '!', '?', '।', '-')
                    .trim()
                return WakeWordMatch(matchedPhrase = phrase, trailingCommand = trailing)
            }
        }
        return null
    }
}
