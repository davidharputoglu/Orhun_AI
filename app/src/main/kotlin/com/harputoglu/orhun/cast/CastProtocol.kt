package com.harputoglu.orhun.cast

import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.UUID

/**
 * Protocole Cast V2 minimal, sans Google Play Services ni SDK propriétaire.
 * Une trame TLS contient : longueur sur 4 octets (big-endian), puis un message
 * protobuf `CastMessage` (champs 1 à 6).
 */
object CastProtocol {
    const val DEFAULT_MEDIA_RECEIVER = "CC1AD845"
    const val NS_CONNECTION = "urn:x-cast:com.google.cast.tp.connection"
    const val NS_HEARTBEAT = "urn:x-cast:com.google.cast.tp.heartbeat"
    const val NS_RECEIVER = "urn:x-cast:com.google.cast.receiver"
    const val NS_MEDIA = "urn:x-cast:com.google.cast.media"
    const val SENDER_ID = "sender-0"
    const val RECEIVER_ID = "receiver-0"
    const val MAX_MESSAGE_BYTES = 1 shl 20

    data class CastMessage(
        val sourceId: String,
        val destinationId: String,
        val namespace: String,
        val payloadUtf8: String
    )

    data class ReceiverApp(
        val appId: String,
        val sessionId: String,
        val transportId: String
    )

    data class MediaStatus(
        val requestId: Int,
        val playerState: String,
        val hasStatus: Boolean,
        val mediaSessionId: Int = -1,
        val currentTime: Double = 0.0
    )

    data class QueuedMedia(
        val contentId: String,
        val contentType: String,
        val title: String,
        val kind: CastMediaKind
    )

    fun encodeMessage(message: CastMessage): ByteArray {
        val out = ByteArrayOutputStream()
        writeVarint(out, (1 shl 3) or 0) // protocol_version = CASTV2_1_0 (0)
        writeVarint(out, 0)
        writeString(out, 2, message.sourceId)
        writeString(out, 3, message.destinationId)
        writeString(out, 4, message.namespace)
        writeVarint(out, (5 shl 3) or 0) // payload_type = STRING (0)
        writeVarint(out, 0)
        writeString(out, 6, message.payloadUtf8)
        return out.toByteArray()
    }

    fun decodeMessage(bytes: ByteArray): CastMessage? {
        var pos = 0
        var protocolVersion: Int? = null
        var payloadType = 0
        var source = ""
        var destination = ""
        var namespace = ""
        var payload = ""
        while (pos < bytes.size) {
            val tag = readVarint(bytes, pos) ?: return null
            pos = tag.second
            val fieldNumber = tag.first ushr 3
            val wire = tag.first and 7
            when (wire) {
                0 -> {
                    val value = readVarint(bytes, pos) ?: return null
                    pos = value.second
                    when (fieldNumber) {
                        1 -> protocolVersion = value.first
                        5 -> payloadType = value.first
                    }
                }
                1 -> {
                    if (pos + 8 > bytes.size) return null
                    pos += 8
                }
                2 -> {
                    val len = readVarint(bytes, pos) ?: return null
                    pos = len.second
                    val size = len.first
                    if (size < 0 || pos + size > bytes.size) return null
                    val text = String(bytes, pos, size, Charsets.UTF_8)
                    pos += size
                    when (fieldNumber) {
                        2 -> source = text
                        3 -> destination = text
                        4 -> namespace = text
                        6 -> payload = text
                    }
                }
                5 -> {
                    if (pos + 4 > bytes.size) return null
                    pos += 4
                }
                else -> return null
            }
        }
        if (protocolVersion != 0 || payloadType != 0) return null
        if (source.isEmpty() || destination.isEmpty() || namespace.isEmpty()) return null
        return CastMessage(source, destination, namespace, payload)
    }

    fun encodeFrame(message: CastMessage): ByteArray {
        val body = encodeMessage(message)
        val out = ByteArray(4 + body.size)
        out[0] = (body.size ushr 24).toByte()
        out[1] = (body.size ushr 16).toByte()
        out[2] = (body.size ushr 8).toByte()
        out[3] = body.size.toByte()
        body.copyInto(out, 4)
        return out
    }

    fun decodeFrame(bytes: ByteArray): CastMessage? {
        if (bytes.size < 4) return null
        val length = ((bytes[0].toInt() and 0xFF) shl 24) or
            ((bytes[1].toInt() and 0xFF) shl 16) or
            ((bytes[2].toInt() and 0xFF) shl 8) or
            (bytes[3].toInt() and 0xFF)
        if (length <= 0 || length > MAX_MESSAGE_BYTES || bytes.size != 4 + length) return null
        return decodeMessage(bytes.copyOfRange(4, bytes.size))
    }

    fun connectPayload(): String =
        JSONObject().put("type", "CONNECT").put("origin", JSONObject()).toString()

    fun getStatusPayload(requestId: Int): String =
        JSONObject().put("type", "GET_STATUS").put("requestId", requestId).toString()

    fun closePayload(): String = JSONObject().put("type", "CLOSE").toString()

    fun pingPayload(): String = JSONObject().put("type", "PING").toString()

    fun pongPayload(): String = JSONObject().put("type", "PONG").toString()

    fun launchPayload(requestId: Int): String =
        JSONObject()
            .put("type", "LAUNCH")
            .put("appId", DEFAULT_MEDIA_RECEIVER)
            .put("requestId", requestId)
            .toString()

    fun stopPayload(requestId: Int, sessionId: String): String =
        JSONObject()
            .put("type", "STOP")
            .put("requestId", requestId)
            .put("sessionId", sessionId)
            .toString()

    private fun mediaJson(contentId: String, contentType: String, title: String, kind: CastMediaKind): JSONObject =
        JSONObject()
            .put("contentId", contentId)
            .put("contentUrl", contentId)
            .put("contentType", contentType)
            .put("streamType", "BUFFERED")
            .put(
                "metadata",
                JSONObject()
                    .put("metadataType", kind.metadataType)
                    .put("title", title)
            )

    fun loadPayload(
        requestId: Int,
        sessionId: String,
        contentId: String,
        contentType: String,
        title: String,
        kind: CastMediaKind,
        autoplay: Boolean = true
    ): String {
        val payload = JSONObject()
            .put("type", "LOAD")
            .put("requestId", requestId)
            .put("sessionId", sessionId)
            .put("media", mediaJson(contentId, contentType, title, kind))
            .put("autoplay", autoplay)
            .put("currentTime", 0)
        return payload.toString()
    }

    /** Charge une file : le récepteur lit les médias l'un après l'autre. */
    fun queueLoadPayload(
        requestId: Int,
        sessionId: String,
        items: List<QueuedMedia>,
        startIndex: Int = 0
    ): String {
        val array = JSONArray()
        items.forEach { item ->
            array.put(
                JSONObject()
                    .put("media", mediaJson(item.contentId, item.contentType, item.title, item.kind))
                    .put("autoplay", true)
                    .put("preloadTime", 20)
            )
        }
        val payload = JSONObject()
            .put("type", "QUEUE_LOAD")
            .put("requestId", requestId)
            .put("sessionId", sessionId)
            .put("id", UUID.randomUUID().toString())
            .put("items", array)
            .put("startIndex", startIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0)))
            .put("repeatMode", "REPEAT_OFF")
            .put("currentTime", 0)
        return payload.toString()
    }

    fun parseReceiverApp(payload: String): ReceiverApp? =
        receiverApplications(payload)?.firstOrNull {
            it.appId == DEFAULT_MEDIA_RECEIVER && it.sessionId.isNotEmpty() && it.transportId.isNotEmpty()
        }

    /** Liste des applications en cours sur le récepteur, ou null si la charge n'est pas un RECEIVER_STATUS. */
    fun receiverApplications(payload: String): List<ReceiverApp>? = runCatching {
        val root = JSONObject(payload)
        if (root.optString("type") != "RECEIVER_STATUS") return@runCatching null
        val apps = root.optJSONObject("status")?.optJSONArray("applications")
            ?: return@runCatching emptyList()
        val result = mutableListOf<ReceiverApp>()
        for (i in 0 until apps.length()) {
            val app = apps.optJSONObject(i) ?: continue
            val appId = app.optString("appId")
            val sessionId = app.optString("sessionId")
            val transportId = app.optString("transportId")
            if (appId.isNotEmpty() && sessionId.isNotEmpty() && transportId.isNotEmpty()) {
                result += ReceiverApp(appId, sessionId, transportId)
            }
        }
        result
    }.getOrNull()

    fun receiverStatusRequestId(payload: String): Int? = runCatching {
        val root = JSONObject(payload)
        if (root.optString("type") != "RECEIVER_STATUS") return@runCatching null
        root.optInt("requestId", -1).takeIf { it >= 0 }
    }.getOrNull()

    fun parseMediaStatus(payload: String): MediaStatus? = runCatching {
        val root = JSONObject(payload)
        if (root.optString("type") != "MEDIA_STATUS") return@runCatching null
        val requestId = root.optInt("requestId", -1)
        val status = root.optJSONArray("status")
        if (status == null || status.length() == 0) {
            return@runCatching MediaStatus(requestId, "", hasStatus = false)
        }
        val first = status.optJSONObject(0)
        MediaStatus(
            requestId = requestId,
            playerState = first?.optString("playerState").orEmpty(),
            hasStatus = true,
            mediaSessionId = first?.optInt("mediaSessionId", -1) ?: -1,
            currentTime = first?.optDouble("currentTime", 0.0) ?: 0.0
        )
    }.getOrNull()

    fun mediaControlPayload(
        requestId: Int,
        mediaSessionId: Int,
        type: String,
        currentTime: Double? = null
    ): String {
        val payload = JSONObject()
            .put("type", type)
            .put("requestId", requestId)
            .put("mediaSessionId", mediaSessionId)
        if (currentTime != null) payload.put("currentTime", currentTime)
        return payload.toString()
    }

    /** Position cible pour une avance de N secondes, sans descendre sous zéro. */
    fun seekTarget(currentTime: Double, offsetSeconds: Int): Double =
        (currentTime.coerceAtLeast(0.0) + offsetSeconds.coerceAtLeast(0)).coerceAtLeast(0.0)

    /** Position cible pour un retour de N secondes, sans descendre sous zéro. */
    fun seekBackwardTarget(currentTime: Double, offsetSeconds: Int): Double =
        (currentTime.coerceAtLeast(0.0) - offsetSeconds.coerceAtLeast(0)).coerceAtLeast(0.0)

    fun heartbeatType(payload: String): String? = runCatching {
        JSONObject(payload).optString("type").takeIf { it.isNotEmpty() }
    }.getOrNull()

    /** Message d'erreur lisible, ou null si la charge utile n'est pas une erreur Cast. */
    fun errorOf(payload: String): String? = runCatching {
        val root = JSONObject(payload)
        val type = root.optString("type")
        val isError = type.contains("ERROR") || type.endsWith("_FAILED") ||
            type in setOf("INVALID_REQUEST", "INVALID_PARAMS", "INVALID_PLAYER_STATE", "INVALID_SESSION_ID")
        if (isError) {
            val reason = root.optString("reason")
            val detail = root.optString("detailedErrorCode")
            listOf(type, reason, detail).filter { it.isNotBlank() }.joinToString(" : ")
        } else null
    }.getOrNull()

    private fun writeString(out: ByteArrayOutputStream, field: Int, value: String) {
        val bytes = value.toByteArray(Charsets.UTF_8)
        writeVarint(out, (field shl 3) or 2)
        writeVarint(out, bytes.size)
        out.write(bytes)
    }

    private fun writeVarint(out: ByteArrayOutputStream, value: Int) {
        var v = value
        while (true) {
            if ((v and 0x7F.inv()) == 0) {
                out.write(v)
                return
            }
            out.write((v and 0x7F) or 0x80)
            v = v ushr 7
        }
    }

    private fun readVarint(bytes: ByteArray, start: Int): Pair<Int, Int>? {
        var result = 0
        var shift = 0
        var pos = start
        while (pos < bytes.size && shift < 35) {
            val b = bytes[pos++].toInt() and 0xFF
            result = result or ((b and 0x7F) shl shift)
            if ((b and 0x80) == 0) return result to pos
            shift += 7
        }
        return null
    }
}
