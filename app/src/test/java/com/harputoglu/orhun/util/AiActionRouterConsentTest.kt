package com.harputoglu.orhun.util

import com.harputoglu.orhun.ai.OnlineConsentGate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiActionRouterConsentTest {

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

    private val localPlan = """{"action":"open_app","app":"whatsapp"}"""
    private val onlinePlan = """{"action":"open_url","url":"https://example.com"}"""

    @Test
    fun localPlanDoesNotAskForOnlineConsent() = runBlocking {
        val g = gate()
        var prompts = 0
        var onlineCalls = 0
        val plan = generateActionPlan(
            hasLocalModel = true,
            onlineConsent = g,
            preferOnline = false,
            promptOnlineConsent = { prompts++; true },
            generateLocal = { localPlan },
            generateOnline = { onlineCalls++; onlinePlan }
        )
        assertEquals(localPlan, plan)
        assertEquals(0, prompts)
        assertEquals(0, onlineCalls)
        assertFalse(g.askApproved)
    }

    @Test
    fun askModeLocalFailureAsksThenUsesOnlineWithApproval() = runBlocking {
        val g = gate()
        val asked = mutableListOf<Boolean>()
        var onlineCalls = 0
        val plan = generateActionPlan(
            hasLocalModel = true,
            onlineConsent = g,
            preferOnline = false,
            promptOnlineConsent = { askMode -> asked += askMode; true },
            generateLocal = { null },
            generateOnline = {
                onlineCalls++
                if (g.askApproved) onlinePlan else null
            }
        )
        assertEquals(onlinePlan, plan)
        assertEquals(listOf(true), asked)
        assertEquals(1, onlineCalls)
        assertTrue(g.askApproved)
        assertFalse(g.refused)
    }

    @Test
    fun askModeRefusalSkipsOnlineAndSkipsMissingLocal() = runBlocking {
        val g = gate()
        var prompts = 0
        var onlineCalls = 0
        var localCalls = 0
        val plan = generateActionPlan(
            hasLocalModel = false,
            onlineConsent = g,
            preferOnline = false,
            promptOnlineConsent = { prompts++; false },
            generateLocal = { localCalls++; localPlan },
            generateOnline = { onlineCalls++; onlinePlan }
        )
        assertNull(plan)
        assertEquals(1, prompts)
        assertEquals(0, onlineCalls)
        assertEquals(0, localCalls)
        assertTrue(g.refused)
        assertFalse(g.canTry)
    }

    @Test
    fun askModeOnlineFirstAsksBeforeLocalAndFallsBackWhenRefused() = runBlocking {
        val g = gate()
        var localCalls = 0
        var onlineCalls = 0
        val plan = generateActionPlan(
            hasLocalModel = true,
            onlineConsent = g,
            preferOnline = true,
            promptOnlineConsent = { false },
            generateLocal = { localCalls++; localPlan },
            generateOnline = { onlineCalls++; onlinePlan }
        )
        assertEquals(localPlan, plan)
        assertEquals(1, localCalls)
        assertEquals(0, onlineCalls)
        assertTrue(g.refused)
    }

    @Test
    fun askModeOnlineFirstApprovalUsesOnlineWithoutLocal() = runBlocking {
        val g = gate()
        var localCalls = 0
        val plan = generateActionPlan(
            hasLocalModel = true,
            onlineConsent = g,
            preferOnline = true,
            promptOnlineConsent = { true },
            generateLocal = { localCalls++; localPlan },
            generateOnline = { onlinePlan }
        )
        assertEquals(onlinePlan, plan)
        assertEquals(0, localCalls)
        assertTrue(g.askApproved)
    }

    @Test
    fun newPlanRequestAsksAgainInAskMode() = runBlocking {
        var prompts = 0
        repeat(2) {
            val g = gate()
            val plan = generateActionPlan(
                hasLocalModel = false,
                onlineConsent = g,
                preferOnline = false,
                promptOnlineConsent = { prompts++; true },
                generateLocal = { localPlan },
                generateOnline = { onlinePlan }
            )
            assertEquals(onlinePlan, plan)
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
            val plan = generateActionPlan(
                hasLocalModel = false,
                onlineConsent = g,
                preferOnline = true,
                promptOnlineConsent = { prompts++; true },
                generateLocal = { localPlan },
                generateOnline = { onlineCalls++; onlinePlan }
            )
            assertNull(plan)
            assertEquals(0, prompts)
            assertEquals(0, onlineCalls)
        }
    }

    @Test
    fun alwaysModeFirstUseAsksWithGeneralText() = runBlocking {
        val g = gate(mode = "always", consent = false)
        val asked = mutableListOf<Boolean>()
        val plan = generateActionPlan(
            hasLocalModel = false,
            onlineConsent = g,
            preferOnline = false,
            promptOnlineConsent = { askMode -> asked += askMode; true },
            generateLocal = { null },
            generateOnline = { if (g.canUse) onlinePlan else null }
        )
        assertEquals(onlinePlan, plan)
        assertEquals(listOf(false), asked)
        assertTrue(g.canUse)
        assertFalse(g.askApproved)
    }
}
