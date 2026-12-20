package com.harputoglu.orhun.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TranslatorTest {

    @Test
    fun languageListCoversTurkicAndInternationalLanguages() {
        assertTrue(Translator.LANGUAGES.size >= 30)
        listOf("fr", "en", "tr", "az", "kk", "uz", "tk", "ky", "tt", "ba", "ug", "sah", "la", "ar", "ru")
            .forEach { code ->
                assertTrue("Code manquant : $code", Translator.LANGUAGES.containsKey(code))
            }
        assertEquals("Français", Translator.LANGUAGES["fr"])
        assertEquals("Azéri", Translator.LANGUAGES["az"])
    }

    @Test
    fun languageListContainsAllTurkicLanguagesAndClassicalLatin() {
        val turkic = listOf(
            "tr", "az", "tk", "uz", "kk", "ky", "ug", "tt", "ba", "cv", "sah", "gag", "kaa",
            "kum", "nog", "crh", "krc", "alt", "kjh", "tyv", "cjs", "dlg", "kmz", "afsh",
            "qxq", "slr", "ybe", "klj", "argh"
        )
        assertEquals(29, turkic.size)
        turkic.forEach { code ->
            assertTrue("Langue turcique manquante : $code", Translator.LANGUAGES.containsKey(code))
        }
        assertTrue(Translator.TURKIC_CODES.all { Translator.LANGUAGES.containsKey(it) })
        assertTrue(Translator.LANGUAGES.containsKey("la"))
        assertEquals(42, Translator.LANGUAGES.size)
        assertEquals("Latin", Translator.LANGUAGES["la"])
        assertEquals("Tchouvache", Translator.LANGUAGES["cv"])
    }

    @Test
    fun promptWorksForNewTurkicLanguages() {
        assertTrue(Translator.buildPrompt("Bonjour", "cv").contains("Tchouvache"))
        assertTrue(Translator.buildPrompt("Bonjour", "sah").contains("Yakoute"))
        assertTrue(Translator.buildPrompt("Bonjour", "kjh").contains("Khakas"))
    }

    @Test
    fun promptNamesTargetLanguage() {
        val prompt = Translator.buildPrompt("Bonjour le monde", "en")
        assertTrue(prompt.contains("Anglais"))
        assertTrue(prompt.contains("Bonjour le monde"))
        assertTrue(prompt.contains("uniquement"))
    }

    @Test
    fun promptWorksForTurkicLanguages() {
        val prompt = Translator.buildPrompt("Merhaba", "kk")
        assertTrue(prompt.contains("Kazakh"))
        assertTrue(prompt.contains("Merhaba"))
    }

    @Test
    fun promptAcceptsUppercaseCodes() {
        val prompt = Translator.buildPrompt("Hello", "TR")
        assertTrue(prompt.contains("Turc"))
    }

    @Test
    fun promptMentionsClassicalLatin() {
        val prompt = Translator.buildPrompt("La guerre des Gaules", "la")
        assertTrue(prompt.contains("Latin"))
        assertTrue(prompt.contains("latin classique"))
    }

    @Test
    fun unknownCodeIsKeptAsIs() {
        val prompt = Translator.buildPrompt("Test", "xx-yy")
        assertTrue(prompt.contains("xx-yy"))
    }

    @Test
    fun promptTrimsText() {
        val prompt = Translator.buildPrompt("   Salut   ", "en")
        assertTrue(prompt.contains("Salut"))
        assertFalse(prompt.contains("   Salut"))
    }

    @Test
    fun emptyTargetFallsBackToEnglish() {
        val prompt = Translator.buildPrompt("Test", "  ")
        assertTrue(prompt.contains("Anglais"))
    }
}
