package com.harputoglu.orhun.util

/** Décision d'accès à internet selon le mode choisi, le consentement et le profil. */
enum class InternetDecision {
    ALLOWED,
    BLOCKED_OFFLINE,
    BLOCKED_INCOGNITO,
    NEED_CONSENT
}

/**
 * Contrôle l'accès à internet. Fonction pure, testée par InternetGateTest.
 * Modes : "offline", "on_demand", "always", "ask".
 */
object InternetGate {
    fun check(
        incognito: Boolean,
        mode: String,
        consent: Boolean,
        childRestricted: Boolean = false,
        askApproved: Boolean = false
    ): InternetDecision = when {
        incognito || childRestricted -> InternetDecision.BLOCKED_INCOGNITO
        mode == "offline" -> InternetDecision.BLOCKED_OFFLINE
        (mode == "ask" && !askApproved) || !consent -> InternetDecision.NEED_CONSENT
        else -> InternetDecision.ALLOWED
    }
}
