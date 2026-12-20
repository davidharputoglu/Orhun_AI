package com.harputoglu.orhun.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OrkhonRunesTest {

    private fun r(code: Int) = OrkhonRunes.rune(code)

    @Test
    fun turkishWordIsConvertedToOrkhonRunes() {
        // t ü r k
        val expected = r(0x10C43) + r(0x10C07) + r(0x10C3A) + r(0x10C1A)
        assertEquals(expected, OrkhonRunes.toOrkhon("Türk"))
    }

    @Test
    fun uppercaseAndLowercaseGiveSameRunes() {
        assertEquals(OrkhonRunes.toOrkhon("türk"), OrkhonRunes.toOrkhon("TÜRK"))
        assertEquals(r(0x10C00), OrkhonRunes.toOrkhon("A"))
    }

    @Test
    fun wordOrmanMatchesLetterTable() {
        // o r m a n
        val expected = r(0x10C06) + r(0x10C3A) + r(0x10C22) + r(0x10C00) + r(0x10C23)
        assertEquals(expected, OrkhonRunes.toOrkhon("orman"))
    }

    @Test
    fun digitsPunctuationAndSpacesStayUnchanged() {
        assertEquals("2026!", OrkhonRunes.toOrkhon("2026!"))
        assertEquals("", OrkhonRunes.toOrkhon(""))
        val withSpace = OrkhonRunes.toOrkhon("a b")
        assertEquals(r(0x10C00) + " " + r(0x10C09), withSpace)
    }

    @Test
    fun lettersWithoutRuneAreKept() {
        assertEquals("x" + r(0x10C16) + r(0x10C14), OrkhonRunes.toOrkhon("xyz"))
    }

    @Test
    fun codePointCountIsPreserved() {
        val text = "merhaba"
        assertEquals(text.codePointCount(0, text.length), OrkhonRunes.toOrkhon(text).codePointCount(0, OrkhonRunes.toOrkhon(text).length))
        assertEquals(r(0x10C22), OrkhonRunes.toOrkhon(text).substring(0, 2))
    }

    @Test
    fun detectionHelpersWork() {
        assertTrue(OrkhonRunes.containsOrkhon(r(0x10C00)))
        assertTrue(OrkhonRunes.containsOrkhon(OrkhonRunes.toOrkhon("Orhun")))
        assertFalse(OrkhonRunes.containsOrkhon("Orhun 2026"))
        assertTrue(OrkhonRunes.isOrkhon(r(0x10C00)[0]))
        assertFalse(OrkhonRunes.isOrkhon('a'))
        assertTrue(OrkhonRunes.isOrkhon(r(0x10C00)[0]))
    }
}
