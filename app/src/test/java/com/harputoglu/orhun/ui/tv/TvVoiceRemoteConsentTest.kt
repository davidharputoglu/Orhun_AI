package com.harputoglu.orhun.ui.tv

import com.harputoglu.orhun.R
import com.harputoglu.orhun.ai.GenerateResult
import com.harputoglu.orhun.ai.OnlineConsentGate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TvVoiceRemoteConsentTest {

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

    private val localOk = GenerateResult("réponse locale")
    private val onlineOk = GenerateResult("réponse en ligne")

    @Test
    fun localAnswerDoesNotAskForOnlineConsent() = runBlocking {
        val g = gate()
        var prompts = 0
        var onlineCalls = 0
        val result = generateTvAnswer(
            hasLocalModel = true,
            onlineConsent = g,
            preferOnline = false,
            slowLocal = false,
            isStopped = { false },
            promptOnlineConsent = { prompts++; true },
            generateLocal = { localOk },
            generateOnline = { onlineCalls++; onlineOk }
        )
        assertEquals("réponse locale", result.text)
        assertEquals(0, prompts)
        assertEquals(0, onlineCalls)
        assertFalse(g.askApproved)
    }

    @Test
    fun askModeFallbackAsksThenUsesOnlineWithApproval() = runBlocking {
        val g = gate()
        val asked = mutableListOf<Boolean>()
        var onlineCalls = 0
        val result = generateTvAnswer(
            hasLocalModel = true,
            onlineConsent = g,
            preferOnline = false,
            slowLocal = false,
            isStopped = { false },
            promptOnlineConsent = { askMode -> asked += askMode; true },
            generateLocal = { GenerateResult("", errorCode = GenerateResult.ERROR_LOCAL) },
            generateOnline = {
                onlineCalls++
                if (g.askApproved) onlineOk
                else GenerateResult("", errorCode = GenerateResult.ERROR_ONLINE_DISABLED)
            }
        )
        assertEquals("réponse en ligne", result.text)
        assertEquals(listOf(true), asked)
        assertEquals(1, onlineCalls)
        assertTrue(g.askApproved)
        assertFalse(g.refused)
    }

    @Test
    fun askModeRefusalKeepsLocalFailureAndSkipsOnline() = runBlocking {
        val g = gate()
        var prompts = 0
        var onlineCalls = 0
        val localFailure = GenerateResult("", errorCode = GenerateResult.ERROR_TIMEOUT)
        val result = generateTvAnswer(
            hasLocalModel = true,
            onlineConsent = g,
            preferOnline = false,
            slowLocal = false,
            isStopped = { false },
            promptOnlineConsent = { prompts++; false },
            generateLocal = { localFailure },
            generateOnline = { onlineCalls++; onlineOk }
        )
        assertEquals(GenerateResult.ERROR_TIMEOUT, result.errorCode)
        assertEquals(1, prompts)
        assertEquals(0, onlineCalls)
        assertTrue(g.refused)
        assertFalse(g.canTry)
    }

    @Test
    fun onlineFirstInAskModeAsksBeforeLocal() = runBlocking {
        val g = gate()
        var prompts = 0
        var localCalls = 0
        val result = generateTvAnswer(
            hasLocalModel = true,
            onlineConsent = g,
            preferOnline = true,
            slowLocal = false,
            isStopped = { false },
            promptOnlineConsent = { prompts++; true },
            generateLocal = { localCalls++; localOk },
            generateOnline = { onlineOk }
        )
        assertEquals("réponse en ligne", result.text)
        assertEquals(1, prompts)
        assertEquals(0, localCalls)
    }

    @Test
    fun onlineFirstRefusalFallsBackToLocal() = runBlocking {
        val g = gate()
        var onlineCalls = 0
        var localCalls = 0
        val result = generateTvAnswer(
            hasLocalModel = true,
            onlineConsent = g,
            preferOnline = true,
            slowLocal = false,
            isStopped = { false },
            promptOnlineConsent = { false },
            generateLocal = { localCalls++; localOk },
            generateOnline = { onlineCalls++; onlineOk }
        )
        assertEquals("réponse locale", result.text)
        assertEquals(0, onlineCalls)
        assertEquals(1, localCalls)
        assertTrue(g.refused)
    }

    @Test
    fun stoppedDuringGenerationReturnsCancelled() = runBlocking {
        val g = gate()
        var stopped = false
        val result = generateTvAnswer(
            hasLocalModel = true,
            onlineConsent = g,
            preferOnline = false,
            slowLocal = false,
            isStopped = { stopped },
            promptOnlineConsent = { true },
            generateLocal = { stopped = true; localOk },
            generateOnline = { onlineOk }
        )
        assertTrue(result.cancelled)
    }

    @Test
    fun offlineModeNeverPromptsAndNeverCallsOnline() = runBlocking {
        val g = gate(mode = "offline")
        var prompts = 0
        var onlineCalls = 0
        val result = generateTvAnswer(
            hasLocalModel = true,
            onlineConsent = g,
            preferOnline = true,
            slowLocal = false,
            isStopped = { false },
            promptOnlineConsent = { prompts++; true },
            generateLocal = { localOk },
            generateOnline = { onlineCalls++; onlineOk }
        )
        assertEquals("réponse locale", result.text)
        assertEquals(0, prompts)
        assertEquals(0, onlineCalls)
    }

    @Test
    fun newTvRequestAsksAgainInAskMode() = runBlocking {
        var prompts = 0
        repeat(2) {
            val g = gate()
            val result = generateTvAnswer(
                hasLocalModel = true,
                onlineConsent = g,
                preferOnline = false,
                slowLocal = false,
                isStopped = { false },
                promptOnlineConsent = { prompts++; true },
                generateLocal = { GenerateResult("", errorCode = GenerateResult.ERROR_LOCAL) },
                generateOnline = { onlineOk }
            )
            assertEquals("réponse en ligne", result.text)
        }
        assertEquals(2, prompts)
    }

    @Test
    fun noModelMessageNamesRefusalOrMissingModel() {
        assertEquals(R.string.online_ai_no_model_consent, tvNoModelMessageRes(installed = false, refused = true))
        assertEquals(R.string.tvx_no_model, tvNoModelMessageRes(installed = false, refused = false))
        assertEquals(R.string.tvx_error_no_model, tvNoModelMessageRes(installed = true, refused = false))
    }

    @Test
    fun tvErrorShowsNativeLibraryCauseInsteadOfGenericMessage() {
        val native = GenerateResult("", errorCode = GenerateResult.ERROR_LOCAL_NATIVE)
        assertEquals(R.string.ai_error_native, tvErrorMessageRes(native))
        assertTrue(tvErrorMessageRes(native) != R.string.ai_error_generic)
        assertEquals(R.string.tvx_error_no_model, tvErrorMessageRes(GenerateResult("", errorCode = GenerateResult.ERROR_LOCAL_LOAD)))
        assertEquals(R.string.ai_error_memory, tvErrorMessageRes(GenerateResult("", errorCode = GenerateResult.ERROR_MEMORY)))
        assertEquals(R.string.ai_cancelled, tvErrorMessageRes(GenerateResult("", cancelled = true)))
    }
}
