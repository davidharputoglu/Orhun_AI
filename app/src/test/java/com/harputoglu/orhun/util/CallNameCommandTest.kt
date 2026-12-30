package com.harputoglu.orhun.util

import org.junit.Assert.assertEquals
import org.junit.Test

class CallNameCommandTest {

    private fun strip(text: String): String =
        WakeWordMatcher.stripLeadingCallName(text, aiName = "Orhun", wakeWord = "Orhun")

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
}
