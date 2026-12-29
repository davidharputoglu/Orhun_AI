package com.harputoglu.orhun.util

import org.junit.Assert.assertEquals
import org.junit.Test

class InternetGateTest {

    @Test
    fun offlineModeIsBlocked() {
        assertEquals(
            InternetDecision.BLOCKED_OFFLINE,
            InternetGate.check(incognito = false, mode = "offline", consent = true)
        )
    }

    @Test
    fun alwaysOrOnDemandWithConsentIsAllowed() {
        assertEquals(
            InternetDecision.ALLOWED,
            InternetGate.check(incognito = false, mode = "always", consent = true)
        )
        assertEquals(
            InternetDecision.ALLOWED,
            InternetGate.check(incognito = false, mode = "on_demand", consent = true)
        )
    }

    @Test
    fun askModeAlwaysNeedsConsent() {
        assertEquals(
            InternetDecision.NEED_CONSENT,
            InternetGate.check(incognito = false, mode = "ask", consent = true)
        )
    }

    @Test
    fun firstUseWithoutConsentNeedsConsent() {
        assertEquals(
            InternetDecision.NEED_CONSENT,
            InternetGate.check(incognito = false, mode = "always", consent = false)
        )
        assertEquals(
            InternetDecision.NEED_CONSENT,
            InternetGate.check(incognito = false, mode = "on_demand", consent = false)
        )
    }

    @Test
    fun incognitoBlocksEverything() {
        assertEquals(
            InternetDecision.BLOCKED_INCOGNITO,
            InternetGate.check(incognito = true, mode = "always", consent = true)
        )
        assertEquals(
            InternetDecision.BLOCKED_INCOGNITO,
            InternetGate.check(incognito = true, mode = "offline", consent = false)
        )
    }

    @Test
    fun childProfileBlocksInternet() {
        assertEquals(
            InternetDecision.BLOCKED_INCOGNITO,
            InternetGate.check(incognito = false, mode = "always", consent = true, childRestricted = true)
        )
    }

    @Test
    fun askModeIsAllowedOnlyWithApproval() {
        assertEquals(
            InternetDecision.ALLOWED,
            InternetGate.check(incognito = false, mode = "ask", consent = true, askApproved = true)
        )
    }

    @Test
    fun askApprovalDoesNotBypassOfflineIncognitoOrConsent() {
        assertEquals(
            InternetDecision.BLOCKED_OFFLINE,
            InternetGate.check(incognito = false, mode = "offline", consent = true, askApproved = true)
        )
        assertEquals(
            InternetDecision.BLOCKED_INCOGNITO,
            InternetGate.check(incognito = true, mode = "ask", consent = true, askApproved = true)
        )
        assertEquals(
            InternetDecision.BLOCKED_INCOGNITO,
            InternetGate.check(
                incognito = false, mode = "ask", consent = true,
                childRestricted = true, askApproved = true
            )
        )
        assertEquals(
            InternetDecision.NEED_CONSENT,
            InternetGate.check(incognito = false, mode = "ask", consent = false, askApproved = true)
        )
    }

    @Test
    fun offlineWinsOverMissingConsent() {
        assertEquals(
            InternetDecision.BLOCKED_OFFLINE,
            InternetGate.check(incognito = false, mode = "offline", consent = false)
        )
    }
}
