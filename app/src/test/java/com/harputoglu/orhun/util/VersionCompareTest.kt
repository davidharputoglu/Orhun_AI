package com.harputoglu.orhun.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionCompareTest {

    @Test
    fun identicalTextsGiveOnlySameLines() {
        val diff = VersionCompare.diff("un\ndeux\ntrois", "un\ndeux\ntrois")
        assertTrue(diff.isNotEmpty())
        assertTrue(diff.all { it.kind == DiffKind.SAME })
        assertEquals(3, VersionCompare.stats(diff).same)
    }

    @Test
    fun addedLineIsDetected() {
        val diff = VersionCompare.diff("a\nb", "a\nx\nb")
        assertEquals(1, VersionCompare.stats(diff).added)
        assertEquals(0, VersionCompare.stats(diff).removed)
        assertTrue(diff.any { it.kind == DiffKind.ADDED && it.text == "x" })
    }

    @Test
    fun removedLineIsDetected() {
        val diff = VersionCompare.diff("a\nb\nc", "a\nc")
        assertEquals(1, VersionCompare.stats(diff).removed)
        assertEquals(0, VersionCompare.stats(diff).added)
        assertTrue(diff.any { it.kind == DiffKind.REMOVED && it.text == "b" })
    }

    @Test
    fun modifiedLineShowsRemovedThenAdded() {
        val diff = VersionCompare.diff("bonjour", "salut")
        assertEquals(
            listOf(DiffKind.REMOVED to "bonjour", DiffKind.ADDED to "salut"),
            diff.map { it.kind to it.text }
        )
    }

    @Test
    fun splitLinesIgnoresTrailingNewlineAndCrlf() {
        assertEquals(listOf("a", "b"), VersionCompare.splitLines("a\r\nb\r\n"))
        assertEquals(emptyList<String>(), VersionCompare.splitLines(""))
        assertTrue(VersionCompare.isIdentical("x", "x"))
        assertFalse(VersionCompare.isIdentical("x", "y"))
    }
}
