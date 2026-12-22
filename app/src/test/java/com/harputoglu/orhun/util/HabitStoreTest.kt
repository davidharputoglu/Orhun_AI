package com.harputoglu.orhun.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HabitStoreTest {

    @Test
    fun classifiesFrenchRequests() {
        assertEquals(HabitStore.KIND_MESSAGE, HabitStore.classify("Envoie un message à Emre"))
        assertEquals(HabitStore.KIND_TRANSLATION, HabitStore.classify("Traduis ceci en turc"))
        assertEquals(HabitStore.KIND_DOCUMENT, HabitStore.classify("Rédige une lettre administrative"))
        assertEquals(HabitStore.KIND_WEATHER, HabitStore.classify("Quelle est la météo à Paris ?"))
        assertEquals(HabitStore.KIND_CALC, HabitStore.classify("Calcule 2 + 2"))
        assertEquals(HabitStore.KIND_CALC, HabitStore.classify("12 * 4"))
        assertEquals(HabitStore.KIND_APP, HabitStore.classify("Ouvre YouTube"))
    }

    @Test
    fun classifiesEnglishAndTurkish() {
        assertEquals(HabitStore.KIND_TRANSLATION, HabitStore.classify("translate this to English"))
        assertEquals(HabitStore.KIND_NEWS, HabitStore.classify("show me the news"))
        assertEquals(HabitStore.KIND_WEATHER, HabitStore.classify("hava durumu Ankara"))
        assertEquals(HabitStore.KIND_TRANSLATION, HabitStore.classify("bunu çevir"))
        assertEquals(HabitStore.KIND_OTHER, HabitStore.classify("bonjour"))
    }

    @Test
    fun recordAndSummarize() {
        var raw = "{}"
        raw = HabitStore.recordInData(raw, 1L, HabitStore.KIND_MESSAGE, 9)
        raw = HabitStore.recordInData(raw, 1L, HabitStore.KIND_MESSAGE, 9)
        raw = HabitStore.recordInData(raw, 1L, HabitStore.KIND_TRANSLATION, 14)
        val summary = HabitStore.summarize(raw, 1L, "fr")
        assertTrue(summary.contains("messages/appels (2)"))
        assertTrue(summary.contains("traduction (1)"))
        assertTrue(summary.contains("9h"))
        assertTrue(summary.contains("14h"))
        assertEquals("", HabitStore.summarize(raw, 2L, "fr"))
    }

    @Test
    fun summaryLanguageAndInvalidData() {
        var raw = "{}"
        raw = HabitStore.recordInData(raw, 3L, HabitStore.KIND_WEATHER, 7)
        assertTrue(HabitStore.summarize(raw, 3L, "en").contains("weather"))
        assertTrue(HabitStore.summarize(raw, 3L, "tr").contains("hava durumu"))
        assertEquals("", HabitStore.summarize("pas du json", 3L, "fr"))
    }
}
