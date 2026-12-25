package com.harputoglu.orhun.util

import android.content.Context
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket

/**
 * Télécommande Orhun TV : envoie des commandes au protocole local authentifié
 * (_orhun._tcp, commande TV_COMMAND). La TV ouvre l'écran demandé ou lance l'action.
 */
object OrhunTvRemote {
    data class Result(val ok: Boolean, val message: String = "")

    enum class Tab(val key: String) {
        HOME("home"),
        NOTES("notes"),
        WRITER("writer"),
        AI("ai"),
        TOOLS("tools"),
        AUTOMATION("automation"),
        PROFILES("profiles"),
        SETTINGS("settings")
    }

    enum class Action(val wire: String) {
        OPEN_TAB("OPEN_TAB"),
        SHOW_MESSAGE("SHOW_MESSAGE"),
        VOLUME_UP("VOLUME_UP"),
        VOLUME_DOWN("VOLUME_DOWN"),
        MEDIA_PLAY("MEDIA_PLAY"),
        MEDIA_PAUSE("MEDIA_PAUSE")
    }

    /** Construit la trame TV_COMMAND authentifiée, ou null si l'action ou l'argument est invalide. */
    fun encodeFrame(token: String, action: Action, argument: String = ""): String? {
        if (!SyncProtocol.isValidToken(token)) return null
        val payload = when (action) {
            Action.OPEN_TAB -> {
                val key = argument.trim().lowercase()
                if (Tab.values().none { it.key == key }) return null
                "${action.wire}|$key"
            }
            Action.SHOW_MESSAGE -> {
                val clean = OrhunTvMessage.normalizeMessage(argument)
                if (clean.isEmpty() || clean.length > OrhunTvMessage.MAX_MESSAGE_CHARS) return null
                "${action.wire}|$clean"
            }
            else -> action.wire
        }
        return runCatching {
            SyncProtocol.encodeAuthenticated(token, SyncProtocol.CMD_TV_COMMAND, payload).raw
        }.getOrNull()
    }

    suspend fun send(
        context: Context,
        host: String,
        port: Int,
        action: Action,
        argument: String = "",
        timeoutMs: Int = 8_000
    ): Result = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        val prefs = UserPreferences(app)
        if (prefs.incognito) return@withContext Result(false, "mode incognito")
        if (host.isBlank() || port !in 1..65535) {
            return@withContext Result(false, "adresse Orhun TV invalide")
        }
        val token = prefs.syncToken
        if (!SyncProtocol.isValidToken(token)) {
            return@withContext Result(false, "jeton de synchronisation invalide")
        }
        val frame = encodeFrame(token, action, argument)
            ?: return@withContext Result(false, "commande TV invalide")
        val nonce = SyncProtocol.authNonceOf(frame)
            ?: return@withContext Result(false, "commande TV invalide")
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
