package com.harputoglu.orhun.ai

import com.harputoglu.orhun.R
import com.harputoglu.orhun.util.InternetDecision
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WriterAiStatusTest {
    private fun gate(
        onlineEnabled: Boolean = true,
        hasAccount: Boolean = true,
        incognito: Boolean = false,
        mode: String = "always",
        consent: Boolean = true,
        childRestricted: Boolean = false
    ) = OnlineConsentGate(
        onlineEnabled = onlineEnabled,
        hasAccount = hasAccount,
        incognito = incognito,
        mode = mode,
        consent = consent,
        childRestricted = childRestricted
    )

    @Test
    fun blockerNamesTheFirstMissingCondition() {
        assertEquals(
            WriterOnlineBlocker.DISABLED,
            WriterAiStatus.onlineBlocker(false, false, InternetDecision.BLOCKED_OFFLINE)
        )
        assertEquals(
            WriterOnlineBlocker.NO_ACCOUNT,
            WriterAiStatus.onlineBlocker(true, false, InternetDecision.BLOCKED_OFFLINE)
        )
        assertEquals(
            WriterOnlineBlocker.OFFLINE,
            WriterAiStatus.onlineBlocker(true, true, InternetDecision.BLOCKED_OFFLINE)
        )
        assertEquals(
            WriterOnlineBlocker.BLOCKED,
            WriterAiStatus.onlineBlocker(true, true, InternetDecision.BLOCKED_INCOGNITO)
        )
        assertEquals(
            WriterOnlineBlocker.CONSENT_REQUIRED,
            WriterAiStatus.onlineBlocker(true, true, InternetDecision.NEED_CONSENT)
        )
        assertEquals(
            WriterOnlineBlocker.NONE,
            WriterAiStatus.onlineBlocker(true, true, InternetDecision.ALLOWED)
        )
    }

    @Test
    fun blockerFollowsConsentGateState() {
        assertEquals(
            WriterOnlineBlocker.DISABLED,
            WriterAiStatus.onlineBlocker(gate(onlineEnabled = false, mode = "offline"))
        )
        assertEquals(
            WriterOnlineBlocker.NO_ACCOUNT,
            WriterAiStatus.onlineBlocker(gate(hasAccount = false, mode = "offline"))
        )
        assertEquals(
            WriterOnlineBlocker.OFFLINE,
            WriterAiStatus.onlineBlocker(gate(mode = "offline"))
        )
        assertEquals(
            WriterOnlineBlocker.BLOCKED,
            WriterAiStatus.onlineBlocker(gate(mode = "always", incognito = true))
        )
        assertEquals(
            WriterOnlineBlocker.BLOCKED,
            WriterAiStatus.onlineBlocker(gate(mode = "always", childRestricted = true))
        )
        assertEquals(
            WriterOnlineBlocker.CONSENT_REQUIRED,
            WriterAiStatus.onlineBlocker(gate(mode = "ask", consent = true))
        )
        assertEquals(
            WriterOnlineBlocker.CONSENT_REQUIRED,
            WriterAiStatus.onlineBlocker(gate(mode = "always", consent = false))
        )
        assertEquals(
            WriterOnlineBlocker.NONE,
            WriterAiStatus.onlineBlocker(gate(mode = "always", consent = true))
        )

        val refused = gate(mode = "ask")
        refused.shouldAsk()
        refused.refuse()
        assertEquals(WriterOnlineBlocker.CONSENT_REQUIRED, WriterAiStatus.onlineBlocker(refused))

        val approved = gate(mode = "ask")
        approved.shouldAsk()
        approved.approve()
        assertEquals(WriterOnlineBlocker.NONE, WriterAiStatus.onlineBlocker(approved))
    }

    @Test
    fun askModeInWriterAsksBeforeUsingOnlineAi() = runBlocking {
        val g = gate(mode = "ask")
        assertEquals(WriterOnlineBlocker.CONSENT_REQUIRED, WriterAiStatus.onlineBlocker(g))

        val asked = mutableListOf<Boolean>()
        var saved = 0
        val allowed = WriterAiStatus.ensureOnlineConsent(
            onlineConsent = g,
            prompt = { askMode -> asked += askMode; true },
            onAccepted = { saved++ }
        )

        assertTrue(allowed)
        assertEquals(listOf(true), asked)
        assertEquals(1, saved)
        assertTrue(g.askApproved)
        assertEquals(WriterOnlineBlocker.NONE, WriterAiStatus.onlineBlocker(g))
    }

    @Test
    fun askModeInWriterRefusalBlocksOnlineAndExplainsConsent() = runBlocking {
        val g = gate(mode = "ask")
        var prompts = 0
        var saved = 0
        val allowed = WriterAiStatus.ensureOnlineConsent(
            onlineConsent = g,
            prompt = { prompts++; false },
            onAccepted = { saved++ }
        )

        assertFalse(allowed)
        assertEquals(1, prompts)
        assertEquals(0, saved)
        assertTrue(g.refused)
        assertEquals(WriterOnlineBlocker.CONSENT_REQUIRED, WriterAiStatus.onlineBlocker(g))
        assertEquals(
            listOf(R.string.writer_fail_no_model_consent),
            WriterAiStatus.failureMessages(WriterOnlineBlocker.CONSENT_REQUIRED, hasLocalModel = false, failure = null)
        )
    }

    @Test
    fun noModelFailureExplainsWhyOnlineAiCannotHelp() {
        assertEquals(
            listOf(R.string.writer_fail_no_model_disabled),
            WriterAiStatus.failureMessages(WriterOnlineBlocker.DISABLED, hasLocalModel = false, failure = null)
        )
        assertEquals(
            listOf(R.string.writer_fail_no_model_no_account),
            WriterAiStatus.failureMessages(WriterOnlineBlocker.NO_ACCOUNT, hasLocalModel = false, failure = null)
        )
        assertEquals(
            listOf(R.string.writer_fail_no_model_offline),
            WriterAiStatus.failureMessages(WriterOnlineBlocker.OFFLINE, hasLocalModel = false, failure = null)
        )
        assertEquals(
            listOf(R.string.writer_fail_no_model_blocked),
            WriterAiStatus.failureMessages(WriterOnlineBlocker.BLOCKED, hasLocalModel = false, failure = null)
        )
        assertEquals(
            listOf(R.string.writer_fail_no_model_consent),
            WriterAiStatus.failureMessages(WriterOnlineBlocker.CONSENT_REQUIRED, hasLocalModel = false, failure = null)
        )
    }

    @Test
    fun localFailureAddsWhyOnlineFallbackDidNotRun() {
        val timeout = GenerateResult("", GenerateResult.ERROR_TIMEOUT)
        assertEquals(
            listOf(R.string.ai_error_timeout, R.string.writer_online_disabled),
            WriterAiStatus.failureMessages(WriterOnlineBlocker.DISABLED, hasLocalModel = true, failure = timeout)
        )
        assertEquals(
            listOf(R.string.ai_error_timeout, R.string.writer_online_no_account),
            WriterAiStatus.failureMessages(WriterOnlineBlocker.NO_ACCOUNT, hasLocalModel = true, failure = timeout)
        )
        assertEquals(
            listOf(R.string.ai_error_timeout, R.string.writer_online_offline),
            WriterAiStatus.failureMessages(WriterOnlineBlocker.OFFLINE, hasLocalModel = true, failure = timeout)
        )
        assertEquals(
            listOf(R.string.ai_error_timeout, R.string.writer_online_blocked),
            WriterAiStatus.failureMessages(WriterOnlineBlocker.BLOCKED, hasLocalModel = true, failure = timeout)
        )
        assertEquals(
            listOf(R.string.ai_error_timeout, R.string.writer_online_consent),
            WriterAiStatus.failureMessages(WriterOnlineBlocker.CONSENT_REQUIRED, hasLocalModel = true, failure = timeout)
        )
    }

    @Test
    fun localLoadFailureExplainsDisabledOfflineAndMissingAccount() {
        val load = GenerateResult("", GenerateResult.ERROR_LOCAL_LOAD)
        assertEquals(
            listOf(R.string.ai_error_load, R.string.writer_online_disabled),
            WriterAiStatus.failureMessages(WriterOnlineBlocker.DISABLED, hasLocalModel = true, failure = load)
        )
        assertEquals(
            listOf(R.string.ai_error_load, R.string.writer_online_no_account),
            WriterAiStatus.failureMessages(WriterOnlineBlocker.NO_ACCOUNT, hasLocalModel = true, failure = load)
        )
        assertEquals(
            listOf(R.string.ai_error_load, R.string.writer_online_offline),
            WriterAiStatus.failureMessages(WriterOnlineBlocker.OFFLINE, hasLocalModel = true, failure = load)
        )
    }

    @Test
    fun onlineFailureKeepsItsPreciseCause() {
        val key = GenerateResult("", GenerateResult.ERROR_ONLINE_KEY)
        assertEquals(
            listOf(R.string.ai_error_online_key),
            WriterAiStatus.failureMessages(WriterOnlineBlocker.NONE, hasLocalModel = true, failure = key)
        )
        val network = GenerateResult("", GenerateResult.ERROR_ONLINE_NETWORK)
        assertEquals(
            listOf(R.string.ai_error_online_network),
            WriterAiStatus.failureMessages(WriterOnlineBlocker.NONE, hasLocalModel = false, failure = network)
        )
        assertEquals(
            listOf(R.string.ai_cancelled),
            WriterAiStatus.failureMessages(
                WriterOnlineBlocker.DISABLED,
                hasLocalModel = false,
                failure = GenerateResult("", cancelled = true)
            )
        )
    }
}
