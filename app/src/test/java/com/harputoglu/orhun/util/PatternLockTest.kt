package com.harputoglu.orhun.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PatternLockTest {

    @Test
    fun encodeAndParseRoundTrip() {
        val points = listOf(0, 4, 8, 5)
        val encoded = PatternLockPure.encode(points)
        assertEquals("0-4-8-5", encoded)
        assertEquals(points, PatternLockPure.parse(encoded))
    }

    @Test
    fun validityRequiresFourDistinctPointsInGrid() {
        assertFalse(PatternLockPure.isValidPattern(""))
        assertFalse(PatternLockPure.isValidPattern("0-1-2"))
        assertFalse(PatternLockPure.isValidPattern("0-1-1-2-3"))
        assertFalse(PatternLockPure.isValidPattern("0-1-2-9"))
        assertTrue(PatternLockPure.isValidPattern("0-1-2-5"))
    }

    @Test
    fun normalizeAddsSkippedMiddlePoint() {
        // 0 -> 2 saute le point 1 ; 0 -> 8 saute le point 4.
        assertEquals(listOf(0, 1, 2), PatternLockPure.normalize(listOf(0, 2)))
        assertEquals(listOf(0, 4, 8), PatternLockPure.normalize(listOf(0, 8)))
        assertEquals(listOf(2, 4, 6), PatternLockPure.normalize(listOf(2, 6)))
        // Un point déjà visité n'est pas réinséré.
        assertEquals(listOf(0, 1, 2, 3), PatternLockPure.normalize(listOf(0, 1, 2, 3)))
        assertEquals("", PatternLockPure.encodeNormalized(listOf(0, 2)))
        assertEquals("", PatternLockPure.encodeNormalized(listOf(0, 1, 2)))
        assertEquals("0-1-2-5-8", PatternLockPure.encodeNormalized(listOf(0, 2, 8)))
        assertEquals("0-1-2-5", PatternLockPure.encodeNormalized(listOf(0, 2, 5)))
    }

    @Test
    fun intermediateOnlyForAlignedPoints() {
        assertEquals(1, PatternLockPure.intermediate(0, 2))
        assertEquals(3, PatternLockPure.intermediate(0, 6))
        assertEquals(4, PatternLockPure.intermediate(0, 8))
        assertEquals(5, PatternLockPure.intermediate(2, 8))
        assertEquals(7, PatternLockPure.intermediate(6, 8))
        assertEquals(4, PatternLockPure.intermediate(1, 7))
        assertEquals(4, PatternLockPure.intermediate(3, 5))
        assertNull(PatternLockPure.intermediate(0, 5))
        assertNull(PatternLockPure.intermediate(4, 4))
        assertNull(PatternLockPure.intermediate(0, 9))
    }

    @Test
    fun hashAndVerifyPattern() {
        val pattern = "0-4-8-5"
        val hash = PatternLockPure.hashPattern(pattern)
        assertTrue(hash.contains(":"))
        assertTrue(PatternLockPure.verifyPattern(pattern, hash))
        assertFalse(PatternLockPure.verifyPattern("0-4-8-6", hash))
        assertFalse(PatternLockPure.verifyPattern(pattern, "mauvais"))
        assertFalse(PatternLockPure.verifyPattern("0-1", hash))
        assertFalse(PatternLockPure.verifyPattern(pattern, ""))
    }

    @Test
    fun hashIsSaltedAndUnique() {
        val first = PatternLockPure.hashPattern("0-1-2-5")
        val second = PatternLockPure.hashPattern("0-1-2-5")
        assertFalse(first == second)
        assertTrue(PatternLockPure.verifyPattern("0-1-2-5", first))
        assertTrue(PatternLockPure.verifyPattern("0-1-2-5", second))
    }

    @Test
    fun normalizedPatternAcceptsSkippedPointHash() {
        val hash = PatternLockPure.hashPattern("0-1-2-5")
        // 0 -> 2 est normalisé en 0 -> 1 -> 2.
        val normalized = PatternLockPure.encodeNormalized(listOf(0, 4, 5, 1))
        assertTrue(PatternLockPure.verifyPattern(normalized, PatternLockPure.hashPattern("0-4-5-1")))
        assertEquals("0-4-5-1", normalized)
    }
}
