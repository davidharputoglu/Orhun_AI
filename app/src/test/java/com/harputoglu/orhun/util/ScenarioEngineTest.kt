package com.harputoglu.orhun.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScenarioEngineTest {

    @Test
    fun timeMatchesSingleAndList() {
        assertTrue(ScenarioEngine.matchesTime("08:00", 8, 0))
        assertFalse(ScenarioEngine.matchesTime("08:00", 8, 1))
        assertTrue(ScenarioEngine.matchesTime("08:00, 18:30", 18, 30))
        assertTrue(ScenarioEngine.matchesTime("7h30", 7, 30))
        assertFalse(ScenarioEngine.matchesTime("", 8, 0))
        assertFalse(ScenarioEngine.matchesTime("25:00", 25, 0))
    }

    @Test
    fun parseTimeVariants() {
        assertEquals(8 to 0, ScenarioEngine.parseTime("08:00"))
        assertEquals(18 to 30, ScenarioEngine.parseTime("18h30"))
        assertEquals(7 to 0, ScenarioEngine.parseTime("7h"))
        assertNull(ScenarioEngine.parseTime("abc"))
        assertNull(ScenarioEngine.parseTime("24:00"))
        assertNull(ScenarioEngine.parseTime("12:60"))
    }

    @Test
    fun dayMatchesNamesAndNumbers() {
        assertTrue(ScenarioEngine.matchesDay("lundi, vendredi", 1))
        assertTrue(ScenarioEngine.matchesDay("Lundi; Vendredi", 5))
        assertFalse(ScenarioEngine.matchesDay("lundi, vendredi", 3))
        assertTrue(ScenarioEngine.matchesDay("monday", 1))
        assertTrue(ScenarioEngine.matchesDay("salı", 2))
        assertTrue(ScenarioEngine.matchesDay("Çarşamba", 3))
        assertTrue(ScenarioEngine.matchesDay("3", 3))
        assertTrue(ScenarioEngine.matchesDay("weekend", 6))
        assertFalse(ScenarioEngine.matchesDay("weekend", 2))
        assertTrue(ScenarioEngine.matchesDay("semaine", 4))
        assertFalse(ScenarioEngine.matchesDay("", 1))
    }

    @Test
    fun batteryComparisonsAndStates() {
        assertTrue(ScenarioEngine.matchesBattery("<20", 15, false))
        assertFalse(ScenarioEngine.matchesBattery("<20", 20, false))
        assertTrue(ScenarioEngine.matchesBattery("<=20", 20, false))
        assertTrue(ScenarioEngine.matchesBattery(">80", 90, false))
        assertTrue(ScenarioEngine.matchesBattery("charging", 50, true))
        assertFalse(ScenarioEngine.matchesBattery("charging", 50, false))
        assertTrue(ScenarioEngine.matchesBattery("discharging", 50, false))
        assertTrue(ScenarioEngine.matchesBattery("<20, charging", 50, true))
        assertTrue(ScenarioEngine.matchesBattery("", 50, false))
        assertTrue(ScenarioEngine.matchesBattery("50", 50, false))
    }

    @Test
    fun wifiValues() {
        assertTrue(ScenarioEngine.matchesWifi("on", true))
        assertFalse(ScenarioEngine.matchesWifi("on", false))
        assertTrue(ScenarioEngine.matchesWifi("off", false))
        assertTrue(ScenarioEngine.matchesWifi("connecté", true))
        assertTrue(ScenarioEngine.matchesWifi("déconnecté", false))
        assertTrue(ScenarioEngine.matchesWifi("açık", true))
        assertTrue(ScenarioEngine.matchesWifi("kapalı", false))
        assertTrue(ScenarioEngine.matchesWifi("", false))
    }

    @Test
    fun distanceAndLocation() {
        // Paris -> Lyon : environ 392 km à vol d'oiseau.
        val d = ScenarioEngine.distanceKm(48.8566, 2.3522, 45.7640, 4.8357)
        assertTrue(d in 385.0..400.0)
        assertEquals(0.0, ScenarioEngine.distanceKm(10.0, 20.0, 10.0, 20.0), 0.001)

        val spec = ScenarioEngine.parseLocation("Maison|48.8566|2.3522|0.5")
        assertEquals("Maison", spec?.name)
        assertEquals(48.8566, spec!!.latitude, 0.0001)
        assertEquals(2.3522, spec.longitude, 0.0001)
        assertEquals(0.5, spec.radiusKm, 0.0001)
        assertEquals("lieu", ScenarioEngine.parseLocation("|48,85|2,3")?.name)
        assertEquals(48.85, ScenarioEngine.parseLocation("|48,85|2,3")!!.latitude, 0.0001)
        assertEquals(2.3, ScenarioEngine.parseLocation("|48,85|2,3")!!.longitude, 0.0001)
        assertEquals(1.0, ScenarioEngine.parseLocation("Bureau|48.8|2.3")!!.radiusKm, 0.0001)
        assertNull(ScenarioEngine.parseLocation(""))
        assertNull(ScenarioEngine.parseLocation("Maison|xx|2.3|0.5"))
        assertNull(ScenarioEngine.parseLocation("Maison|95|2.3|0.5"))
        assertNull(ScenarioEngine.parseLocation("Maison|48.8|2.3|0"))
        assertNull(ScenarioEngine.parseLocation("Maison|48.8"))

        assertTrue(ScenarioEngine.matchesLocation("Maison|48.8566|2.3522|0.5", 48.8570, 2.3530))
        assertFalse(ScenarioEngine.matchesLocation("Maison|48.8566|2.3522|0.5", 48.90, 2.40))
        assertFalse(ScenarioEngine.matchesLocation("Maison|48.8566|2.3522|0.5", null, 2.35))
        assertFalse(ScenarioEngine.matchesLocation("invalide", 48.8, 2.3))
    }

    @Test
    fun calendarEventCondition() {
        assertFalse(ScenarioEngine.matchesCalendarEvent("medecin", emptyList()))
        assertTrue(ScenarioEngine.matchesCalendarEvent("medecin", listOf("Rendez-vous médecin")))
        assertTrue(ScenarioEngine.matchesCalendarEvent("MEDECIN", listOf("Rendez-vous médecin")))
        assertFalse(ScenarioEngine.matchesCalendarEvent("dentiste", listOf("Rendez-vous médecin")))
        assertTrue(ScenarioEngine.matchesCalendarEvent("", listOf("Réunion")))
        assertTrue(ScenarioEngine.matchesCalendarEvent("any", listOf("Réunion")))
        assertTrue(ScenarioEngine.matchesCalendarEvent("tous", listOf("Réunion")))
        assertFalse(ScenarioEngine.matchesCalendarEvent("any", emptyList()))
    }

    @Test
    fun aiNameCondition() {
        assertTrue(ScenarioEngine.matchesName("Orhun", "Orhun, quelle heure est-il ?"))
        assertTrue(ScenarioEngine.matchesName("orhun", "dis orhun bonjour"))
        assertTrue(ScenarioEngine.matchesName("Çağla", "demande à Cagla de venir"))
        assertFalse(ScenarioEngine.matchesName("Orhun", "quelle heure est-il"))
        assertFalse(ScenarioEngine.matchesName("", "Orhun"))
    }

    @Test
    fun smsAndCallActionParsing() {
        assertEquals("+33612345678" to "Bonjour", ScenarioEngine.parseSmsAction(" +33612345678 | Bonjour "))
        assertEquals("123" to "", ScenarioEngine.parseSmsAction("123"))
        assertEquals("+33612345678" to "a|b", ScenarioEngine.parseSmsAction("+33612345678|a|b"))
        assertNull(ScenarioEngine.parseSmsAction(""))
        assertNull(ScenarioEngine.parseSmsAction("|message"))
        assertEquals("+33612345678", ScenarioEngine.parseCallAction(" +33612345678 "))
        assertNull(ScenarioEngine.parseCallAction("   "))
    }

    @Test
    fun newConditionAndActionLabels() {
        assertEquals("lieu", ScenarioEngine.conditionLabel(ScenarioEngine.COND_LOCATION))
        assertEquals("événement du calendrier", ScenarioEngine.conditionLabel(ScenarioEngine.COND_CALENDAR))
        assertEquals("nom de l’IA", ScenarioEngine.conditionLabel(ScenarioEngine.COND_AI_NAME))
        assertEquals("envoyer un SMS", ScenarioEngine.actionLabel(ScenarioEngine.ACT_SMS))
        assertEquals("appeler", ScenarioEngine.actionLabel(ScenarioEngine.ACT_CALL))
        assertEquals("réglages Wi-Fi", ScenarioEngine.actionLabel(ScenarioEngine.ACT_WIFI_PANEL))
        assertTrue(
            ScenarioEngine.describe(
                ScenarioEngine.COND_LOCATION,
                "Maison|48.8|2.3|1",
                ScenarioEngine.ACT_SMS,
                "123|Salut"
            ).contains("SMS")
        )
    }

    @Test
    fun describeIsReadable() {
        val text = ScenarioEngine.describe(ScenarioEngine.COND_TIME, "08:00", ScenarioEngine.ACT_NOTIFY, "Bonjour")
        assertTrue(text.startsWith("Si "))
        assertTrue(text.contains("heure"))
        assertTrue(text.contains("08:00"))
        assertTrue(text.contains("Bonjour"))
    }
}
