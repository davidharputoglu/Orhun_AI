package com.harputoglu.orhun.util

import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Protocole des messages de synchronisation entre appareils Orhun.
 * Format : ORHUN1|<jeton>|<COMMANDE>|<données>
 * Un message sans jeton valide ou avec une commande inconnue est refusé.
 */
object SyncProtocol {
    const val VERSION = "ORHUN1"
    const val MAX_TOKEN_LENGTH = 64
    private const val TOKEN_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    private const val TOKEN_LENGTH = 10

    val ALLOWED_COMMANDS = setOf(
        "OPEN_TELEXT", "VOLUME_UP", "VOLUME_DOWN",
        "SHOW_NOTE", "SHOW_ANNOUNCEMENT", "LAUNCH_APP", "PLAY_MEDIA",
        "MEDIA_PLAY", "MEDIA_PAUSE", "MEDIA_SEEK", "ANNOUNCE_VOICE"
    )

    data class Message(val command: String, val data: String)

    fun generateToken(random: SecureRandom = SecureRandom()): String {
        val sb = StringBuilder(TOKEN_LENGTH)
        repeat(TOKEN_LENGTH) {
            sb.append(TOKEN_ALPHABET[random.nextInt(TOKEN_ALPHABET.length)])
        }
        return sb.toString()
    }

    fun encode(token: String, command: String, data: String = ""): String =
        "$VERSION|$token|${command.uppercase()}|$data"

    fun decode(raw: String): Message? {
        val parts = raw.trim().split("|", limit = 4)
        if (parts.size < 3) return null
        if (parts[0] != VERSION) return null
        val token = parts[1]
        if (token.isEmpty() || token.length > MAX_TOKEN_LENGTH) return null
        val command = parts[2].trim().uppercase()
        if (command !in ALLOWED_COMMANDS) return null
        return Message(command, if (parts.size > 3) parts[3] else "")
    }

    /** Compare le jeton reçu au jeton attendu en temps constant. */
    fun tokenMatches(expected: String, provided: String): Boolean {
        if (expected.isEmpty()) return false
        return MessageDigest.isEqual(expected.toByteArray(Charsets.UTF_8), provided.toByteArray(Charsets.UTF_8))
    }

    /** Extrait le jeton d'un message brut (ou null). */
    fun tokenOf(raw: String): String? {
        val parts = raw.trim().split("|", limit = 4)
        if (parts.size < 3 || parts[0] != VERSION) return null
        return parts[1].takeIf { it.isNotEmpty() && it.length <= MAX_TOKEN_LENGTH }
    }
}
