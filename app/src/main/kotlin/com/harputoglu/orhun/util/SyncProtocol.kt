package com.harputoglu.orhun.util

import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Protocole des messages de synchronisation entre appareils Orhun.
 * Format : ORHUN1|<jeton>|<COMMANDE>|<données>
 * Un message sans jeton valide ou avec une commande inconnue est refusé.
 *
 * Les commandes SYNC_* transportent un instantané GZIP+Base64 (sans « | ») :
 *  - SYNC_EXCHANGE : l'appareil A envoie son instantané, l'appareil B le fusionne
 *    puis répond SYNC_SNAPSHOT avec le sien ;
 *  - SYNC_PULL : demande l'instantané local (réponse SYNC_SNAPSHOT) ;
 *  - SYNC_SNAPSHOT : réponse contenant l'instantané local.
 */
object SyncProtocol {
    const val VERSION = "ORHUN1"
    const val MAX_TOKEN_LENGTH = 64
    private const val TOKEN_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    private const val TOKEN_LENGTH = 10
    private const val MAX_DATA_CHARS = 8_000_000

    const val CMD_SYNC_EXCHANGE = "SYNC_EXCHANGE"
    const val CMD_SYNC_PULL = "SYNC_PULL"
    const val CMD_SYNC_PUSH = "SYNC_PUSH"
    const val CMD_SYNC_SNAPSHOT = "SYNC_SNAPSHOT"

    val ALLOWED_COMMANDS = setOf(
        "OPEN_TELEX", "OPEN_TELEXT", "VOLUME_UP", "VOLUME_DOWN",
        "SHOW_NOTE", "SHOW_ANNOUNCEMENT", "LAUNCH_APP", "PLAY_MEDIA",
        "MEDIA_PLAY", "MEDIA_PAUSE", "MEDIA_SEEK", "ANNOUNCE_VOICE",
        CMD_SYNC_EXCHANGE, CMD_SYNC_PULL, CMD_SYNC_PUSH, CMD_SYNC_SNAPSHOT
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
        val data = if (parts.size > 3) parts[3] else ""
        if (data.length > MAX_DATA_CHARS) return null
        return Message(command, data)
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

    /** Vrai pour les commandes qui échangent un instantané de données. */
    fun isSyncCommand(command: String): Boolean =
        command.uppercase() in setOf(CMD_SYNC_EXCHANGE, CMD_SYNC_PULL, CMD_SYNC_PUSH, CMD_SYNC_SNAPSHOT)
}
