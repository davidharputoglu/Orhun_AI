package com.harputoglu.orhun.util

import java.security.MessageDigest

/**
 * Règles pures de résolution des conflits de synchronisation.
 *
 * Politique déterministe et symétrique : les deux appareils choisissent le même
 * gagnant pour une même paire de versions, quel que soit l'ordre de fusion.
 *  - la date de modification la plus récente gagne ;
 *  - à date égale, une suppression gagne sur une version active ;
 *  - sinon l'empreinte la plus élevée tranche (même si les deux versions sont actives).
 */
object SyncMergePolicy {

    fun resolve(
        localUpdatedAt: Long,
        localDeleted: Boolean,
        localFingerprint: String,
        incomingUpdatedAt: Long,
        incomingDeleted: Boolean,
        incomingFingerprint: String
    ): Boolean {
        if (incomingUpdatedAt > localUpdatedAt) return true
        if (incomingUpdatedAt < localUpdatedAt) return false
        if (localFingerprint == incomingFingerprint) return false
        if (localDeleted != incomingDeleted) return incomingDeleted
        return incomingFingerprint > localFingerprint
    }

    /** Empreinte stable des champs synchronisés, sans dépendre de l'ordre des champs. */
    fun fingerprint(vararg parts: Any?): String {
        val digest = MessageDigest.getInstance("SHA-256")
        parts.forEach { part ->
            val bytes = (part?.toString() ?: "\u0000").toByteArray(Charsets.UTF_8)
            digest.update(bytes.size.toString().toByteArray(Charsets.UTF_8))
            digest.update(0)
            digest.update(bytes)
            digest.update(0)
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
