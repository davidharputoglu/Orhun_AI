package com.harputoglu.orhun.util

import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.Socket
import java.net.SocketTimeoutException

/**
 * Acquittement des commandes et messages Orhun TV : le téléphone envoie sa trame
 * authentifiée puis attend la réponse ACK signée de l'app TV sur la même connexion.
 */
object OrhunTvAck {
    data class Result(val ok: Boolean, val message: String = "")

    const val STATUS_OK = "OK"
    const val STATUS_DENIED_TOKEN = "DENIED|TOKEN"
    const val STATUS_DENIED_INCOGNITO = "DENIED|INCOGNITO"

    const val NO_RESPONSE_MESSAGE = "l’app TV ne répond pas (vérifie qu’elle est ouverte et à jour)"
    const val TOKEN_DENIED_MESSAGE = "jeton refusé par l’app TV (le même jeton est requis sur la TV)"

    /** Envoie une trame de commande et attend l'ACK de l'app TV. */
    fun sendAndReceive(
        socket: Socket,
        requestRaw: String,
        requestNonce: String,
        token: String,
        timeoutMs: Int
    ): Result {
        return try {
            socket.soTimeout = timeoutMs
            val writer = BufferedWriter(OutputStreamWriter(socket.getOutputStream(), Charsets.UTF_8))
            writer.write(requestRaw)
            writer.newLine()
            writer.flush()
            val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
            val line = SyncProtocol.readLine(reader)
                ?: return Result(false, NO_RESPONSE_MESSAGE)
            val verified = SyncProtocol.verifyFrame(
                raw = line,
                expectedToken = token,
                role = "response",
                expectedCommand = SyncProtocol.CMD_ACK,
                requestNonce = requestNonce
            )
            if (verified != null) return statusResult(verified.message.data)

            // Un refus de jeton est signé avec le jeton de la TV, différent de celui du téléphone :
            // la vérification HMAC échoue, mais la trame reste reconnaissable comme un refus.
            val peek = SyncProtocol.peekFrame(line)
            if (peek != null && peek.command == SyncProtocol.CMD_ACK && peek.data.startsWith("DENIED")) {
                return statusResult(peek.data)
            }
            Result(false, "réponse invalide de l’app TV (jeton différent ou version incompatible)")
        } catch (e: SocketTimeoutException) {
            Result(false, NO_RESPONSE_MESSAGE)
        } catch (e: Exception) {
            Result(false, e.message ?: "erreur réseau")
        }
    }

    /** Traduit le statut ACK (« OK » ou « DENIED|… ») en résultat clair. */
    fun statusResult(status: String): Result = when {
        status == STATUS_OK -> Result(true)
        status.startsWith("DENIED|") -> Result(false, reasonMessage(status.removePrefix("DENIED|")))
        else -> Result(false, "réponse inattendue de l’app TV : $status")
    }

    fun reasonMessage(reason: String): String = when (reason.trim().uppercase()) {
        "TOKEN" -> TOKEN_DENIED_MESSAGE
        "INCOGNITO" -> "l’app TV est en mode incognito"
        "UNSUPPORTED" -> "commande non prise en charge par cette version de l’app TV"
        else -> "accès refusé par l’app TV ($reason)"
    }
}
