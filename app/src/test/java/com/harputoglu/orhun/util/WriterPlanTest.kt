package com.harputoglu.orhun.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WriterPlanTest {
    @Test
    fun parsesPageRangeAndSingularPage() {
        assertEquals(9, WriterPlan.requestedPages("Rédige un rapport de 5 à 9 pages"))
        assertEquals(7, WriterPlan.requestedPages("Write 7 pages"))
        assertEquals(3, WriterPlan.requestedPages("3 sayfa yaz"))
        assertNull(WriterPlan.requestedPages("Écris une lettre"))
    }

    @Test
    fun parsesWordRange() {
        assertEquals(1500, WriterPlan.requestedWords("Fais 1000 à 1500 mots sur ce sujet"))
        assertEquals(800, WriterPlan.requestedWords("Write 800 words"))
    }

    @Test
    fun ninePagesRaisesTokenLimit() {
        val prompt = "Rédige un document de 5 à 9 pages"
        assertTrue(WriterPlan.wantsLongText(prompt))
        assertEquals(4050, WriterPlan.targetWords(prompt))
        val tokens = WriterPlan.targetTokens(prompt)
        assertEquals(9 * WriterPlan.TOKENS_PER_PAGE, tokens)
        assertTrue(tokens > 4096)
        assertTrue(tokens <= WriterPlan.MAX_TOKENS)
    }

    @Test
    fun localDocumentIsSplitIntoSeveralPasses() {
        val prompt = "Rédige un document de 9 pages"
        val target = WriterPlan.targetTokens(prompt)
        val perPass = WriterPlan.localMaxTokens(4096)
        assertEquals(2816, perPass)
        assertTrue(target > perPass)
        assertTrue(WriterPlan.maxPasses(target, perPass) >= 3)
        assertTrue(WriterPlan.localPassTimeoutMs(perPass) > 180_000L)
        assertTrue(WriterPlan.onlineReadTimeoutMs(target) > 120_000)
    }

    @Test
    fun shortRequestKeepsDefaultLimit() {
        val prompt = "Écris une lettre de motivation"
        assertFalse(WriterPlan.wantsLongText(prompt))
        assertEquals(WriterPlan.DEFAULT_TOKENS, WriterPlan.targetTokens(prompt))
        assertTrue(WriterPlan.maxPasses(WriterPlan.targetTokens(prompt), WriterPlan.MAX_TOKENS) <= WriterPlan.MAX_PASSES)
    }

    @Test
    fun continuationPromptKeepsTailAndGoal() {
        val written = "Début du rapport. " + "Suite du texte. ".repeat(200)
        val prompt = WriterPlan.continuationPrompt("Style formel.", "Rapport de 5 pages", written, 2250)
        assertTrue(prompt.contains("environ 2250 mots"))
        assertTrue(prompt.contains("Ne répète pas le début"))
        assertTrue(prompt.contains(written.takeLast(1200)))
    }
}
