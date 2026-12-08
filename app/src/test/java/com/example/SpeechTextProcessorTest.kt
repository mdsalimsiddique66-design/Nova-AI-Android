package com.example

import com.example.audio.SpeechTextProcessor
import com.example.audio.WakeWordMatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechTextProcessorTest {

    @Test
    fun sanitizeMarkdownStripsFormattingAndSummarizesLongCodeBlocks() {
        val raw = """
            ## Quantum Basics
            **Superposition** lets a `qubit` hold states. Read [more here](https://example.com).
            ```kotlin
            fun veryLongExampleFunction() {
                val a = 1
                val b = 2
                println("Sum is ${'$'}{a + b}")
            }
            ```
        """.trimIndent()

        val cleaned = SpeechTextProcessor.sanitizeMarkdownForSpeech(raw)
        assertTrue(cleaned.contains("Quantum Basics"))
        assertTrue(cleaned.contains("Superposition lets a qubit hold states."))
        assertTrue(cleaned.contains("Read more here."))
        assertTrue(cleaned.contains("Code block in kotlin."))
        assertTrue(!cleaned.contains("**"))
        assertTrue(!cleaned.contains("##"))
        assertTrue(!cleaned.contains("https://example.com"))
    }

    @Test
    fun splitIntoSpeechChunksPreservesDecimalsAndSplitsMultilingualSentences() {
        val english = "Pi is approximately 3.14 in math. That makes circles easy to measure! Ready to try?"
        val enChunks = SpeechTextProcessor.splitIntoSpeechChunks(english)
        assertEquals(3, enChunks.size)
        assertTrue(enChunks[0].text.contains("3.14"))

        val bengali = "নমস্কার, আমি নোভা এআই। আজ আপনাকে কীভাবে সাহায্য করতে পারি? বলুন!"
        val bnChunks = SpeechTextProcessor.splitIntoSpeechChunks(bengali)
        assertEquals(3, bnChunks.size)
        assertTrue(bnChunks[0].text.endsWith("।"))

        val hindi = "नमस्ते, मैं नोवा एआई हूँ। आज मैं आपकी क्या मदद कर सकता हूँ?"
        val hiChunks = SpeechTextProcessor.splitIntoSpeechChunks(hindi)
        assertEquals(2, hiChunks.size)
    }

    @Test
    fun splitIntoSpeechChunksBoundsVeryLongRunOnSentences() {
        val longText = List(40) { "artificial intelligence voice synthesis" }.joinToString(", ")
        val chunks = SpeechTextProcessor.splitIntoSpeechChunks(longText, maxChunkChars = 160)
        assertTrue(chunks.size >= 8)
        assertTrue(chunks.all { it.text.length <= 165 })
    }

    @Test
    fun extractCompleteSentenceStreamsIncrementallyFromBuffer() {
        val buf = StringBuilder("Hello there, ")
        assertNull(SpeechTextProcessor.extractCompleteSentence(buf))

        buf.append("welcome to Nova Live voice mode. Next sentence is still")
        val first = SpeechTextProcessor.extractCompleteSentence(buf)
        assertEquals("Hello there, welcome to Nova Live voice mode.", first)
        assertEquals(" Next sentence is still", buf.toString())

        assertNull(SpeechTextProcessor.extractCompleteSentence(buf))
        buf.append(" streaming now!")
        val second = SpeechTextProcessor.extractCompleteSentence(buf)
        assertEquals("Next sentence is still streaming now!", second)
    }

    @Test
    fun wakeWordMatcherDetectsEnglishBengaliHindiAndTrailingCommands() {
        val plain = WakeWordMatcher.match("Hey Nova")
        assertNotNull(plain)
        assertEquals("", plain!!.trailingCommand)

        val withCmd = WakeWordMatcher.match("Hey Nova, explain black holes in simple words")
        assertNotNull(withCmd)
        assertEquals("explain black holes in simple words", withCmd!!.trailingCommand)

        val okNova = WakeWordMatcher.match("Okay Nova what is the speed of light?")
        assertNotNull(okNova)
        assertEquals("what is the speed of light?", okNova!!.trailingCommand)

        val hiNova = WakeWordMatcher.match("hi nova")
        assertNotNull(hiNova)

        val bengali = WakeWordMatcher.match("হে নোভা আজকের বিজ্ঞান প্রশ্ন বলো")
        assertNotNull(bengali)
        assertEquals("আজকের বিজ্ঞান প্রশ্ন বলো", bengali!!.trailingCommand)

        val bengaliAlt = WakeWordMatcher.match("হেই নোভা")
        assertNotNull(bengaliAlt)

        val hindi = WakeWordMatcher.match("हे नोवा एक कहानी सुनाओ")
        assertNotNull(hindi)
        assertEquals("एक कहानी सुनाओ", hindi!!.trailingCommand)
    }

    @Test
    fun wakeWordMatcherRejectsUnrelatedSpeech() {
        assertNull(WakeWordMatcher.match(""))
        assertNull(WakeWordMatcher.match("Hey there how are you doing today"))
        assertNull(WakeWordMatcher.match("Supernova explosions create heavy elements"))
        assertNull(WakeWordMatcher.match("আমি আজ বই পড়ছি"))
    }
}
