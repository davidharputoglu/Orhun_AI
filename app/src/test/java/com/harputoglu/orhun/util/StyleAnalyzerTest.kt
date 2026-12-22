package com.harputoglu.orhun.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StyleAnalyzerTest {

    private val sample = listOf("Bonjour, comment allez-vous ? Je vais très bien !")

    @Test
    fun emptyInputGivesEmptyProfile() {
        val p = StyleAnalyzer.analyze(emptyList())
        assertTrue(p.isEmpty)
        assertEquals(0, p.sampleCount)
        assertEquals(0, p.totalWords)
        assertTrue(StyleAnalyzer.summary(p).isNotEmpty())
        assertEquals("", StyleAnalyzer.promptHint(p))
    }

    @Test
    fun analyzesWordsSentencesAndPunctuation() {
        val p = StyleAnalyzer.analyze(sample)
        assertEquals(1, p.sampleCount)
        assertEquals(8, p.totalWords)
        assertEquals(4.0, p.avgWordsPerSentence, 1e-9)
        assertEquals(4.63, p.avgWordLength, 1e-9)
        assertEquals(1, p.exclamations)
        assertEquals(1, p.questions)
        assertEquals(1, p.commas)
        assertEquals(0, p.emojis)
        assertEquals(1.0, p.formalityScore, 1e-9)
    }

    @Test
    fun detectsInformalTone() {
        val p = StyleAnalyzer.analyze(listOf("salut ça va"))
        assertEquals(0.0, p.formalityScore, 1e-9)
        assertTrue(StyleAnalyzer.summary(p).contains("familier"))
    }

    @Test
    fun countsEmojisAsCodePoints() {
        val p = StyleAnalyzer.analyze(listOf("Super 😀👍"))
        assertEquals(2, p.emojis)
        assertEquals(1, p.sampleCount)
    }

    @Test
    fun findsConnectors() {
        val p = StyleAnalyzer.analyze(listOf("Je pense donc je suis, mais je doute."))
        assertTrue(p.connectors.contains("donc"))
        assertTrue(p.connectors.contains("mais"))
    }

    @Test
    fun summaryAndPromptHintAreReadable() {
        val p = StyleAnalyzer.analyze(listOf("Bonjour."))
        assertTrue(StyleAnalyzer.summary(p).contains("1 texte"))
        assertTrue(StyleAnalyzer.summary(p).contains("Profil stylistique"))
        val hint = StyleAnalyzer.promptHint(p)
        assertTrue(hint.contains("Écris comme l'utilisateur"))
        assertTrue(hint.contains("mots"))
    }

    @Test
    fun jsonRoundTripPreservesProfile() {
        val p = StyleAnalyzer.analyze(sample)
        val json = StyleAnalyzer.toJson(p)
        assertEquals(p, StyleAnalyzer.fromJson(json))

        val withConnectors = StyleAnalyzer.analyze(listOf("Je pense donc je suis, mais je doute. Vraiment !"))
        assertEquals(withConnectors, StyleAnalyzer.fromJson(StyleAnalyzer.toJson(withConnectors)))
    }

    @Test
    fun invalidJsonReturnsNull() {
        assertNull(StyleAnalyzer.fromJson("pas du json"))
        assertNull(StyleAnalyzer.fromJson("{\"v\":1}"))
    }

    @Test
    fun mergeCombinesProfiles() {
        val a = StyleAnalyzer.analyze(listOf("Bonjour."))
        val b = StyleAnalyzer.analyze(listOf("Salut !"))
        val m = StyleAnalyzer.merge(a, b)
        assertEquals(2, m.sampleCount)
        assertEquals(2, m.totalWords)
        assertEquals(1, m.exclamations)
        assertEquals(0.25, m.formalityScore, 1e-9)
        assertEquals(a, StyleAnalyzer.merge(a, StyleProfile()))
        assertEquals(a, StyleAnalyzer.merge(StyleProfile(), a))
    }
}
