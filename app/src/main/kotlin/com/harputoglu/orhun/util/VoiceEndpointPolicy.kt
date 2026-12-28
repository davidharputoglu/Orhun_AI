package com.harputoglu.orhun.util

/**
 * Décide quand une écoute vocale est terminée.
 * On attend la fin réelle de la phrase : après une parole, il faut un vrai silence
 * complet ; sans parole, seule la durée maximale arrête l'écoute.
 */
object VoiceEndpointPolicy {
    fun hasEnded(
        now: Long,
        startedAt: Long,
        lastVoiceAt: Long,
        heardSpeech: Boolean,
        silenceTimeoutMs: Long,
        maxDurationMs: Long
    ): Boolean {
        if (maxDurationMs > 0 && now - startedAt >= maxDurationMs) return true
        if (silenceTimeoutMs > 0 && heardSpeech && now - lastVoiceAt >= silenceTimeoutMs) return true
        return false
    }
}
