package com.harputoglu.orhun.ai

import com.harputoglu.orhun.R
import com.harputoglu.orhun.util.InternetDecision

/** Raison pour laquelle l’IA en ligne ne peut pas aider dans l’onglet Rédaction. */
enum class WriterOnlineBlocker {
    NONE,
    DISABLED,
    NO_ACCOUNT,
    OFFLINE,
    BLOCKED,
    CONSENT_REQUIRED
}

/**
 * Diagnostic de la rédaction IA : fonctions pures, testées par WriterAiStatusTest.
 * Explique clairement pourquoi l’IA en ligne ne prend pas le relais après un échec.
 */
object WriterAiStatus {
    /** Première condition qui empêche l’IA en ligne de fonctionner, ou NONE si elle est prête. */
    fun onlineBlocker(
        onlineEnabled: Boolean,
        hasAccount: Boolean,
        decision: InternetDecision
    ): WriterOnlineBlocker = when {
        !onlineEnabled -> WriterOnlineBlocker.DISABLED
        !hasAccount -> WriterOnlineBlocker.NO_ACCOUNT
        decision == InternetDecision.BLOCKED_OFFLINE -> WriterOnlineBlocker.OFFLINE
        decision == InternetDecision.BLOCKED_INCOGNITO -> WriterOnlineBlocker.BLOCKED
        decision == InternetDecision.NEED_CONSENT -> WriterOnlineBlocker.CONSENT_REQUIRED
        else -> WriterOnlineBlocker.NONE
    }

    /** Même diagnostic à partir du garde d'accord courant (refus, accord ou blocage). */
    fun onlineBlocker(onlineConsent: OnlineConsentGate): WriterOnlineBlocker = when {
        onlineConsent.refused || onlineConsent.status == OnlineConsentStatus.ASK ->
            WriterOnlineBlocker.CONSENT_REQUIRED
        onlineConsent.status == OnlineConsentStatus.ALLOWED -> WriterOnlineBlocker.NONE
        else -> onlineBlocker(
            onlineConsent.onlineEnabled,
            onlineConsent.hasAccount,
            onlineConsent.decision
        )
    }

    /**
     * Demande l'accord d'accès à internet pour une rédaction, si nécessaire.
     * En mode « Demander à chaque fois », [prompt] est appelé avant l'IA en ligne.
     */
    suspend fun ensureOnlineConsent(
        onlineConsent: OnlineConsentGate,
        prompt: OnlineConsentPrompt,
        onAccepted: suspend () -> Unit = {}
    ): Boolean = onlineConsent.requestConsent(prompt = prompt, onAccepted = onAccepted)

    /** Explique le blocage quand un modèle local existe déjà, ou null si l’IA en ligne est prête. */
    fun blockerMessageRes(blocker: WriterOnlineBlocker): Int? = when (blocker) {
        WriterOnlineBlocker.NONE -> null
        WriterOnlineBlocker.DISABLED -> R.string.writer_online_disabled
        WriterOnlineBlocker.NO_ACCOUNT -> R.string.writer_online_no_account
        WriterOnlineBlocker.OFFLINE -> R.string.writer_online_offline
        WriterOnlineBlocker.BLOCKED -> R.string.writer_online_blocked
        WriterOnlineBlocker.CONSENT_REQUIRED -> R.string.writer_online_consent
    }

    /** Message quand aucun modèle local n’est installé et que l’IA en ligne ne peut pas aider. */
    fun noModelMessageRes(blocker: WriterOnlineBlocker): Int = when (blocker) {
        WriterOnlineBlocker.DISABLED -> R.string.writer_fail_no_model_disabled
        WriterOnlineBlocker.NO_ACCOUNT -> R.string.writer_fail_no_model_no_account
        WriterOnlineBlocker.OFFLINE -> R.string.writer_fail_no_model_offline
        WriterOnlineBlocker.BLOCKED -> R.string.writer_fail_no_model_blocked
        WriterOnlineBlocker.CONSENT_REQUIRED -> R.string.writer_fail_no_model_consent
        WriterOnlineBlocker.NONE -> R.string.writer_ai_need_model
    }

    /**
     * Textes à afficher quand la rédaction échoue.
     * [failure] est le résultat de la tentative (locale ou en ligne), ou null si aucune n’a eu lieu.
     */
    fun failureMessages(
        blocker: WriterOnlineBlocker,
        hasLocalModel: Boolean,
        failure: GenerateResult?
    ): List<Int> {
        if (failure?.cancelled == true) return listOf(R.string.ai_cancelled)
        if (blocker != WriterOnlineBlocker.NONE) {
            if (!hasLocalModel) return listOf(noModelMessageRes(blocker))
            val local = failure?.takeIf { it.errorCode != 0 }?.let { AiErrors.messageRes(it) }
            return listOfNotNull(local, blockerMessageRes(blocker))
        }
        if (failure != null && failure.errorCode != 0) return listOf(AiErrors.messageRes(failure))
        return listOf(R.string.ai_error_generic)
    }
}
