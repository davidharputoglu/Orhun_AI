package com.harputoglu.orhun.service

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.util.Log
import com.harputoglu.orhun.util.OrhunTvAck
import com.harputoglu.orhun.util.SyncProtocol
import com.harputoglu.orhun.util.SyncSnapshots
import kotlinx.coroutines.runBlocking
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.io.PrintWriter
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread

/**
 * Serveur de synchronisation locale (NSD + TCP).
 * - commandes distantes historiques (volume, média, note…) : traitées par CommandProcessor ;
 * - échange d'instantanés (SYNC_EXCHANGE / SYNC_PULL / SYNC_PUSH) : fusion locale puis
 *   réponse SYNC_SNAPSHOT sur la même connexion.
 */
class SyncService(context: Context, private val onCommandReceived: (String) -> Unit) {

    private val appContext = context.applicationContext
    private val nsdManager = appContext.getSystemService(Context.NSD_SERVICE) as NsdManager
    private val commandProcessor = com.harputoglu.orhun.util.CommandProcessor(appContext)
    private val prefs = com.harputoglu.orhun.data.local.prefs.UserPreferences(appContext)
    private val serviceType = "_orhun._tcp."
    private val serviceName = "Orhun_${android.os.Build.MODEL}"
    private var serverSocket: ServerSocket? = null
    private var localPort: Int = 0

    private val registrationListener = object : NsdManager.RegistrationListener {
        override fun onServiceRegistered(NsdServiceInfo: NsdServiceInfo) {
            Log.d("SyncService", "Service registered: ${NsdServiceInfo.serviceName}")
        }
        override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
        override fun onServiceUnregistered(arg0: NsdServiceInfo) {}
        override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
    }

    init {
        startServer()
    }

    private fun startServer() {
        thread {
            try {
                serverSocket = ServerSocket(0)
                localPort = serverSocket!!.localPort
                registerService(localPort)
                SyncManager.markServerRunning(true)

                while (true) {
                    val client = serverSocket?.accept() ?: break
                    handleClient(client)
                }
            } catch (e: Exception) {
                Log.e("SyncService", "Server error", e)
            } finally {
                SyncManager.markServerRunning(false)
            }
        }
    }

    private fun handleClient(socket: Socket) {
        thread {
            try {
                val reader = BufferedReader(InputStreamReader(socket.inputStream, Charsets.UTF_8))
                val writer = BufferedWriter(OutputStreamWriter(socket.outputStream, Charsets.UTF_8))
                val line = SyncProtocol.readLine(reader)
                if (!line.isNullOrBlank()) {
                    val token = prefs.syncToken
                    val verified = SyncProtocol.verifyFrame(line, token)
                    if (verified != null) {
                        val message = verified.message
                        if (SyncProtocol.isSyncCommand(message.command)) {
                            if (prefs.incognito) {
                                Log.w("SyncService", "Sync refusée : mode incognito")
                            } else {
                                handleSync(message, token, writer, verified)
                            }
                        } else if (prefs.incognito) {
                            Log.w("SyncService", "Message refusé : mode incognito")
                            respondAck(
                                writer,
                                token,
                                verified,
                                OrhunTvAck.STATUS_DENIED_INCOGNITO
                            )
                        } else {
                            val payload = if (message.data.isEmpty()) message.command else "${message.command}|${message.data}"
                            commandProcessor.processPayload(payload)
                            onCommandReceived(message.command)
                            respondAck(writer, token, verified, OrhunTvAck.STATUS_OK)
                        }
                    } else {
                        Log.w("SyncService", "Message refusé : jeton ou commande invalide")
                        // Répond un refus signé avec le jeton de la TV pour que le téléphone
                        // distingue un mauvais jeton d'une absence de réponse.
                        val nonce = SyncProtocol.authNonceOf(line)
                        val denial = if (nonce != null) {
                            SyncProtocol.encodeResponse(
                                token,
                                SyncProtocol.CMD_ACK,
                                OrhunTvAck.STATUS_DENIED_TOKEN,
                                nonce
                            )
                        } else {
                            SyncProtocol.encode(token, SyncProtocol.CMD_ACK, OrhunTvAck.STATUS_DENIED_TOKEN)
                        }
                        runCatching {
                            writer.write(denial)
                            writer.newLine()
                            writer.flush()
                        }
                    }
                }
                socket.close()
            } catch (e: Exception) {
                Log.e("SyncService", "Client error", e)
            }
        }
    }

    private fun respondAck(
        writer: BufferedWriter,
        token: String,
        verified: SyncProtocol.VerifiedFrame,
        status: String
    ) {
        runCatching {
            val response = if (verified.v2) {
                SyncProtocol.encodeResponse(
                    token,
                    SyncProtocol.CMD_ACK,
                    status,
                    verified.nonce.orEmpty()
                )
            } else {
                SyncProtocol.encode(token, SyncProtocol.CMD_ACK, status)
            }
            writer.write(response)
            writer.newLine()
            writer.flush()
        }
    }

    private fun handleSync(
        message: SyncProtocol.Message,
        token: String,
        writer: BufferedWriter,
        verified: SyncProtocol.VerifiedFrame
    ) {
        try {
            val incoming = when (message.command) {
                SyncProtocol.CMD_SYNC_EXCHANGE, SyncProtocol.CMD_SYNC_PUSH -> {
                    val snap = SyncSnapshots.decodePayload(message.data, token)
                    if (snap == null) {
                        Log.w("SyncService", "Instantané reçu invalide")
                        return
                    }
                    val result = runBlocking {
                        SyncSnapshots.merge(appContext, snap, SyncSnapshots.acceptSettings(appContext))
                    }
                    if (!result.ok) {
                        Log.w("SyncService", "Fusion refusée : ${result.message}")
                        return
                    }
                    SyncManager.report(
                        "Reçu de ${snap.device.ifBlank { "un appareil" }} : ${result.total} élément(s)",
                        result.total
                    )
                    snap
                }
                else -> null
            }
            if (message.command == SyncProtocol.CMD_SYNC_EXCHANGE || message.command == SyncProtocol.CMD_SYNC_PULL) {
                val local = runBlocking { SyncSnapshots.collect(appContext) }
                // Un pair récent reçoit un instantané chiffré et une preuve HMAC.
                // Un ancien pair qui envoie une trame en clair reçoit une réponse en clair.
                val response = if (verified.v2) {
                    val payload = SyncSnapshots.encodeEncryptedPayload(local, token)
                    SyncProtocol.encodeResponse(
                        token,
                        SyncProtocol.CMD_SYNC_SNAPSHOT,
                        payload,
                        verified.nonce.orEmpty()
                    )
                } else {
                    SyncProtocol.encode(
                        token,
                        SyncProtocol.CMD_SYNC_SNAPSHOT,
                        SyncSnapshots.encodePayload(local)
                    )
                }
                writer.write(response)
                writer.newLine()
                writer.flush()
            }
            if (incoming == null && message.command == SyncProtocol.CMD_SYNC_SNAPSHOT) {
                // Une réponse reçue par le serveur n'a rien à fusionner ici.
                Log.d("SyncService", "Instantané ignoré")
            }
        } catch (e: Exception) {
            Log.e("SyncService", "Sync error", e)
        }
    }

    private fun registerService(port: Int) {
        val serviceInfo = NsdServiceInfo().apply {
            serviceName = this@SyncService.serviceName
            serviceType = this@SyncService.serviceType
            setPort(port)
        }
        nsdManager.registerService(serviceInfo, NsdManager.PROTOCOL_DNS_SD, registrationListener)
    }

    fun sendCommand(targetIp: String, targetPort: Int, command: String, data: String = "") {
        // Incognito : aucune synchronisation.
        if (prefs.incognito) return
        val token = prefs.syncToken
        if (!SyncProtocol.isValidToken(token)) return
        thread {
            try {
                val frame = SyncProtocol.encodeAuthenticated(token, command, data)
                val socket = Socket(targetIp, targetPort)
                val writer = PrintWriter(
                    OutputStreamWriter(socket.outputStream, Charsets.UTF_8), true
                )
                writer.println(frame.raw)
                socket.close()
            } catch (e: Exception) {
                Log.e("SyncService", "Send error", e)
            }
        }
    }

    fun stop() {
        try {
            nsdManager.unregisterService(registrationListener)
            serverSocket?.close()
        } catch (e: Exception) {}
    }
}
