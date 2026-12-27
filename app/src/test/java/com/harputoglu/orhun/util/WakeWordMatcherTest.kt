package com.harputoglu.orhun.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WakeWordMatcherTest {

    @Test
    fun normalizeRemovesAccentsPunctuationAndCase() {
        assertEquals("orhun uyan", WakeWordMatcher.normalize("  Orhun, UYAN ! "))
        assertEquals("cagla", WakeWordMatcher.normalize("Çağla"))
        assertEquals("isik", WakeWordMatcher.normalize("IŞIK"))
    }

    @Test
    fun variantsSplitOnCommaAndSemicolon() {
        assertEquals(listOf("orhun", "uyan orhun", "hey orhun"), WakeWordMatcher.phraseVariants("Orhun, uyan orhun; hey orhun, "))
    }

    @Test
    fun exactWordMatches() {
        assertTrue(WakeWordMatcher.matches("Orhun ouvre YouTube", "orhun"))
        assertTrue(WakeWordMatcher.matches("dis orhun", "orhun"))
    }

    @Test
    fun phraseWithAccentsMatches() {
        assertTrue(WakeWordMatcher.matches("hey çağla", "cagla"))
        assertFalse(WakeWordMatcher.matches("bonjour à tous", "cagla"))
    }

    @Test
    fun smallRecognitionErrorTolerated() {
        // « orun » au lieu de « orhun »
        assertTrue(WakeWordMatcher.matches("orun ouvre les notes", "orhun"))
        // « ordun » au lieu de « orhun »
        assertTrue(WakeWordMatcher.matches("ordun", "orhun"))
    }

    @Test
    fun splitWordMatchesUnknownName() {
        // Le modèle Vosk français ne connaît pas « orhun » : il le coupe en « or un » ou « or hun ».
        assertTrue(WakeWordMatcher.matches("or un", "orhun"))
        assertTrue(WakeWordMatcher.matches("or hun", "orhun"))
        assertTrue(WakeWordMatcher.matches("hey or un", "hey orhun"))
        assertTrue(WakeWordMatcher.matches("or un ouvre les notes", "orhun"))
        assertFalse(WakeWordMatcher.matches("or et un", "orhun"))
        assertFalse(WakeWordMatcher.matches("un or", "orhun"))
    }

    @Test
    fun unrelatedTextDoesNotMatch() {
        assertFalse(WakeWordMatcher.matches("il fait beau aujourd'hui", "orhun"))
        assertFalse(WakeWordMatcher.matches("", "orhun"))
        assertFalse(WakeWordMatcher.matches("orhun", ""))
    }

    @Test
    fun partialRecognitionMatches() {
        assertTrue(WakeWordMatcher.matches("orhu", "orhun"))
        assertTrue(WakeWordMatcher.matches("hey orhu", "hey orhun"))
    }

    @Test
    fun shortWordIsNotFuzzyMatched() {
        // moins de 4 caractères : pas de tolérance, seule l'égalité compte
        assertTrue(WakeWordMatcher.matches("dis oui", "oui"))
        assertFalse(WakeWordMatcher.matches("dis loui", "oui"))
    }

    @Test
    fun levenshteinDistance() {
        assertEquals(0, WakeWordMatcher.levenshtein("orhun", "orhun"))
        assertEquals(1, WakeWordMatcher.levenshtein("orhun", "orun"))
        assertEquals(3, WakeWordMatcher.levenshtein("kitten", "sitting"))
    }
}
