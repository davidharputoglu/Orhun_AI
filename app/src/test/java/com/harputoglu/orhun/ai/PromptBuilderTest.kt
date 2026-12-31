package com.harputoglu.orhun.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PromptBuilderTest {

    @Test
    fun systemPromptUsesLanguageAndName() {
        val fr = PromptBuilder.systemPrompt("Orhun", "friend", "fr")
        assertTrue(fr.contains("Orhun"))
        assertTrue(fr.contains("français"))
        val en = PromptBuilder.systemPrompt("Bilge", "pro", "en")
        assertTrue(en.contains("Bilge"))
        assertTrue(en.contains("English"))
        val tr = PromptBuilder.systemPrompt("", "expert", "tr")
        assertTrue(tr.contains("Türkçe"))
    }

    @Test
    fun unknownLanguageFallsBackToFrench() {
        val p = PromptBuilder.systemPrompt("Orhun", "unknown", "xx")
        assertTrue(p.contains("français"))
        assertTrue(p.contains("ami"))
    }

    @Test
    fun buildTurnsStartsWithSystem() {
        val turns = PromptBuilder.buildTurns("sys", listOf(ChatTurn("user", "bonjour")))
        assertEquals(2, turns.size)
        assertEquals("system", turns[0].role)
        assertEquals("user", turns[1].role)
    }

    @Test
    fun callNameOnlyMessageIsIgnored() {
        // « Orhun, » seul ne contient aucune demande après retrait du nom d'appel.
        assertNull(PromptBuilder.questionToSend("Orhun,", "Orhun", "Orhun"))
        assertNull(PromptBuilder.questionToSend("  Orhun,  ", "Orhun", "Orhun"))
        assertNull(PromptBuilder.questionToSend("Orhun", "Orhun", "Orhun"))
        assertNull(PromptBuilder.questionToSend("orun,", "Orhun", "Orhun"))
        assertEquals("", PromptBuilder.questionText("Orhun,", "Orhun", "Orhun"))

        // Une vraie question suit le nom d'appel et reste envoyée, sans le nom.
        assertEquals(
            "pourquoi le ciel est bleu",
            PromptBuilder.questionToSend("Orhun, pourquoi le ciel est bleu ?", "Orhun", "Orhun")
        )

        // Sensibilité basse : « orun, » n'est pas reconnu comme le nom d'appel.
        assertEquals(
            "orun,",
            PromptBuilder.questionToSend("orun,", "Orhun", "Orhun", sensitivity = 0.1f)
        )
    }

    @Test
    fun repeatedCallNameOnlyMessageIsIgnored() {
        // Après retrait d'un premier nom d'appel, « Orhun, » seul ne doit pas partir à l'IA.
        assertNull(PromptBuilder.questionToSend("Orhun, Orhun,", "Orhun", "Orhun"))
        assertNull(PromptBuilder.questionToSend("Orhun, Orhun,", "Orhun", ""))
        assertEquals("", PromptBuilder.questionText("Orhun, Orhun,", "Orhun", "Orhun"))

        // Une vraie question après plusieurs noms d'appel reste envoyée, sans les noms.
        assertEquals(
            "pourquoi le ciel est bleu",
            PromptBuilder.questionToSend("Orhun, Orhun, pourquoi le ciel est bleu ?", "Orhun", "")
        )
    }

    @Test
    fun historyKeepsOnlyRecentMessages() {
        val history = (1..20).map { ChatTurn(if (it % 2 == 0) "assistant" else "user", "msg $it") }
        val trimmed = PromptBuilder.trimHistory(history)
        assertTrue(trimmed.size <= PromptBuilder.MAX_HISTORY_MESSAGES)
        assertEquals("msg 20", trimmed.last().content)
        assertFalse(trimmed.any { it.content == "msg 1" })
    }

    @Test
    fun historyRespectsCharBudget() {
        val history = listOf(
            ChatTurn("user", "a".repeat(1500)),
            ChatTurn("assistant", "b".repeat(1500)),
            ChatTurn("user", "c".repeat(1500)),
            ChatTurn("assistant", "d".repeat(1500))
        )
        val trimmed = PromptBuilder.trimHistory(history)
        val total = trimmed.sumOf { it.content.length }
        assertTrue(total <= PromptBuilder.MAX_HISTORY_CHARS)
        assertEquals("d".repeat(1500), trimmed.last().content)
    }

    @Test
    fun longMessageIsTruncated() {
        val history = listOf(ChatTurn("user", "x".repeat(5000)))
        val trimmed = PromptBuilder.trimHistory(history)
        assertEquals(PromptBuilder.MAX_MESSAGE_CHARS, trimmed.single().content.length)
    }
}
