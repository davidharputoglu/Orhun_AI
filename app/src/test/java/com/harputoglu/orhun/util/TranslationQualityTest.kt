package com.harputoglu.orhun.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TranslationQualityTest {

    @Test
    fun normalizeAcceptsOnlyKnownValues() {
        assertEquals(TranslationQuality.FAST, TranslationQuality.normalize("FAST"))
        assertEquals(TranslationQuality.PRECISE, TranslationQuality.normalize(" precise "))
        assertEquals(TranslationQuality.BALANCED, TranslationQuality.normalize("inconnu"))
        assertEquals(TranslationQuality.BALANCED, TranslationQuality.normalize(null))
    }

    @Test
    fun modesChangeModelAndOnlineParameters() {
        assertTrue(TranslationQuality.maxTokens(TranslationQuality.FAST) < TranslationQuality.maxTokens(TranslationQuality.BALANCED))
        assertTrue(TranslationQuality.maxTokens(TranslationQuality.PRECISE) > TranslationQuality.maxTokens(TranslationQuality.BALANCED))
        assertEquals(500, TranslationQuality.onlineCharLimit(TranslationQuality.FAST))
        assertEquals(900, TranslationQuality.onlineCharLimit(TranslationQuality.PRECISE))
        assertTrue(TranslationQuality.promptClause(TranslationQuality.BALANCED).isEmpty())
        assertTrue(TranslationQuality.promptClause(TranslationQuality.PRECISE).isNotEmpty())
        assertTrue(TranslationQuality.promptClause(TranslationQuality.FAST).isNotEmpty())
    }

    @Test
    fun promptIncludesQualityClauseOnlyWhenNotBalanced() {
        val base = Translator.buildPrompt("Bonjour", "en")
        assertFalse(base.contains("Relis ta traduction"))
        val precise = Translator.buildPrompt("Bonjour", "en", null, TranslationQuality.PRECISE)
        assertTrue(precise.contains("Relis ta traduction"))
        assertTrue(precise.contains("Bonjour"))
        val fast = Translator.buildPrompt("Bonjour", "en", null, TranslationQuality.FAST)
        assertTrue(fast.contains("bref"))
    }

    @Test
    fun preciseModeSplitsLongOnlineTextWithoutLosingWords() {
        val text = (1..40).joinToString(" ") { "Phrase numéro $it avec quelques mots." }
        assertTrue(text.length > TranslationQuality.ONLINE_CHUNK_LIMIT)
        val chunks = TranslationQuality.splitForOnline(text, TranslationQuality.PRECISE)
        assertTrue("Au moins deux morceaux attendus: ${chunks.size}", chunks.size >= 2)
        chunks.forEach { assertTrue("Morceau trop long: ${it.length}", it.length <= TranslationQuality.ONLINE_CHUNK_LIMIT) }
        val rebuilt = chunks.joinToString(" ")
        assertEquals(text.replace(Regex("\\s+"), " "), rebuilt.replace(Regex("\\s+"), " "))
    }

    @Test
    fun balancedAndFastModesKeepSingleTruncatedChunk() {
        val long = "a".repeat(1500)
        assertEquals(1, TranslationQuality.splitForOnline(long, TranslationQuality.BALANCED).size)
        assertEquals(1000, TranslationQuality.splitForOnline(long, TranslationQuality.BALANCED).first().length)
        assertEquals(500, TranslationQuality.splitForOnline(long, TranslationQuality.FAST).first().length)
        assertTrue(TranslationQuality.splitForOnline("", TranslationQuality.PRECISE).isEmpty())
    }
}
