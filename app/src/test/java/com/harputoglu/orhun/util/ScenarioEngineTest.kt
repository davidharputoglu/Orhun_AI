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
    fun describeIsReadable() {
        val text = ScenarioEngine.describe(ScenarioEngine.COND_TIME, "08:00", ScenarioEngine.ACT_NOTIFY, "Bonjour")
        assertTrue(text.startsWith("Si "))
        assertTrue(text.contains("heure"))
        assertTrue(text.contains("08:00"))
        assertTrue(text.contains("Bonjour"))
    }
}
