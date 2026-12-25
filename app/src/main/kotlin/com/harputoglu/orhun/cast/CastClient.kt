package com.harputoglu.orhun.cast

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.net.InetSocketAddress
import java.security.SecureRandom
import java.security.cert.X509Certificate
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

/** Envoi d'un ou de plusieurs médias vers le récepteur Chromecast par défaut (Cast V2, TLS 8009). */
object CastClient {

    data class LoadRequest(
        val contentId: String,
        val contentType: String,
        val title: String,
        val kind: CastMediaKind
    )

    data class Result(
        val ok: Boolean,
        val message: String = "",
        val queueFallback: Boolean = false
    )

    enum class PlaybackAction(val wireType: String) {
        PAUSE("PAUSE"),
        RESUME("PLAY"),
        STOP("STOP"),
        SEEK_FORWARD("SEEK"),
        SEEK_BACKWARD("SEEK")
    }

    fun cast(host: String, port: Int, request: LoadRequest, timeoutMs: Int = 10_000): Result =
        castQueue(host, port, listOf(request), timeoutMs)

    /** Envoie un média seul (LOAD) ou une file de médias (QUEUE_LOAD) au même appareil. */
    fun castQueue(host: String, port: Int, requests: List<LoadRequest>, timeoutMs: Int = 10_000): Result {
        if (requests.isEmpty()) return Result(false, "aucun média choisi")
        if (host.isBlank() || port !in 1..65535) return Result(false, "adresse Cast invalide")
        var socket: SSLSocket? = null
        try {
            val context = SSLContext.getInstance("TLS")
            context.init(null, arrayOf<TrustManager>(trustAllForLocalCast), SecureRandom())
            val created = context.socketFactory.createSocket() as SSLSocket
            socket = created
            created.connect(InetSocketAddress(host, port), timeoutMs)
            created.soTimeout = timeoutMs
            created.startHandshake()

            val output = DataOutputStream(BufferedOutputStream(created.outputStream))
            val input = DataInputStream(BufferedInputStream(created.inputStream))
            val deadline = System.currentTimeMillis() + timeoutMs

            fun send(destination: String, namespace: String, payload: String) {
                val frame = CastProtocol.encodeFrame(
                    CastProtocol.CastMessage(CastProtocol.SENDER_ID, destination, namespace, payload)
                )
                output.write(frame)
                output.flush()
            }

            send(CastProtocol.RECEIVER_ID, CastProtocol.NS_CONNECTION, CastProtocol.connectPayload())
            send(CastProtocol.RECEIVER_ID, CastProtocol.NS_RECEIVER, CastProtocol.launchPayload(1))

            var app: CastProtocol.ReceiverApp? = null
            while (app == null && System.currentTimeMillis() < deadline) {
                val message = readMessage(input) ?: return Result(false, "connexion Cast fermée")
                if (message.namespace == CastProtocol.NS_HEARTBEAT) {
                    if (CastProtocol.heartbeatType(message.payloadUtf8) == "PING") {
                        send(message.sourceId, CastProtocol.NS_HEARTBEAT, CastProtocol.pongPayload())
                    }
                    continue
                }
                CastProtocol.errorOf(message.payloadUtf8)?.let { return Result(false, it) }
                if (message.namespace == CastProtocol.NS_RECEIVER) {
                    app = CastProtocol.parseReceiverApp(message.payloadUtf8)
                }
            }
            if (app == null) return Result(false, "délai dépassé (lancement du récepteur)")

            send(app.transportId, CastProtocol.NS_CONNECTION, CastProtocol.connectPayload())
            var queueMode = requests.size > 1
            var queueFallback = false
            var loadRequestId = 2

            fun sendCurrentLoad() {
                val first = requests.first()
                val payload = if (queueMode) {
                    CastProtocol.queueLoadPayload(
                        requestId = loadRequestId,
                        sessionId = app.sessionId,
                        items = requests.map {
                            CastProtocol.QueuedMedia(it.contentId, it.contentType, it.title, it.kind)
                        }
                    )
                } else {
                    CastProtocol.loadPayload(
                        requestId = loadRequestId,
                        sessionId = app.sessionId,
                        contentId = first.contentId,
                        contentType = first.contentType,
                        title = first.title,
                        kind = first.kind
                    )
                }
                send(app.transportId, CastProtocol.NS_MEDIA, payload)
            }

            sendCurrentLoad()
            var loaded = false
            loadLoop@ while (!loaded) {
                val attemptDeadline = System.currentTimeMillis() + timeoutMs
                while (!loaded && System.currentTimeMillis() < attemptDeadline) {
                    val message = readMessage(input) ?: return Result(false, "connexion Cast fermée")
                    if (message.namespace == CastProtocol.NS_HEARTBEAT) {
                        if (CastProtocol.heartbeatType(message.payloadUtf8) == "PING") {
                            send(message.sourceId, CastProtocol.NS_HEARTBEAT, CastProtocol.pongPayload())
                        }
                        continue
                    }
                    val error = CastProtocol.errorOf(message.payloadUtf8)
                    if (error != null) {
                        if (queueMode) {
                            // Le récepteur refuse QUEUE_LOAD : repli sur LOAD pour le premier média.
                            queueMode = false
                            queueFallback = true
                            loadRequestId = 3
                            sendCurrentLoad()
                            continue@loadLoop
                        }
                        return Result(false, error)
                    }
                    if (message.namespace == CastProtocol.NS_MEDIA) {
                        val status = CastProtocol.parseMediaStatus(message.payloadUtf8)
                        if (status != null && status.hasStatus) loaded = true
                    }
                }
                if (loaded) break
                if (queueMode) {
                    // Pas de réponse à QUEUE_LOAD : nouvel essai en LOAD simple pour le premier média.
                    queueMode = false
                    queueFallback = true
                    loadRequestId = 3
                    sendCurrentLoad()
                    continue@loadLoop
                }
                return Result(false, "délai dépassé (chargement du média)")
            }
            return if (queueFallback) {
                Result(true, "file refusée : seul le premier média est envoyé", queueFallback = true)
            } else {
                Result(true)
            }
        } catch (e: Exception) {
            return Result(false, e.message ?: "erreur réseau Cast")
        } finally {
            runCatching { socket?.close() }
        }
    }

    /**
     * Envoie une commande de lecture au récepteur en cours : PAUSE, PLAY, STOP ou SEEK.
     * Récupère la session média courante avec GET_STATUS avant d'envoyer la commande.
     */
    fun control(
        host: String,
        port: Int,
        action: PlaybackAction,
        seekSeconds: Int = 30,
        timeoutMs: Int = 8_000
    ): Result {
        if (host.isBlank() || port !in 1..65535) return Result(false, "adresse Cast invalide")
        var socket: SSLSocket? = null
        try {
            val context = SSLContext.getInstance("TLS")
            context.init(null, arrayOf<TrustManager>(trustAllForLocalCast), SecureRandom())
            val created = context.socketFactory.createSocket() as SSLSocket
            socket = created
            created.connect(InetSocketAddress(host, port), timeoutMs)
            created.soTimeout = timeoutMs
            created.startHandshake()

            val output = DataOutputStream(BufferedOutputStream(created.outputStream))
            val input = DataInputStream(BufferedInputStream(created.inputStream))
            val deadline = System.currentTimeMillis() + timeoutMs

            fun send(destination: String, namespace: String, payload: String) {
                val frame = CastProtocol.encodeFrame(
                    CastProtocol.CastMessage(CastProtocol.SENDER_ID, destination, namespace, payload)
                )
                output.write(frame)
                output.flush()
            }

            fun handleHeartbeat(message: CastProtocol.CastMessage): Boolean {
                if (message.namespace != CastProtocol.NS_HEARTBEAT) return false
                if (CastProtocol.heartbeatType(message.payloadUtf8) == "PING") {
                    send(message.sourceId, CastProtocol.NS_HEARTBEAT, CastProtocol.pongPayload())
                }
                return true
            }

            send(CastProtocol.RECEIVER_ID, CastProtocol.NS_CONNECTION, CastProtocol.connectPayload())
            send(CastProtocol.RECEIVER_ID, CastProtocol.NS_RECEIVER, CastProtocol.getStatusPayload(1))

            var app: CastProtocol.ReceiverApp? = null
            while (app == null && System.currentTimeMillis() < deadline) {
                val message = readMessage(input) ?: return Result(false, "connexion Cast fermée")
                if (handleHeartbeat(message)) continue
                CastProtocol.errorOf(message.payloadUtf8)?.let { return Result(false, it) }
                if (message.namespace == CastProtocol.NS_RECEIVER &&
                    CastProtocol.receiverStatusRequestId(message.payloadUtf8) == 1
                ) {
                    app = CastProtocol.parseReceiverApp(message.payloadUtf8)
                    if (app == null) return Result(false, "aucune diffusion Cast active")
                }
            }
            if (app == null) return Result(false, "délai dépassé (état du récepteur)")

            send(app.transportId, CastProtocol.NS_CONNECTION, CastProtocol.connectPayload())
            send(app.transportId, CastProtocol.NS_MEDIA, CastProtocol.getStatusPayload(2))

            var media: CastProtocol.MediaStatus? = null
            while (media == null && System.currentTimeMillis() < deadline) {
                val message = readMessage(input) ?: return Result(false, "connexion Cast fermée")
                if (handleHeartbeat(message)) continue
                CastProtocol.errorOf(message.payloadUtf8)?.let { return Result(false, it) }
                if (message.namespace == CastProtocol.NS_MEDIA) {
                    val status = CastProtocol.parseMediaStatus(message.payloadUtf8)
                    if (status != null && status.requestId == 2) {
                        if (!status.hasStatus || status.mediaSessionId < 0) {
                            return Result(false, "aucune lecture active")
                        }
                        media = status
                    }
                }
            }
            if (media == null) return Result(false, "délai dépassé (état de lecture)")

            val requestId = 3
            val seekTarget = when (action) {
                PlaybackAction.SEEK_FORWARD -> CastProtocol.seekTarget(media.currentTime, seekSeconds)
                PlaybackAction.SEEK_BACKWARD -> CastProtocol.seekBackwardTarget(media.currentTime, seekSeconds)
                else -> null
            }
            send(
                app.transportId,
                CastProtocol.NS_MEDIA,
                CastProtocol.mediaControlPayload(requestId, media.mediaSessionId, action.wireType, seekTarget)
            )

            while (System.currentTimeMillis() < deadline) {
                val message = readMessage(input) ?: return Result(false, "connexion Cast fermée")
                if (handleHeartbeat(message)) continue
                CastProtocol.errorOf(message.payloadUtf8)?.let { return Result(false, it) }
                if (message.namespace == CastProtocol.NS_MEDIA) {
                    val status = CastProtocol.parseMediaStatus(message.payloadUtf8)
                    if (status != null && status.requestId == requestId) {
                        return Result(true, status.playerState)
                    }
                }
            }
            return Result(false, "délai dépassé (commande de lecture)")
        } catch (e: Exception) {
            return Result(false, e.message ?: "erreur réseau Cast")
        } finally {
            runCatching { socket?.close() }
        }
    }

    /**
     * Stoppe la session Cast en cours sur l'appareil (Default Media Receiver).
     * Envoie GET_STATUS puis un message receiver STOP pour la session trouvée.
     */
    fun stop(host: String, port: Int, timeoutMs: Int = 10_000): Result {
        if (host.isBlank() || port !in 1..65535) return Result(false, "adresse Cast invalide")
        var socket: SSLSocket? = null
        try {
            val context = SSLContext.getInstance("TLS")
            context.init(null, arrayOf<TrustManager>(trustAllForLocalCast), SecureRandom())
            val created = context.socketFactory.createSocket() as SSLSocket
            socket = created
            created.connect(InetSocketAddress(host, port), timeoutMs)
            created.soTimeout = timeoutMs
            created.startHandshake()

            val output = DataOutputStream(BufferedOutputStream(created.outputStream))
            val input = DataInputStream(BufferedInputStream(created.inputStream))
            val deadline = System.currentTimeMillis() + timeoutMs

            fun send(destination: String, namespace: String, payload: String) {
                val frame = CastProtocol.encodeFrame(
                    CastProtocol.CastMessage(CastProtocol.SENDER_ID, destination, namespace, payload)
                )
                output.write(frame)
                output.flush()
            }

            fun handleHeartbeat(message: CastProtocol.CastMessage): Boolean {
                if (message.namespace != CastProtocol.NS_HEARTBEAT) return false
                if (CastProtocol.heartbeatType(message.payloadUtf8) == "PING") {
                    send(message.sourceId, CastProtocol.NS_HEARTBEAT, CastProtocol.pongPayload())
                }
                return true
            }

            send(CastProtocol.RECEIVER_ID, CastProtocol.NS_CONNECTION, CastProtocol.connectPayload())
            send(CastProtocol.RECEIVER_ID, CastProtocol.NS_RECEIVER, CastProtocol.getStatusPayload(1))

            var apps: List<CastProtocol.ReceiverApp>? = null
            while (apps == null && System.currentTimeMillis() < deadline) {
                val message = readMessage(input) ?: return Result(false, "connexion Cast fermée")
                if (handleHeartbeat(message)) continue
                CastProtocol.errorOf(message.payloadUtf8)?.let { return Result(false, it) }
                if (message.namespace == CastProtocol.NS_RECEIVER &&
                    CastProtocol.receiverStatusRequestId(message.payloadUtf8) == 1
                ) {
                    apps = CastProtocol.receiverApplications(message.payloadUtf8)
                }
            }
            if (apps == null) return Result(false, "délai dépassé (état du récepteur)")
            val session = apps.firstOrNull { it.appId == CastProtocol.DEFAULT_MEDIA_RECEIVER }
                ?: return Result(true, "aucune session Cast active")

            send(
                CastProtocol.RECEIVER_ID,
                CastProtocol.NS_RECEIVER,
                CastProtocol.stopPayload(2, session.sessionId)
            )
            while (System.currentTimeMillis() < deadline) {
                val message = readMessage(input) ?: return Result(false, "connexion Cast fermée")
                if (handleHeartbeat(message)) continue
                CastProtocol.errorOf(message.payloadUtf8)?.let { return Result(false, it) }
                if (message.namespace == CastProtocol.NS_RECEIVER) {
                    val statusApps = CastProtocol.receiverApplications(message.payloadUtf8)
                    if (statusApps != null) {
                        if (statusApps.none { it.sessionId == session.sessionId }) return Result(true)
                        if (CastProtocol.receiverStatusRequestId(message.payloadUtf8) == 2) return Result(true)
                    }
                }
            }
            return Result(false, "délai dépassé (arrêt Cast)")
        } catch (e: Exception) {
            return Result(false, e.message ?: "erreur réseau Cast")
        } finally {
            runCatching { socket?.close() }
        }
    }

    private fun readMessage(input: DataInputStream): CastProtocol.CastMessage? {
        return try {
            val length = input.readInt()
            if (length <= 0 || length > CastProtocol.MAX_MESSAGE_BYTES) return null
            val body = ByteArray(length)
            input.readFully(body)
            CastProtocol.decodeMessage(body)
        } catch (e: EOFException) {
            null
        } catch (e: Exception) {
            null
        }
    }

    // Chromecast utilise un certificat auto-signé sur le réseau local ; aucun tiers de confiance
    // public ne peut le valider. Le jeton de session Cast n'est pas utilisé ici.
    private val trustAllForLocalCast = object : X509TrustManager {
        override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
        override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
        override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
    }
}
