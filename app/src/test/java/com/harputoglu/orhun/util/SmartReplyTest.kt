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

    // ---------- Catégorisation ----------

    @Test
    fun categoryFromPackageName() {
        assertEquals(SmartReply.CAT_EMAIL, SmartReply.category("com.google.android.gm", "Inbox", "x"))
        assertEquals(SmartReply.CAT_MESSAGE, SmartReply.category("com.whatsapp", "Ali", "Salut"))
        assertEquals(SmartReply.CAT_MESSAGE, SmartReply.category("com.google.android.apps.messaging", "SMS", "x"))
        assertEquals(SmartReply.CAT_SOCIAL, SmartReply.category("com.instagram.android", "x", "x"))
        assertEquals(SmartReply.CAT_CALL, SmartReply.category("com.android.dialer", "x", "x"))
        assertEquals(SmartReply.CAT_SYSTEM, SmartReply.category("com.android.systemui", "x", "x"))
        assertEquals(SmartReply.CAT_OTHER, SmartReply.category("com.example.notes", "Colis livré", "à 14h"))
    }

    @Test
    fun categoryFromKeywordsWhenPackageIsUnknown() {
        assertEquals(SmartReply.CAT_CALL, SmartReply.category("com.example", "Appel manqué", "Ali"))
        assertEquals(SmartReply.CAT_EMAIL, SmartReply.category("com.example", "Nouveau courriel", "Banque"))
        assertEquals(SmartReply.CAT_MESSAGE, SmartReply.category("com.example", "Yeni mesaj", "Merhaba"))
        assertEquals(SmartReply.CAT_SOCIAL, SmartReply.category("com.example", "Ali vous suit", ""))
        assertEquals(SmartReply.CAT_SYSTEM, SmartReply.category("com.example", "Batterie faible", "20 %"))
    }

    @Test
    fun categoryFilterMatchesEverythingWhenEmptyOrAll() {
        assertTrue(SmartReply.matchesCategory(SmartReply.CAT_MESSAGE, null))
        assertTrue(SmartReply.matchesCategory(SmartReply.CAT_MESSAGE, ""))
        assertTrue(SmartReply.matchesCategory(SmartReply.CAT_MESSAGE, "all"))
        assertTrue(SmartReply.matchesCategory(SmartReply.CAT_MESSAGE, SmartReply.CAT_MESSAGE))
        assertFalse(SmartReply.matchesCategory(SmartReply.CAT_MESSAGE, SmartReply.CAT_EMAIL))
    }

    // ---------- Résumé ----------

    @Test
    fun summaryNeedsAtLeastTwoNotifications() {
        assertEquals("", SmartReply.summarize(emptyList()))
        val one = listOf(SmartReply.SummaryItem("WhatsApp", "Ali", SmartReply.CAT_MESSAGE))
        assertEquals("", SmartReply.summarize(one))
    }

    @Test
    fun summaryInFrenchCountsCategoriesAndNames() {
        val items = listOf(
            SmartReply.SummaryItem("WhatsApp", "Ali", SmartReply.CAT_MESSAGE),
            SmartReply.SummaryItem("Messages", "Ayşe", SmartReply.CAT_MESSAGE),
            SmartReply.SummaryItem("Gmail", "Banque", SmartReply.CAT_EMAIL)
        )
        assertEquals(
            "3 notifications : 2 messages, 1 e-mail — Ali, Ayşe, Banque",
            SmartReply.summarize(items, "fr")
        )
    }

    @Test
    fun summaryInEnglishAndTurkish() {
        val items = listOf(
            SmartReply.SummaryItem("Phone", "Ali", SmartReply.CAT_CALL),
            SmartReply.SummaryItem("System", "", SmartReply.CAT_SYSTEM)
        )
        assertEquals("2 notifications : 1 call, 1 system — Ali, System", SmartReply.summarize(items, "en"))
        assertEquals("2 bildirim : 1 arama, 1 sistem — Ali, System", SmartReply.summarize(items, "tr"))
    }

    @Test
    fun summaryLimitsNamesAndHandlesBlankTitles() {
        val items = (1..5).map { SmartReply.SummaryItem("App", "Nom$it", SmartReply.CAT_MESSAGE) }
        assertEquals("5 notifications : 5 messages — Nom1, Nom2", SmartReply.summarize(items, "fr", maxNames = 2))
        val blank = listOf(
            SmartReply.SummaryItem("App", "  ", SmartReply.CAT_OTHER),
            SmartReply.SummaryItem("", "", SmartReply.CAT_OTHER)
        )
        assertEquals("2 notifications : 2 autres — App", SmartReply.summarize(blank, "fr"))
    }

    // ---------- Suggestions par catégorie ----------

    @Test
    fun callCategorySuggestions() {
        val fr = SmartReply.suggestions("Appel manqué", "fr", SmartReply.CAT_CALL)
        assertEquals("Je te rappelle", fr.first())
        assertEquals(3, fr.size)
        val tr = SmartReply.suggestions("Cevapsız arama", "tr", SmartReply.CAT_CALL)
        assertEquals("Seni sonra arayacağım", tr.first())
    }

    @Test
    fun emailCategorySuggestions() {
        val fr = SmartReply.suggestions("Facture disponible", "fr", SmartReply.CAT_EMAIL)
        assertEquals("Bien reçu, merci", fr.first())
        val en = SmartReply.suggestions("Invoice available", "en", SmartReply.CAT_EMAIL)
        assertEquals("Received, thank you", en.first())
    }

    @Test
    fun socialAndSystemCategorySuggestions() {
        assertEquals("J’aime !", SmartReply.suggestions("Ali a publié une photo", "fr", SmartReply.CAT_SOCIAL).first())
        assertEquals(listOf("OK", "Plus tard"), SmartReply.suggestions("Batterie faible", "fr", SmartReply.CAT_SYSTEM))
        assertEquals(listOf("Tamam", "Sonra"), SmartReply.suggestions("Güncelleme", "tr", SmartReply.CAT_SYSTEM))
    }

    @Test
    fun questionStillWinsOverCategory() {
        val s = SmartReply.suggestions("Tu peux venir ?", "fr", SmartReply.CAT_MESSAGE)
        assertEquals("Oui", s.first())
    }

    @Test
    fun messageCategoryKeepsGreetingAndAppointmentLogic() {
        assertEquals("Bonjour", SmartReply.suggestions("Salut", "fr", SmartReply.CAT_MESSAGE).first())
        assertEquals("D’accord", SmartReply.suggestions("Rendez-vous demain", "fr", SmartReply.CAT_MESSAGE).first())
        assertEquals("D’accord", SmartReply.suggestions("Colis livré", "fr", SmartReply.CAT_MESSAGE).first())
    }

    // ---------- Style de l'utilisateur ----------

    @Test
    fun stylizedSuggestions_useFormalFrench() {
        val s = SmartReply.suggestionsStylized("Tu viens ce soir ?", "fr", formality = 0.85)
        assertEquals("Oui, bien sûr", s.first())
        assertTrue(s.contains("Je vous réponds ultérieurement"))
        val email = SmartReply.suggestionsStylized("Facture", "fr", SmartReply.CAT_EMAIL, formality = 0.9)
        assertEquals("Cordialement", email.last())
    }

    @Test
    fun stylizedSuggestions_useInformalFrench() {
        val s = SmartReply.suggestionsStylized("Tu viens ce soir ?", "fr", formality = 0.1)
        assertEquals("Ouais", s.first())
        val thanks = SmartReply.suggestionsStylized("Merci !", "fr", formality = 0.2)
        assertEquals("De rien", thanks.first())
    }

    @Test
    fun stylizedSuggestions_neutralFallsBackToDefault() {
        assertEquals(
            SmartReply.suggestions("Tu viens ce soir ?", "fr"),
            SmartReply.suggestionsStylized("Tu viens ce soir ?", "fr", formality = 0.5)
        )
        assertEquals(
            SmartReply.suggestions("Tu viens ce soir ?", "fr"),
            SmartReply.suggestionsStylized("Tu viens ce soir ?", "fr", formality = null)
        )
    }

    @Test
    fun stylizedSuggestions_workInEnglishAndTurkish() {
        assertEquals(
            "Yes, of course",
            SmartReply.suggestionsStylized("Can you come?", "en", formality = 0.8).first()
        )
        assertEquals(
            "Yeah",
            SmartReply.suggestionsStylized("Can you come?", "en", formality = 0.1).first()
        )
        assertEquals(
            "Evet, elbette",
            SmartReply.suggestionsStylized("Gelir misin?", "tr", formality = 0.9).first()
        )
        assertEquals(
            "Yok",
            SmartReply.suggestionsStylized("Gelir misin?", "tr", formality = 0.1).first()
        )
    }

    @Test
    fun stylizedSuggestions_respectMaxAndEmptyText() {
        assertEquals(2, SmartReply.suggestionsStylized("Merci", "fr", max = 2, formality = 0.9).size)
        assertTrue(SmartReply.suggestionsStylized("   ", "fr", formality = 0.9).isEmpty())
    }
}
