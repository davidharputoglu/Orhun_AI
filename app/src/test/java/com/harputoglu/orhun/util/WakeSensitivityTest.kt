package com.harputoglu.orhun.util

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WakeSensitivityTest {

    @Test
    fun defaultSensitivityKeepsPreviousBehavior() {
        assertTrue(WakeWordMatcher.matches("orun ouvre les notes", "orhun"))
        assertTrue(WakeWordMatcher.matches("or un", "orhun"))
        assertTrue(WakeWordMatcher.matches("orhu", "orhun"))
        assertFalse(WakeWordMatcher.matches("il fait beau", "orhun"))
    }

    @Test
    fun lowSensitivityRejectsTypoButAcceptsExactAndPartial() {
        assertTrue(WakeWordMatcher.matches("orhun ouvre YouTube", "orhun", 0.1f))
        assertFalse(WakeWordMatcher.matches("orun ouvre YouTube", "orhun", 0.1f))
        assertFalse(WakeWordMatcher.matches("or un", "orhun", 0.1f))
        assertTrue(WakeWordMatcher.matches("or hun", "orhun", 0.1f))
        assertTrue(WakeWordMatcher.matches("orhu", "orhun", 0.1f))
    }

    @Test
    fun highSensitivityAcceptsTwoEditsOnLongVariant() {
        // « orhmlar » est à distance 2 de « orhunlar ».
        assertFalse(WakeWordMatcher.matches("orhmlar", "orhunlar", 0.5f))
        assertTrue(WakeWordMatcher.matches("orhmlar", "orhunlar", 0.9f))
    }

    @Test
    fun sensitivityIsClamped() {
        assertTrue(WakeWordMatcher.matches("orhun", "orhun", -5f))
        assertTrue(WakeWordMatcher.matches("orhmlar", "orhunlar", 99f))
    }
}
