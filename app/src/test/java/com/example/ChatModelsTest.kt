package com.example

import com.example.data.model.ChatConstants
import com.example.data.model.DefaultStarterPrompts
import com.example.data.model.buildChatTitle
import com.example.data.model.buildPreviewText
import com.example.data.model.containsBengaliScript
import com.example.data.model.detectLanguageCode
import com.example.data.model.languageBadgeLabel
import com.example.data.model.sanitizeLanguageCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatModelsTest {

    @Test
    fun detectsGlobalLanguagesAutomatically() {
        assertTrue(containsBengaliScript("সালোকসংশ্লেষণ কী?"))
        assertFalse(containsBengaliScript("What is photosynthesis?"))

        assertEquals("bn", detectLanguageCode("বাংলাদেশের রাজধানী কোথায়?"))
        assertEquals("en", detectLanguageCode("What is photosynthesis?"))
        assertEquals("hi", detectLanguageCode("प्रकाश संश्लेषण क्या है?"))
        assertEquals("ar", detectLanguageCode("ما هو التمثيل الضوئي؟"))
        assertEquals("ur", detectLanguageCode("پاکستان کا دارالحکومت کیا ہے؟"))
        assertEquals("zh", detectLanguageCode("什么是光合作用？"))
        assertEquals("ja", detectLanguageCode("光合成とは何ですか？"))
        assertEquals("ko", detectLanguageCode("광합성이란 무엇인가요?"))
        assertEquals("ru", detectLanguageCode("Что такое фотосинтез?"))
        assertEquals("es", detectLanguageCode("¿Cómo funciona la fotosíntesis?"))
        assertEquals("fr", detectLanguageCode("Bonjour, comment fonctionne la gravité ?"))
        assertEquals("de", detectLanguageCode("Erkläre mir bitte die Schwerkraft."))
    }

    @Test
    fun sanitizesLanguageCodesToMatchFirestoreRules() {
        assertEquals("bn", sanitizeLanguageCode("BN"))
        assertEquals("hi", sanitizeLanguageCode(" hi "))
        assertEquals("pt-br", sanitizeLanguageCode("pt-BR"))
        assertEquals("auto", sanitizeLanguageCode("INVALID_123!"))
        assertEquals("auto", sanitizeLanguageCode("x"))
        assertEquals("auto", sanitizeLanguageCode(null))
    }

    @Test
    fun formatsCompactLanguageBadges() {
        assertEquals("বাং", languageBadgeLabel("bn"))
        assertEquals("हि", languageBadgeLabel("hi"))
        assertEquals("عر", languageBadgeLabel("ar"))
        assertEquals("中", languageBadgeLabel("zh"))
        assertEquals("日", languageBadgeLabel("ja"))
        assertEquals("한", languageBadgeLabel("ko"))
        assertEquals("EN", languageBadgeLabel("en"))
        assertEquals("ES", languageBadgeLabel("es"))
        assertEquals("AI", languageBadgeLabel("auto"))
    }

    @Test
    fun titleAndPreviewStayWithinFirestoreRuleBounds() {
        val veryLongPrompt = "Explain quantum entanglement ".repeat(30)
        val title = buildChatTitle(veryLongPrompt)
        val preview = buildPreviewText("**Bold** `code` $veryLongPrompt")
        assertTrue(title.length in 1..ChatConstants.MAX_TITLE_LENGTH)
        assertTrue(preview.length <= ChatConstants.MAX_PREVIEW_LENGTH)
        assertFalse(preview.contains("**"))
        assertEquals("New Chat", buildChatTitle("   \n  "))
    }

    @Test
    fun defaultStarterPromptsShowcaseMultilingualSupport() {
        assertEquals(4, DefaultStarterPrompts.size)
        assertTrue(DefaultStarterPrompts.any { it.categoryTag == "ENGLISH" })
        assertTrue(DefaultStarterPrompts.any { it.categoryTag == "বাংলা" })
        assertTrue(DefaultStarterPrompts.any { it.categoryTag == "हिन्दी" })
    }
}
