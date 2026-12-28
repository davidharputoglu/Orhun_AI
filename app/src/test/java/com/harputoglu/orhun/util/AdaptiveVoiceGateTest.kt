package com.harputoglu.orhun.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdaptiveVoiceGateTest {

    @Test
    fun quietRoomLowersThresholdForWeakVoice() {
        val gate = AdaptiveVoiceGate()
        repeat(20) { gate.isVoice(15.0) }
        assertTrue("Le seuil doit descendre sous 250 dans le silence", gate.threshold < 100.0)
        assertTrue("Une voix faible doit être détectée", gate.isVoice(80.0))
    }

    @Test
    fun steadyLoudNoiseRaisesThresholdAndStopsTriggering() {
        val gate = AdaptiveVoiceGate()
        repeat(20) { gate.isVoice(20.0) }
        var lastVoice = true
        repeat(30) { lastVoice = gate.isVoice(150.0) }
        assertTrue("Le bruit ambiant doit relever le seuil", gate.threshold > 250.0)
        assertFalse("Un bruit constant ne doit plus déclencher", lastVoice)
        assertFalse("Un niveau de bruit sous le seuil n'est pas une voix", gate.isVoice(140.0))
    }

    @Test
    fun weakVoiceModulationDoesNotRaiseNoiseFloor() {
        val gate = AdaptiveVoiceGate()
        repeat(20) { gate.isVoice(20.0) }
        val thresholdBefore = gate.threshold
        val voice = listOf(75.0, 95.0, 70.0, 110.0, 80.0, 100.0).map { gate.isVoice(it) }
        assertTrue("Chaque syllable faible doit être reconnue", voice.all { it })
        assertTrue(
            "La voix ne doit pas relever le bruit de fond",
            gate.threshold <= thresholdBefore + 0.01
        )
    }

    @Test
    fun evaluateReturnsLevelNoiseFloorAndThresholdUsed() {
        val gate = AdaptiveVoiceGate()
        repeat(20) { gate.isVoice(15.0) }
        val thresholdBefore = gate.threshold
        val reading = gate.evaluate(40.0)
        assertEquals(40.0, reading.level, 0.001)
        assertEquals(thresholdBefore, reading.threshold, 0.001)
        assertTrue(reading.noiseFloor >= 0.0)
        assertFalse(reading.voice)
        val loud = gate.evaluate(500.0)
        assertTrue(loud.voice)
    }

    @Test
    fun thresholdDropsAgainAfterLoudNoiseStops() {
        val gate = AdaptiveVoiceGate()
        repeat(20) { gate.isVoice(15.0) }
        repeat(30) { gate.isVoice(150.0) }
        repeat(20) { gate.isVoice(15.0) }
        assertTrue("Le seuil doit redescendre après le bruit", gate.threshold < 100.0)
        assertTrue("Une voix faible doit être détectée à nouveau", gate.isVoice(80.0))
    }
}
