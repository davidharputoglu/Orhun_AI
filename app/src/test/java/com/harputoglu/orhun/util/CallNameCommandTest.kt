package com.harputoglu.orhun.util

import org.junit.Assert.assertEquals
import org.junit.Test

class CallNameCommandTest {

    private fun strip(
        text: String,
        aiName: String = "Orhun",
        wakeWord: String = "Orhun",
        sensitivity: Float = 0.5f
    ): String = WakeWordMatcher.stripLeadingCallName(
        text, aiName = aiName, wakeWord = wakeWord, sensitivity = sensitivity
    )

    @Test
    fun writtenOrDictatedCallNameOpensGallery() {
        // « Orhun, ouvre Gallery » écrit ou dicté (hors service de mot d'activation).
        val written = strip("Orhun, ouvre Gallery")
        assertEquals("ouvre Gallery", written)
        assertEquals(LocalCommand.OpenApp("gallery"), LocalCommandParser.parse(written))

        // Dictée avec petite erreur sur le nom (« orun » au lieu de « orhun »).
        val dictated = strip("orun, ouvre Gallery")
        assertEquals("ouvre Gallery", dictated)
        assertEquals(LocalCommand.OpenApp("gallery"), LocalCommandParser.parse(dictated))
    }

    @Test
    fun callNameAloneOrAbsentLeavesTextUnchanged() {
        assertEquals("ouvre Gallery", strip("ouvre Gallery"))
        assertEquals("Orhun", strip("Orhun"))
        assertEquals(
            "Orhun, ouvre Gallery",
            WakeWordMatcher.stripLeadingCallName("Orhun, ouvre Gallery", aiName = "Aria", wakeWord = "")
        )
    }

    @Test
    fun callNameFollowsWakeWordSensitivity() {
        // Sensibilité basse (0.1) : la faute « orun » est refusée, comme à l'oral.
        assertEquals("", WakeWordMatcher.commandAfterWake("orun, ouvre Gallery", "orhun", 0.1f))
        assertEquals("orun, ouvre Gallery", strip("orun, ouvre Gallery", sensitivity = 0.1f))

        // Sensibilité par défaut (0.5) : la petite faute de dictée est acceptée.
        assertEquals("ouvre Gallery", WakeWordMatcher.commandAfterWake("orun, ouvre Gallery", "orhun", 0.5f))
        assertEquals("ouvre Gallery", strip("orun, ouvre Gallery", sensitivity = 0.5f))

        // Sensibilité haute (0.9) : deux fautes sont acceptées sur un nom long.
        assertEquals("", WakeWordMatcher.commandAfterWake("orhmlar, ouvre Gallery", "orhunlar", 0.5f))
        assertEquals(
            "orhmlar, ouvre Gallery",
            strip("orhmlar, ouvre Gallery", aiName = "orhunlar", wakeWord = "orhunlar", sensitivity = 0.5f)
        )
        assertEquals("ouvre Gallery", WakeWordMatcher.commandAfterWake("orhmlar, ouvre Gallery", "orhunlar", 0.9f))
        assertEquals(
            "ouvre Gallery",
            strip("orhmlar, ouvre Gallery", aiName = "orhunlar", wakeWord = "orhunlar", sensitivity = 0.9f)
        )
    }

    @Test
    fun writtenCallNameAcceptsExactlyTheSpokenVariants() {
        val cases = listOf(
            "orhun" to listOf("orhun", "orun", "orhu", "or un", "or hun", "bonjour"),
            "orhunlar" to listOf("orhunlar", "orhunla", "orhmlar", "or hun lar", "bonjour"),
            "orca" to listOf("orca", "orcx", "orxy", "ora", "or ca", "bonjour"),
            "hey orhun" to listOf("hey orhun", "hey orun", "heyorun", "hey or un", "bonjour")
        )
        for (sensitivity in listOf(0.1f, 0.5f, 0.9f)) {
            for ((name, variants) in cases) {
                for (variant in variants) {
                    val sentence = "$variant, calcule 2+2"
                    val spoken = WakeWordMatcher.commandAfterWake(sentence, name, sensitivity)
                    val written = strip(
                        sentence, aiName = name, wakeWord = name, sensitivity = sensitivity
                    )
                    val spokenAccepted = spoken == "calcule 2+2"
                    val writtenAccepted = written == "calcule 2+2"
                    assertEquals(
                        "Variante « $variant » pour « $name » à $sensitivity : oral=$spoken, écrit=$written",
                        spokenAccepted,
                        writtenAccepted
                    )
                    if (spokenAccepted) assertEquals(spoken, written)
                }
            }
        }
    }
}
