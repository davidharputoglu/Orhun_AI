package com.harputoglu.orhun.util

import java.io.BufferedReader
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Protocole des messages de synchronisation entre appareils Orhun.
 * Format : ORHUN1|<jeton ou preuve>|<COMMANDE>|<données>
 * Un message sans jeton valide ou avec une commande inconnue est refusé.
 *
 * Les commandes SYNC_* transportent un instantané GZIP+Base64 (sans « | ») :
 *  - SYNC_EXCHANGE : l'appareil A envoie son instantané, l'appareil B le fusionne
 *    puis répond SYNC_SNAPSHOT avec le sien ;
 *  - SYNC_PULL : demande l'instantané local (réponse SYNC_SNAPSHOT) ;
 *  - SYNC_SNAPSHOT : réponse contenant l'instantané local.
 *
 * Les nouveaux échanges chiffrent la charge utile avec le jeton partagé
 * (AES-256-GCM, préfixe ORHUN_ENC1:) et n'envoient plus le jeton en clair :
 * le champ d'authentification contient une preuve HMAC-SHA256 à nonce
 * (`S2.<nonce>.<hmac>`). Le format des trames et les commandes restent
 * inchangés ; une ancienne trame `ORHUN1|<jeton brut>|...` reste acceptée en
 * réception pour la compatibilité.
 */
object SyncProtocol {
    const val VERSION = "ORHUN1"
    const val MAX_TOKEN_LENGTH = 64
    private const val TOKEN_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    // 20 caractères sur un alphabet de 32 = 100 bits d'entropie.
    private const val TOKEN_LENGTH = 20
    const val MAX_DATA_CHARS = 8_000_000
    const val MAX_FRAME_CHARS = MAX_DATA_CHARS + 512

    const val AUTH_V2_PREFIX = "S2."
    private const val NONCE_BYTES = 12
    private const val AUTH_KEY_DOMAIN = "orhun-sync-auth-v1:"

    const val CMD_SYNC_EXCHANGE = "SYNC_EXCHANGE"
    const val CMD_SYNC_PULL = "SYNC_PULL"
    const val CMD_SYNC_PUSH = "SYNC_PUSH"
    const val CMD_SYNC_SNAPSHOT = "SYNC_SNAPSHOT"
    const val CMD_TV_COMMAND = "TV_COMMAND"
    const val CMD_ACK = "ACK"

    val ALLOWED_COMMANDS = setOf(
        "OPEN_TELEX", "OPEN_TELEXT", "VOLUME_UP", "VOLUME_DOWN",
        "SHOW_NOTE", "SHOW_ANNOUNCEMENT", "LAUNCH_APP", "PLAY_MEDIA",
        "MEDIA_PLAY", "MEDIA_PAUSE", "MEDIA_SEEK", "ANNOUNCE_VOICE",
        CMD_TV_COMMAND, CMD_ACK,
        CMD_SYNC_EXCHANGE, CMD_SYNC_PULL, CMD_SYNC_PUSH, CMD_SYNC_SNAPSHOT
    )

    data class Message(val command: String, val data: String)

    /** Trame vérifiée : [v2] vaut true pour une preuve HMAC, false pour un ancien jeton brut. */
    data class VerifiedFrame(val message: Message, val v2: Boolean, val nonce: String?)

    /** Trame authentifiée prête à envoyer, avec le nonce de requête à vérifier dans la réponse. */
    data class AuthenticatedFrame(val raw: String, val nonce: String)

    fun generateToken(random: SecureRandom = SecureRandom()): String {
        val sb = StringBuilder(TOKEN_LENGTH)
        repeat(TOKEN_LENGTH) {
            sb.append(TOKEN_ALPHABET[random.nextInt(TOKEN_ALPHABET.length)])
        }
        return sb.toString()
    }

    /** Jeton non vide, de longueur bornée, sans caractère de contrôle. */
    fun isValidToken(token: String): Boolean =
        token.isNotEmpty() && token.length <= MAX_TOKEN_LENGTH && token.isNotBlank() &&
            token.none { it.isISOControl() }

    /** Ancien encodage en clair, conservé pour les tests et la compatibilité. */
    fun encode(token: String, command: String, data: String = ""): String =
        "$VERSION|$token|${command.uppercase()}|$data"

    fun decode(raw: String): Message? {
        val parts = raw.trim().split("|", limit = 4)
        if (parts.size < 3) return null
        if (parts[0] != VERSION) return null
        val token = parts[1]
        if (!isValidToken(token)) return null
        val command = parts[2].trim().uppercase()
        if (command !in ALLOWED_COMMANDS) return null
        val data = if (parts.size > 3) parts[3] else ""
        if (data.length > MAX_DATA_CHARS) return null
        return Message(command, data)
    }

    /**
     * Construit une trame avec preuve HMAC-SHA256 et nonce aléatoire.
     * Le jeton n'est jamais écrit sur le réseau.
     */
    fun encodeAuthenticated(
        token: String,
        command: String,
        data: String = "",
        nonce: ByteArray = newNonce()
    ): AuthenticatedFrame {
        require(isValidToken(token)) { "jeton de synchronisation invalide" }
        val commandUpper = command.uppercase()
        val nonceText = base64Url(nonce)
        val mac = hmac(token, requestMessage(commandUpper, nonceText, data))
        val auth = AUTH_V2_PREFIX + nonceText + "." + base64Url(mac)
        return AuthenticatedFrame("$VERSION|$auth|$commandUpper|$data", nonceText)
    }

    /** Construit la réponse à une requête authentifiée, liée au nonce de cette requête. */
    fun encodeResponse(
        token: String,
        command: String,
        data: String,
        requestNonce: String,
        nonce: ByteArray = newNonce()
    ): String {
        require(isValidToken(token)) { "jeton de synchronisation invalide" }
        val commandUpper = command.uppercase()
        val nonceText = base64Url(nonce)
        val mac = hmac(token, responseMessage(commandUpper, nonceText, requestNonce, data))
        val auth = AUTH_V2_PREFIX + nonceText + "." + base64Url(mac)
        return "$VERSION|$auth|$commandUpper|$data"
    }

    /**
     * Vérifie une trame reçue : preuve HMAC v2 si le champ commence par S2.,
     * sinon ancien jeton brut comparé en temps constant. Retourne null si le
     * jeton, la commande, la preuve ou la taille sont invalides.
     */
    fun verifyFrame(
        raw: String,
        expectedToken: String,
        role: String = "request",
        expectedCommand: String? = null,
        requestNonce: String? = null
    ): VerifiedFrame? {
        if (!isValidToken(expectedToken)) return null
        val parts = raw.trim().split("|", limit = 4)
        if (parts.size < 3 || parts[0] != VERSION) return null
        val auth = parts[1]
        val command = parts[2].trim().uppercase()
        if (command !in ALLOWED_COMMANDS) return null
        if (expectedCommand != null && command != expectedCommand.uppercase()) return null
        val data = if (parts.size > 3) parts[3] else ""
        if (data.length > MAX_DATA_CHARS) return null

        // Un jeton manuel peut commencer par S2. ; seule une preuve qui n'est pas
        // exactement le jeton attendu est traitée comme une preuve v2.
        if (auth.startsWith(AUTH_V2_PREFIX) && !tokenMatches(expectedToken, auth)) {
            val fields = auth.removePrefix(AUTH_V2_PREFIX).split(".")
            if (fields.size != 2) return null
            val nonce = fields[0]
            val mac = fields[1]
            if (nonce.isEmpty() || nonce.length > 32 || mac.isEmpty() || mac.length > 64) return null
            val message = if (role == "response") {
                responseMessage(command, nonce, requestNonce.orEmpty(), data)
            } else {
                requestMessage(command, nonce, data)
            }
            val expectedMac = base64Url(hmac(expectedToken, message))
            if (!MessageDigest.isEqual(
                    expectedMac.toByteArray(Charsets.UTF_8),
                    mac.toByteArray(Charsets.UTF_8)
                )
            ) return null
            return VerifiedFrame(Message(command, data), v2 = true, nonce = nonce)
        }

        if (!isValidToken(auth) || !tokenMatches(expectedToken, auth)) return null
        return VerifiedFrame(Message(command, data), v2 = false, nonce = null)
    }

    /** Compare le jeton reçu au jeton attendu en temps constant (empreintes SHA-256). */
    fun tokenMatches(expected: String, provided: String): Boolean {
        if (!isValidToken(expected) || !isValidToken(provided)) return false
        val expectedHash = MessageDigest.getInstance("SHA-256")
            .digest(expected.toByteArray(Charsets.UTF_8))
        val providedHash = MessageDigest.getInstance("SHA-256")
            .digest(provided.toByteArray(Charsets.UTF_8))
        return MessageDigest.isEqual(expectedHash, providedHash)
    }

    /** Extrait le nonce d'une preuve HMAC v2 (ou null), sans vérifier la signature. */
    fun authNonceOf(raw: String): String? {
        val parts = raw.trim().split("|", limit = 4)
        if (parts.size < 3 || parts[0] != VERSION) return null
        val auth = parts[1]
        if (!auth.startsWith(AUTH_V2_PREFIX)) return null
        val fields = auth.removePrefix(AUTH_V2_PREFIX).split(".")
        if (fields.size != 2) return null
        return fields[0].takeIf { it.isNotEmpty() && it.length <= 32 }
    }

    /** Lit commande et données sans vérifier l'authenticité (pour reconnaître un refus de jeton). */
    fun peekFrame(raw: String): Message? {
        val parts = raw.trim().split("|", limit = 4)
        if (parts.size < 3 || parts[0] != VERSION) return null
        val command = parts[2].trim().uppercase()
        if (command !in ALLOWED_COMMANDS) return null
        val data = if (parts.size > 3) parts[3] else ""
        if (data.length > MAX_DATA_CHARS) return null
        return Message(command, data)
    }

    /** Extrait le jeton d'un message brut ancien format (ou null). */
    fun tokenOf(raw: String): String? {
        val parts = raw.trim().split("|", limit = 4)
        if (parts.size < 3 || parts[0] != VERSION) return null
        return parts[1].takeIf { isValidToken(it) }
    }

    /** Vrai pour les commandes qui échangent un instantané de données. */
    fun isSyncCommand(command: String): Boolean =
        command.uppercase() in setOf(CMD_SYNC_EXCHANGE, CMD_SYNC_PULL, CMD_SYNC_PUSH, CMD_SYNC_SNAPSHOT)

    /**
     * Lit une ligne UTF-8 avec une taille maximale, pour éviter qu'un pair
     * malveillant force une allocation mémoire illimitée. Retourne null en cas
     * de dépassement ou de fin de flux sans donnée.
     */
    fun readLine(reader: BufferedReader, maxChars: Int = MAX_FRAME_CHARS): String? {
        val sb = StringBuilder()
        while (true) {
            val c = reader.read()
            if (c == -1) return if (sb.isEmpty()) null else sb.toString()
            if (c == '\n'.code) return sb.toString().trimEnd('\r')
            if (sb.length >= maxChars) return null
            sb.append(c.toChar())
        }
    }

    private fun requestMessage(command: String, nonce: String, data: String): String =
        "request|$command|$nonce|$data"

    private fun responseMessage(
        command: String,
        nonce: String,
        requestNonce: String,
        data: String
    ): String = "response|$command|$nonce|$requestNonce|$data"

    private fun newNonce(): ByteArray =
        ByteArray(NONCE_BYTES).also { SecureRandom().nextBytes(it) }

    private fun base64Url(bytes: ByteArray): String =
        Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)

    private fun hmac(token: String, message: String): ByteArray {
        val key = MessageDigest.getInstance("SHA-256")
            .digest((AUTH_KEY_DOMAIN + token).toByteArray(Charsets.UTF_8))
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        return mac.doFinal(message.toByteArray(Charsets.UTF_8))
    }
}
