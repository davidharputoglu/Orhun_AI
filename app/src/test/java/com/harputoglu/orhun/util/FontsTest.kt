package com.harputoglu.orhun.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FontsTest {

    @Test
    fun optionsContainSystemFreeAndCustomFonts() {
        val ids = Fonts.OPTIONS.map { it.id }
        listOf("system", "lato", "open_sans", "montserrat", "noto_sans", "orkhon", "serif", "monospace", "custom")
            .forEach { id -> assertTrue("Police manquante : $id", ids.contains(id)) }
        assertEquals(9, Fonts.OPTIONS.size)
        assertEquals(ids.size, ids.toSet().size)
        assertTrue(Fonts.OPTIONS.all { it.label.isNotBlank() })
    }

    @Test
    fun normalizeKeepsKnownIdsAndFallsBackToSystem() {
        assertEquals("lato", Fonts.normalize("Lato"))
        assertEquals("orkhon", Fonts.normalize(" orkhon "))
        assertEquals("system", Fonts.normalize("inconnue"))
        assertEquals("system", Fonts.normalize(""))
    }

    @Test
    fun missingCustomFontFileIsDetected() {
        assertFalse(Fonts.customFileExists(""))
        assertFalse(Fonts.customFileExists("/chemin/qui/nexiste/pas.ttf"))
    }
}
