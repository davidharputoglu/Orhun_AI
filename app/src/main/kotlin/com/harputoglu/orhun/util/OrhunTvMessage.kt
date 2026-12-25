package com.harputoglu.orhun.util

import android.content.Context
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket

/**
 * Envoie un message texte à l'application Orhun installée sur une Android TV.
 * Utilise le protocole local authentifié existant (_orhun._tcp, commande SHOW_ANNOUNCEMENT).
 * Attend l'acquittement signé de l'app TV afin de confirmer la réception ou signaler un échec clair.
 */
object OrhunTvMessage {
    data class Result(val ok: Boolean, val message: String = "")

    const val MAX_MESSAGE_CHARS = 2_000

    /** Retire les retours à la ligne (le protocole est ligne par ligne) et les caractères de contrôle. */
    fun normalizeMessage(input: String): String {
        val singleLine = buildString(input.length) {
            input.forEach { ch ->
                when {
                    ch == '\n' || ch == '\r' || ch == '\t' -> append(' ')
                    !ch.isISOControl() -> append(ch)
                }
            }
        }
        return singleLine.replace(Regex(" {2,}"), " ").trim()
    }

    /** Construit la trame authentifiée comprise par le récepteur Orhun TV, ou null si invalide. */
    fun encodeFrame(token: String, message: String): String? {
        val clean = normalizeMessage(message)
        if (clean.isEmpty() || clean.length > MAX_MESSAGE_CHARS) return null
        if (!SyncProtocol.isValidToken(token)) return null
        return runCatching {
            SyncProtocol.encodeAuthenticated(token, "SHOW_ANNOUNCEMENT", clean).raw
        }.getOrNull()
    }

    suspend fun send(
        context: Context,
        host: String,
        port: Int,
        message: String,
        timeoutMs: Int = 8_000
    ): Result = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        val prefs = UserPreferences(app)
        if (prefs.incognito) return@withContext Result(false, "mode incognito")
        val clean = normalizeMessage(message)
        if (clean.isEmpty()) return@withContext Result(false, "message vide")
        if (clean.length > MAX_MESSAGE_CHARS) {
            return@withContext Result(false, "message trop long ($MAX_MESSAGE_CHARS caractères maximum)")
        }
        if (host.isBlank() || port !in 1..65535) {
            return@withContext Result(false, "adresse Orhun TV invalide")
        }
        val token = prefs.syncToken
        if (!SyncProtocol.isValidToken(token)) {
            return@withContext Result(false, "jeton de synchronisation invalide")
        }
        val frame = encodeFrame(token, clean)
            ?: return@withContext Result(false, "message invalide")
        val nonce = SyncProtocol.authNonceOf(frame)
            ?: return@withContext Result(false, "message invalide")
        var socket: Socket? = null
        try {
            socket = Socket()
            socket.connect(InetSocketAddress(host, port), timeoutMs)
            val ack = OrhunTvAck.sendAndReceive(socket, frame, nonce, token, timeoutMs)
            Result(ack.ok, ack.message)
        } catch (e: Exception) {
            Result(false, e.message ?: "erreur réseau")
        } finally {
            runCatching { socket?.close() }
        }
    }
}
