package com.harputoglu.orhun.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartReplyTest {

    @Test
    fun questionInFrenchGivesYesNoLater() {
        val s = SmartReply.suggestions("Tu viens ce soir ?", "fr")
        assertEquals(listOf("Oui", "Non", "Je te réponds plus tard"), s)
    }

    @Test
    fun questionWithoutQuestionMarkIsDetected() {
        val s = SmartReply.suggestions("Peux-tu m'envoyer le fichier", "fr")
        assertTrue(s.contains("Oui"))
    }

    @Test
    fun thanksInFrench() {
        val s = SmartReply.suggestions("Merci beaucoup !", "fr")
        assertEquals("De rien", s.first())
    }

    @Test
    fun appointmentInEnglish() {
        val s = SmartReply.suggestions("See you tomorrow at 5", "en")
        assertEquals(listOf("OK", "Works for me", "I confirm"), s)
    }

    @Test
    fun greetingInTurkish() {
        val s = SmartReply.suggestions("Merhaba", "tr")
        assertEquals(listOf("Merhaba", "Nasılsın?", "Görüşürüz"), s)
    }

    @Test
    fun questionInTurkish() {
        val s = SmartReply.suggestions("Nasılsın", "tr")
        assertEquals(listOf("Evet", "Hayır", "Sonra cevap vereceğim"), s)
    }

    @Test
    fun defaultReplyAndMaxLimit() {
        val s = SmartReply.suggestions("Colis livré à 14h", "fr", max = 2)
        assertEquals(2, s.size)
        assertEquals("D’accord", s.first())
    }

    @Test
    fun emptyTextGivesNoSuggestion() {
        assertTrue(SmartReply.suggestions("   ", "fr").isEmpty())
        assertTrue(SmartReply.suggestions("test", "fr", max = 0).isEmpty())
    }

    @Test
    fun unknownLanguageFallsBackToFrench() {
        val s = SmartReply.suggestions("Merci", "de")
        assertEquals("De rien", s.first())
        assertFalse(s.contains("You’re welcome"))
    }

    @Test
    fun questionWithEncodedApostropheIsDetected() {
        val s = SmartReply.suggestions("Qu’est-ce que tu fais ?", "fr")
        assertEquals("Oui", s.first())
    }
}
