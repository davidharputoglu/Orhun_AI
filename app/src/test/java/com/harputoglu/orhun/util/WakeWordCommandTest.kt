package com.harputoglu.orhun.util

import org.junit.Assert.assertEquals
import org.junit.Test

class WakeWordCommandTest {

    @Test
    fun commandAfterWakeKeepsTheSpokenRequest() {
        assertEquals("ouvre WhatsApp", WakeWordMatcher.commandAfterWake("Orhun ouvre WhatsApp", "orhun"))
        assertEquals("ouvre les notes", WakeWordMatcher.commandAfterWake("orun ouvre les notes", "orhun"))
        assertEquals("envoie un message à Maman", WakeWordMatcher.commandAfterWake("Orhun, envoie un message à Maman", "orhun"))
        assertEquals("ouvre YouTube", WakeWordMatcher.commandAfterWake("hey orhun ouvre YouTube", "hey orhun"))
        assertEquals("ouvre", WakeWordMatcher.commandAfterWake("dis orhun ouvre", "orhun"))
    }

    @Test
    fun commandAfterWakeKeepsAccentsCapitalsAndInnerPunctuation() {
        assertEquals(
            "OUVRE l'application Éducation",
            WakeWordMatcher.commandAfterWake("Orhun, OUVRE l'application Éducation", "orhun")
        )
        assertEquals(
            "ouvre Ça",
            WakeWordMatcher.commandAfterWake("Hé ORHUN, ouvre Ça !", "hé orhun")
        )
        assertEquals(
            "ouvre WhatsApp",
            WakeWordMatcher.commandAfterWake("Orhun ouvre WhatsApp !", "orhun")
        )
        assertEquals(
            "Éteins la lumière",
            WakeWordMatcher.commandAfterWake("ORHUN — Éteins la lumière", "orhun")
        )
    }

    @Test
    fun commandAfterWakeHandlesSplitAndPartialWakeWords() {
        assertEquals("ouvre les notes", WakeWordMatcher.commandAfterWake("or un ouvre les notes", "orhun"))
        assertEquals("ouvre les notes", WakeWordMatcher.commandAfterWake("or hun ouvre les notes", "orhun"))
        assertEquals("ouvre", WakeWordMatcher.commandAfterWake("orhu ouvre", "orhun"))
    }

    @Test
    fun preferCommandKeepsTheMostCompleteSpokenSuffix() {
        assertEquals("ouvre", WakeWordMatcher.preferCommand("", "ouvre"))
        assertEquals("ouvre whatsapp", WakeWordMatcher.preferCommand("ouvre", "ouvre whatsapp"))
        assertEquals("ouvre whatsapp", WakeWordMatcher.preferCommand("ouvre whatsapp", "ouvre"))
        assertEquals("ouvre whatsapp", WakeWordMatcher.preferCommand("ouvre whatsapp", ""))
    }

    @Test
    fun wakeWordAloneLeavesNoCommand() {
        assertEquals("", WakeWordMatcher.commandAfterWake("Orhun", "orhun"))
        assertEquals("", WakeWordMatcher.commandAfterWake("hey orhun", "hey orhun"))
        assertEquals("", WakeWordMatcher.commandAfterWake("orhu", "orhun"))
        assertEquals("", WakeWordMatcher.commandAfterWake("bonjour à tous", "orhun"))
        assertEquals("", WakeWordMatcher.commandAfterWake("Orhun", ""))
    }
}
