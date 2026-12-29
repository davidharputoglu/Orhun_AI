package com.harputoglu.orhun.util

import com.harputoglu.orhun.R
import com.harputoglu.orhun.ai.OnlineConsentGate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AiNoteWriterTest {

    private fun gate(
        onlineEnabled: Boolean = true,
        hasAccount: Boolean = true,
        incognito: Boolean = false,
        mode: String = "ask",
        consent: Boolean = true
    ) = OnlineConsentGate(
        onlineEnabled = onlineEnabled,
        hasAccount = hasAccount,
        incognito = incognito,
        mode = mode,
        consent = consent
    )

    @Test
    fun localNoteDoesNotAskForOnlineConsent() = runBlocking {
        val g = gate()
        var prompts = 0
        var onlineCalls = 0
        val out = generateNoteContent(
            hasLocalModel = true,
            onlineConsent = g,
            preferOnline = false,
            promptOnlineConsent = { prompts++; true },
            generateLocal = { "texte local" },
            generateOnline = { onlineCalls++; "texte en ligne" }
        )
        assertEquals("texte local", out.content)
        assertTrue(out.aiReady)
        assertFalse(out.refused)
        assertEquals(0, prompts)
        assertEquals(0, onlineCalls)
        assertFalse(g.askApproved)
    }

    @Test
    fun askModeLocalFailureAsksThenUsesOnlineWithApproval() = runBlocking {
        val g = gate()
        val asked = mutableListOf<Boolean>()
        var onlineCalls = 0
        val out = generateNoteContent(
            hasLocalModel = true,
            onlineConsent = g,
            preferOnline = false,
            promptOnlineConsent = { askMode -> asked += askMode; true },
            generateLocal = { "" },
            generateOnline = {
                onlineCalls++
                if (g.askApproved) "texte en ligne" else ""
            }
        )
        assertEquals("texte en ligne", out.content)
        assertTrue(out.aiReady)
        assertFalse(out.refused)
        assertEquals(listOf(true), asked)
        assertEquals(1, onlineCalls)
        assertTrue(g.askApproved)
    }

    @Test
    fun askModeRefusalSkipsOnlineAndExplainsConsent() = runBlocking {
        val g = gate()
        var prompts = 0
        var onlineCalls = 0
        val out = generateNoteContent(
            hasLocalModel = false,
            onlineConsent = g,
            preferOnline = false,
            promptOnlineConsent = { prompts++; false },
            generateLocal = { "" },
            generateOnline = { onlineCalls++; "texte en ligne" }
        )
        assertEquals("", out.content)
        assertFalse(out.aiReady)
        assertTrue(out.refused)
        assertEquals(1, prompts)
        assertEquals(0, onlineCalls)
        assertTrue(g.refused)
        assertEquals(
            R.string.online_ai_no_model_consent,
            noteFailureMessageRes(aiReady = out.aiReady, refused = out.refused)
        )
    }

    @Test
    fun askModeOnlineFirstAsksBeforeLocalAndFallsBackWhenRefused() = runBlocking {
        val g = gate()
        var localCalls = 0
        var onlineCalls = 0
        val out = generateNoteContent(
            hasLocalModel = true,
            onlineConsent = g,
            preferOnline = true,
            promptOnlineConsent = { false },
            generateLocal = { localCalls++; "texte local" },
            generateOnline = { onlineCalls++; "texte en ligne" }
        )
        assertEquals("texte local", out.content)
        assertTrue(out.aiReady)
        assertTrue(out.refused)
        assertEquals(1, localCalls)
        assertEquals(0, onlineCalls)
    }

    @Test
    fun askModeOnlineFirstApprovalUsesOnlineWithoutLocal() = runBlocking {
        val g = gate()
        var localCalls = 0
        val out = generateNoteContent(
            hasLocalModel = true,
            onlineConsent = g,
            preferOnline = true,
            promptOnlineConsent = { true },
            generateLocal = { localCalls++; "texte local" },
            generateOnline = { "texte en ligne" }
        )
        assertEquals("texte en ligne", out.content)
        assertTrue(out.aiReady)
        assertEquals(0, localCalls)
        assertTrue(g.askApproved)
    }

    @Test
    fun newNoteRequestAsksAgainInAskMode() = runBlocking {
        var prompts = 0
        repeat(2) {
            val g = gate()
            val out = generateNoteContent(
                hasLocalModel = false,
                onlineConsent = g,
                preferOnline = false,
                promptOnlineConsent = { prompts++; true },
                generateLocal = { "" },
                generateOnline = { "texte en ligne" }
            )
            assertEquals("texte en ligne", out.content)
        }
        assertEquals(2, prompts)
    }

    @Test
    fun offlineOrDisabledOnlineDoesNotPromptOrCallOnline() = runBlocking {
        listOf(
            gate(mode = "offline"),
            gate(onlineEnabled = false)
        ).forEach { g ->
            var prompts = 0
            var onlineCalls = 0
            val out = generateNoteContent(
                hasLocalModel = false,
                onlineConsent = g,
                preferOnline = true,
                promptOnlineConsent = { prompts++; true },
                generateLocal = { "" },
                generateOnline = { onlineCalls++; "texte en ligne" }
            )
            assertEquals("", out.content)
            assertFalse(out.aiReady)
            assertFalse(out.refused)
            assertEquals(0, prompts)
            assertEquals(0, onlineCalls)
            assertEquals(R.string.ai_note_no_model, noteFailureMessageRes(out.aiReady, out.refused))
        }
    }

    @Test
    fun failureMessageDependsOnWhetherAiWasTried() {
        assertEquals(R.string.ai_note_failed, noteFailureMessageRes(aiReady = true, refused = true))
        assertEquals(R.string.ai_note_no_model, noteFailureMessageRes(aiReady = false, refused = false))
        assertEquals(
            R.string.online_ai_no_model_consent,
            noteFailureMessageRes(aiReady = false, refused = true)
        )
    }
}
