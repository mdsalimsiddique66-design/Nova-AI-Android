package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LocalShisColors
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.theme.fontFamilyForText
import kotlinx.coroutines.delay

private sealed interface MarkdownBlock {
    data class Heading(val level: Int, val text: String) : MarkdownBlock
    data class Bullet(val text: String) : MarkdownBlock
    data class Numbered(val marker: String, val text: String) : MarkdownBlock
    data class Paragraph(val text: String) : MarkdownBlock
    data class Code(val language: String, val code: String) : MarkdownBlock
}

/**
 * Lightweight, zero-WebView Markdown renderer optimized for fast scrolling and low RAM usage
 * on Android devices with 4GB RAM, with automatic Noto Sans Bengali support.
 */
@Composable
fun MarkdownText(
    content: String,
    textColor: Color,
    showStreamingCursor: Boolean = false,
    onCopyCode: (String) -> Unit = {},
    highlightedSentence: String? = null,
    highlightedWord: String? = null,
    modifier: Modifier = Modifier,
) {
    val shisColors = LocalShisColors.current
    val inlineCodeBg = MaterialTheme.colorScheme.surfaceContainerHigh
    val inlineCodeFg = MaterialTheme.colorScheme.secondary
    val accentBulletColor = MaterialTheme.colorScheme.primary
    val sentenceHighlightBg = MaterialTheme.colorScheme.secondary.copy(alpha = if (shisColors.isDark) 0.22f else 0.18f)
    val wordHighlightBg = MaterialTheme.colorScheme.secondary.copy(alpha = if (shisColors.isDark) 0.48f else 0.36f)
    val blocks = remember(content) { parseMarkdownBlocks(content) }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        blocks.forEachIndexed { index, block ->
            val isLast = index == blocks.lastIndex
            val cursorSuffix = if (showStreamingCursor && isLast) " ▍" else ""
            when (block) {
                is MarkdownBlock.Heading -> {
                    val fontSize = when (block.level) {
                        1 -> 18.sp
                        2 -> 16.5.sp
                        else -> 15.5.sp
                    }
                    val blockFont = fontFamilyForText(block.text)
                    val fontFamily = if (blockFont == com.example.ui.theme.PlusJakartaSansFontFamily) {
                        SpaceGroteskFontFamily
                    } else {
                        blockFont
                    }
                    Spacer(modifier = Modifier.height(if (index == 0) 0.dp else 4.dp))
                    Text(
                        text = buildInlineAnnotatedString(
                            text = block.text + cursorSuffix,
                            codeBg = inlineCodeBg,
                            codeFg = inlineCodeFg,
                            highlightedSentence = highlightedSentence,
                            highlightedWord = highlightedWord,
                            sentenceBg = sentenceHighlightBg,
                            wordBg = wordHighlightBg,
                        ),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = fontSize,
                            fontWeight = FontWeight.Bold,
                            fontFamily = fontFamily,
                            lineHeight = (fontSize.value + 7f).sp,
                            textDirection = TextDirection.Content,
                        ),
                        color = textColor,
                    )
                }

                is MarkdownBlock.Bullet -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Text(
                            text = "•",
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontWeight = FontWeight.Bold,
                            ),
                            color = accentBulletColor,
                            modifier = Modifier.padding(end = 8.dp, top = 0.dp),
                        )
                        Text(
                            text = buildInlineAnnotatedString(
                                text = block.text + cursorSuffix,
                                codeBg = inlineCodeBg,
                                codeFg = inlineCodeFg,
                                highlightedSentence = highlightedSentence,
                                highlightedWord = highlightedWord,
                                sentenceBg = sentenceHighlightBg,
                                wordBg = wordHighlightBg,
                            ),
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontFamily = fontFamilyForText(block.text),
                                lineHeight = 23.sp,
                                textDirection = TextDirection.Content,
                            ),
                            color = textColor,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                is MarkdownBlock.Numbered -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Text(
                            text = block.marker,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = accentBulletColor,
                            modifier = Modifier.padding(end = 7.dp),
                        )
                        Text(
                            text = buildInlineAnnotatedString(
                                text = block.text + cursorSuffix,
                                codeBg = inlineCodeBg,
                                codeFg = inlineCodeFg,
                                highlightedSentence = highlightedSentence,
                                highlightedWord = highlightedWord,
                                sentenceBg = sentenceHighlightBg,
                                wordBg = wordHighlightBg,
                            ),
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontFamily = fontFamilyForText(block.text),
                                lineHeight = 23.sp,
                                textDirection = TextDirection.Content,
                            ),
                            color = textColor,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                is MarkdownBlock.Code -> {
                    CodeBlockCard(
                        language = block.language,
                        code = block.code,
                        backgroundColor = shisColors.codeBlockBackground,
                        headerColor = shisColors.codeBlockHeader,
                        borderColor = shisColors.aiBubbleBorder,
                        onCopyCode = onCopyCode,
                    )
                }

                is MarkdownBlock.Paragraph -> {
                    Text(
                        text = buildInlineAnnotatedString(
                            text = block.text + cursorSuffix,
                            codeBg = inlineCodeBg,
                            codeFg = inlineCodeFg,
                            highlightedSentence = highlightedSentence,
                            highlightedWord = highlightedWord,
                            sentenceBg = sentenceHighlightBg,
                            wordBg = wordHighlightBg,
                        ),
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontFamily = fontFamilyForText(block.text),
                            lineHeight = 23.5.sp,
                            textDirection = TextDirection.Content,
                        ),
                        color = textColor,
                    )
                }
            }
        }
    }
}

@Composable
private fun CodeBlockCard(
    language: String,
    code: String,
    backgroundColor: Color,
    headerColor: Color,
    borderColor: Color,
    onCopyCode: (String) -> Unit,
) {
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(1800)
            copied = false
        }
    }

    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .clip(shape)
            .background(backgroundColor)
            .border(1.dp, borderColor.copy(alpha = 0.6f), shape),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(headerColor)
                .padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = language.ifBlank { "code" }.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary,
            )
            IconButton(
                onClick = {
                    onCopyCode(code)
                    copied = true
                },
                modifier = Modifier.size(36.dp),
            ) {
                Icon(
                    imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                    contentDescription = "Copy code block",
                    tint = if (copied) LocalShisColors.current.liveStatusDot else Color.White.copy(alpha = 0.8f),
                    modifier = Modifier.size(16.dp),
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(12.dp),
        ) {
            Text(
                text = code,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                ),
                color = Color.White.copy(alpha = 0.92f),
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
    }
}

private val NUMBERED_LINE_REGEX = Regex("^(\\d+\\.|[০-৯]+\\.)\\s+(.*)$")
private val HEADING_LINE_REGEX = Regex("^(#{1,3})\\s+(.*)$")

private fun parseMarkdownBlocks(raw: String): List<MarkdownBlock> {
    if (raw.isEmpty()) return emptyList()
    val lines = raw.replace("\r\n", "\n").split("\n")
    val blocks = mutableListOf<MarkdownBlock>()
    val paragraphBuffer = StringBuilder()

    var inCodeBlock = false
    var codeLang = ""
    val codeBuffer = StringBuilder()

    fun flushParagraph() {
        val text = paragraphBuffer.toString().trim()
        if (text.isNotEmpty()) {
            blocks.add(MarkdownBlock.Paragraph(text))
        }
        paragraphBuffer.clear()
    }

    for (line in lines) {
        val trimmedStart = line.trimStart()
        if (trimmedStart.startsWith("```")) {
            if (!inCodeBlock) {
                flushParagraph()
                inCodeBlock = true
                codeLang = trimmedStart.removePrefix("```").trim()
                codeBuffer.clear()
            } else {
                blocks.add(MarkdownBlock.Code(codeLang, codeBuffer.toString().trimEnd()))
                inCodeBlock = false
                codeLang = ""
                codeBuffer.clear()
            }
            continue
        }

        if (inCodeBlock) {
            if (codeBuffer.isNotEmpty()) codeBuffer.append('\n')
            codeBuffer.append(line)
            continue
        }

        if (trimmedStart.isEmpty()) {
            flushParagraph()
            continue
        }

        val headingMatch = HEADING_LINE_REGEX.matchEntire(trimmedStart)
        if (headingMatch != null) {
            flushParagraph()
            val level = headingMatch.groupValues[1].length
            val text = headingMatch.groupValues[2].trim()
            blocks.add(MarkdownBlock.Heading(level, text))
            continue
        }

        if (trimmedStart.startsWith("- ") || trimmedStart.startsWith("* ") || trimmedStart.startsWith("• ")) {
            flushParagraph()
            blocks.add(MarkdownBlock.Bullet(trimmedStart.drop(2).trim()))
            continue
        }

        val numMatch = NUMBERED_LINE_REGEX.matchEntire(trimmedStart)
        if (numMatch != null) {
            flushParagraph()
            blocks.add(MarkdownBlock.Numbered(numMatch.groupValues[1], numMatch.groupValues[2].trim()))
            continue
        }

        if (paragraphBuffer.isNotEmpty()) {
            paragraphBuffer.append('\n')
        }
        paragraphBuffer.append(line)
    }

    if (inCodeBlock && codeBuffer.isNotEmpty()) {
        blocks.add(MarkdownBlock.Code(codeLang, codeBuffer.toString().trimEnd()))
    } else {
        flushParagraph()
    }

    return blocks
}

private fun buildInlineAnnotatedString(
    text: String,
    codeBg: Color,
    codeFg: Color,
    highlightedSentence: String? = null,
    highlightedWord: String? = null,
    sentenceBg: Color = Color.Transparent,
    wordBg: Color = Color.Transparent,
): AnnotatedString = buildAnnotatedString {
    var i = 0
    val len = text.length
    while (i < len) {
        when {
            text.startsWith("**", i) -> {
                val end = text.indexOf("**", i + 2)
                if (end != -1) {
                    pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                    append(text.substring(i + 2, end))
                    pop()
                    i = end + 2
                } else {
                    append("**")
                    i += 2
                }
            }

            text[i] == '`' -> {
                val end = text.indexOf('`', i + 1)
                if (end != -1) {
                    pushStyle(
                        SpanStyle(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.5.sp,
                            background = codeBg,
                            color = codeFg,
                        ),
                    )
                    append(" ${text.substring(i + 1, end)} ")
                    pop()
                    i = end + 1
                } else {
                    append('`')
                    i++
                }
            }

            text[i] == '*' && (i + 1 < len && text[i + 1] != ' ' && text[i + 1] != '*') -> {
                val end = text.indexOf('*', i + 1)
                if (end != -1 && text[end - 1] != ' ') {
                    pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                    append(text.substring(i + 1, end))
                    pop()
                    i = end + 1
                } else {
                    append('*')
                    i++
                }
            }

            else -> {
                append(text[i])
                i++
            }
        }
    }

    val needle = highlightedSentence?.trim().orEmpty()
    if (needle.length >= 4 && sentenceBg != Color.Transparent) {
        val plain = toAnnotatedString().text
        val matchStart = plain.indexOf(needle, ignoreCase = true).let { direct ->
            if (direct >= 0) direct
            else {
                val probe = needle.take(28).trim()
                if (probe.length >= 6) plain.indexOf(probe, ignoreCase = true) else -1
            }
        }
        if (matchStart >= 0) {
            val matchEnd = (matchStart + needle.length).coerceAtMost(plain.length)
            addStyle(SpanStyle(background = sentenceBg), matchStart, matchEnd)

            val word = highlightedWord?.trim().orEmpty()
            if (word.isNotEmpty() && wordBg != Color.Transparent) {
                val wordIdx = plain.indexOf(word, startIndex = matchStart, ignoreCase = true)
                if (wordIdx in matchStart until matchEnd) {
                    val wordEnd = (wordIdx + word.length).coerceAtMost(matchEnd)
                    addStyle(
                        SpanStyle(background = wordBg, fontWeight = FontWeight.Bold),
                        wordIdx,
                        wordEnd,
                    )
                }
            }
        }
    }
}
