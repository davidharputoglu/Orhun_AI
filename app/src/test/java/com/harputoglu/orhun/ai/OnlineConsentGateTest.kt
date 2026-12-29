package com.harputoglu.orhun.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OnlineConsentGateTest {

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
    fun allowedOnlineNeedsNoPrompt() {
        val g = gate(mode = "always")
        assertEquals(OnlineConsentStatus.ALLOWED, g.status)
        assertTrue(g.canUse)
        assertTrue(g.canTry)
        assertFalse(g.shouldAsk())
        assertFalse(g.askApproved)
    }

    @Test
    fun disabledOrMissingAccountIsBlocked() {
        val disabled = gate(onlineEnabled = false, mode = "ask")
        assertEquals(OnlineConsentStatus.BLOCKED, disabled.status)
        assertFalse(disabled.canTry)
        assertFalse(disabled.canUse)
        assertFalse(disabled.shouldAsk())
        disabled.approve()
        assertFalse(disabled.canUse)

        val noAccount = gate(hasAccount = false, mode = "ask")
        assertEquals(OnlineConsentStatus.BLOCKED, noAccount.status)
        assertFalse(noAccount.canTry)
        assertFalse(noAccount.shouldAsk())
    }

    @Test
    fun offlineIncognitoAndChildAreBlocked() {
        listOf(
            gate(mode = "offline"),
            gate(mode = "ask", incognito = true),
            gate(mode = "ask", childRestricted = true)
        ).forEach { g ->
            assertEquals(OnlineConsentStatus.BLOCKED, g.status)
            assertFalse(g.canTry)
            assertFalse(g.canUse)
            assertFalse(g.shouldAsk())
            g.approve()
            assertFalse(g.canUse)
        }
    }

    @Test
    fun askModeAsksOnceAndApprovalAppliesOnlyToThisRequest() {
        val first = gate(mode = "ask")
        assertEquals(OnlineConsentStatus.ASK, first.status)
        assertFalse(first.canUse)
        assertTrue(first.canTry)
        assertTrue(first.shouldAsk())
        assertFalse(first.shouldAsk())
        first.approve()
        assertEquals(OnlineConsentStatus.ALLOWED, first.status)
        assertTrue(first.canUse)
        assertTrue(first.askApproved)
        assertFalse(first.refused)

        val second = gate(mode = "ask")
        assertEquals(OnlineConsentStatus.ASK, second.status)
        assertTrue(second.shouldAsk())
    }

    @Test
    fun firstUseConsentIsAskedWithoutPerRequestFlagInAlwaysMode() {
        val g = gate(mode = "always", consent = false)
        assertEquals(OnlineConsentStatus.ASK, g.status)
        assertTrue(g.shouldAsk())
        g.approve()
        assertTrue(g.canUse)
        assertFalse(g.askApproved)
    }

    @Test
    fun refusalBlocksOnlineForThisRequestAndStaysRefused() {
        val g = gate(mode = "ask")
        assertTrue(g.shouldAsk())
        g.refuse()
        assertTrue(g.refused)
        assertEquals(OnlineConsentStatus.BLOCKED, g.status)
        assertFalse(g.canTry)
        assertFalse(g.canUse)
        assertFalse(g.shouldAsk())
        g.approve()
        assertFalse(g.canUse)
        assertTrue(g.refused)
    }

    @Test
    fun approvalDoesNotBypassInternetBlocks() {
        val offline = gate(mode = "ask", consent = false)
        assertTrue(offline.shouldAsk())
        offline.approve()
        assertTrue(offline.canUse)

        val stillOffline = gate(mode = "offline", consent = false)
        assertFalse(stillOffline.shouldAsk())
        stillOffline.approve()
        assertFalse(stillOffline.canUse)

        val stillIncognito = gate(mode = "ask", incognito = true)
        assertFalse(stillIncognito.shouldAsk())
        stillIncognito.approve()
        assertFalse(stillIncognito.canUse)

        val stillChild = gate(mode = "ask", childRestricted = true)
        assertFalse(stillChild.shouldAsk())
        stillChild.approve()
        assertFalse(stillChild.canUse)
    }
}
