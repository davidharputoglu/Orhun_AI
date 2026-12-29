package com.harputoglu.orhun.ai

import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.util.InternetDecision
import com.harputoglu.orhun.util.InternetGate

/** Demande l'accord à l'utilisateur ; [askMode] est vrai en mode « Demander à chaque fois ». */
typealias OnlineConsentPrompt = suspend (askMode: Boolean) -> Boolean

/** État de l'IA en ligne pour une demande : autorisée, à demander, ou bloquée. */
enum class OnlineConsentStatus {
    ALLOWED,
    ASK,
    BLOCKED
}

/**
 * Décide, pour une demande donnée, si l'IA en ligne peut être utilisée,
 * doit demander l'accord de l'utilisateur, ou est bloquée.
 *
 * En mode « Demander à chaque fois », l'accord vaut seulement pour cette instance,
 * donc pour cette demande. Une nouvelle demande crée une nouvelle instance et
 * redemande l'accord.
 */
class OnlineConsentGate(
    val onlineEnabled: Boolean,
    val hasAccount: Boolean,
    private val incognito: Boolean,
    private val mode: String,
    consent: Boolean,
    private val childRestricted: Boolean = false
) {
    private var consent = consent
    private var asked = false

    /** Décision d'accès à internet de cette demande (ALLOWED après accord, NEED_CONSENT sans accord). */
    var decision: InternetDecision = InternetGate.check(
        incognito, mode, consent, childRestricted, askApproved = false
    )
        private set

    var status: OnlineConsentStatus = evaluate(decision)
        private set

    /** Vrai si l'utilisateur a accepté l'envoi en ligne pour cette demande. */
    var askApproved: Boolean = false
        private set

    /** Vrai si l'utilisateur a refusé l'envoi en ligne pour cette demande. */
    var refused: Boolean = false
        private set

    /** Vrai si l'IA en ligne peut être appelée sans nouvel accord. */
    val canUse: Boolean get() = status == OnlineConsentStatus.ALLOWED

    /** Vrai si l'IA en ligne est possible, avec ou sans accord à demander. */
    val canTry: Boolean get() = status != OnlineConsentStatus.BLOCKED

    /** Vrai s'il faut afficher la demande d'accord. Une seule fois par demande. */
    fun shouldAsk(): Boolean {
        if (status != OnlineConsentStatus.ASK || asked) return false
        asked = true
        return true
    }

    /** Vrai si le texte d'accord doit citer le mode « Demander à chaque fois ». */
    val askMode: Boolean get() = mode == UserPreferences.INTERNET_ASK

    /**
     * Demande l'accord via [prompt] si besoin, une seule fois par demande.
     * Retourne vrai seulement si l'IA en ligne est autorisée pour cette demande.
     * [onAccepted] est appelé quand l'utilisateur accepte (pour enregistrer le consentement).
     */
    suspend fun requestConsent(
        prompt: OnlineConsentPrompt,
        onAccepted: suspend () -> Unit = {}
    ): Boolean {
        if (canUse) return true
        if (!shouldAsk()) return false
        val accepted = prompt(askMode)
        if (!accepted) {
            refuse()
            return false
        }
        onAccepted()
        approve()
        return canUse
    }

    /** Enregistre l'accord de l'utilisateur pour cette demande seulement. */
    fun approve() {
        if (status != OnlineConsentStatus.ASK) return
        consent = true
        askApproved = mode == UserPreferences.INTERNET_ASK
        decision = InternetGate.check(incognito, mode, consent, childRestricted, askApproved)
        status = evaluate(decision)
    }

    /** Enregistre le refus de l'utilisateur pour cette demande. */
    fun refuse() {
        if (status != OnlineConsentStatus.ASK) return
        refused = true
        status = OnlineConsentStatus.BLOCKED
    }

    private fun evaluate(decision: InternetDecision): OnlineConsentStatus = when {
        !onlineEnabled || !hasAccount -> OnlineConsentStatus.BLOCKED
        decision == InternetDecision.ALLOWED -> OnlineConsentStatus.ALLOWED
        decision == InternetDecision.NEED_CONSENT -> OnlineConsentStatus.ASK
        else -> OnlineConsentStatus.BLOCKED
    }
}
