package com.harputoglu.orhun.cast

import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CastProtocolTest {

    @Test
    fun encodeDecodeRoundTripWithUnicode() {
        val original = CastProtocol.CastMessage(
            sourceId = "sender-0",
            destinationId = "receiver-0",
            namespace = CastProtocol.NS_RECEIVER,
            payloadUtf8 = """{"type":"LOAD","title":"Vidéo d’été — 日本語 🎬"}"""
        )
        val decoded = CastProtocol.decodeMessage(CastProtocol.encodeMessage(original))
        assertEquals(original, decoded)
    }

    @Test
    fun frameUsesBigEndianLengthPrefix() {
        val message = CastProtocol.CastMessage(
            "sender-0", "receiver-0", CastProtocol.NS_CONNECTION, CastProtocol.connectPayload()
        )
        val body = CastProtocol.encodeMessage(message)
        val frame = CastProtocol.encodeFrame(message)
        assertEquals(body.size + 4, frame.size)
        assertEquals((body.size ushr 24).toByte(), frame[0])
        assertEquals((body.size ushr 16).toByte(), frame[1])
        assertEquals((body.size ushr 8).toByte(), frame[2])
        assertEquals(body.size.toByte(), frame[3])
        assertArrayEquals(body, frame.copyOfRange(4, frame.size))
        assertEquals(message, CastProtocol.decodeFrame(frame))
    }

    @Test
    fun decodeRejectsMalformedFrames() {
        assertNull(CastProtocol.decodeFrame(byteArrayOf(0, 0)))
        val message = CastProtocol.CastMessage(
            "sender-0", "receiver-0", CastProtocol.NS_CONNECTION, "{}"
        )
        val frame = CastProtocol.encodeFrame(message)
        assertNull(CastProtocol.decodeFrame(frame.copyOf(frame.size - 1)))
        assertNull(CastProtocol.decodeFrame(byteArrayOf(0, 0, 0, 0)))
        assertNull(CastProtocol.decodeMessage(byteArrayOf(0x12, 0x05, 0x61)))
    }

    @Test
    fun loadPayloadMatchesDefaultMediaReceiverFormat() {
        val payload = JSONObject(CastProtocol.loadPayload(
            requestId = 2,
            sessionId = "session-1",
            contentId = "http://192.168.1.10:8080/media/abc",
            contentType = "video/mp4",
            title = "Film",
            kind = CastMediaKind.VIDEO
        ))
        assertEquals("LOAD", payload.getString("type"))
        assertEquals(2, payload.getInt("requestId"))
        assertEquals("session-1", payload.getString("sessionId"))
        val media = payload.getJSONObject("media")
        assertEquals("http://192.168.1.10:8080/media/abc", media.getString("contentId"))
        assertEquals("http://192.168.1.10:8080/media/abc", media.getString("contentUrl"))
        assertEquals("video/mp4", media.getString("contentType"))
        assertEquals("BUFFERED", media.getString("streamType"))
        val metadata = media.getJSONObject("metadata")
        assertEquals(0, metadata.getInt("metadataType"))
        assertEquals("Film", metadata.getString("title"))
        assertTrue(payload.getBoolean("autoplay"))

        val audio = JSONObject(CastProtocol.loadPayload(1, "s", "http://h/a.mp3", "audio/mpeg", "Chanson", CastMediaKind.AUDIO))
        assertEquals(3, audio.getJSONObject("media").getJSONObject("metadata").getInt("metadataType"))
        val image = JSONObject(CastProtocol.loadPayload(1, "s", "http://h/a.jpg", "image/jpeg", "Photo", CastMediaKind.IMAGE))
        assertEquals(4, image.getJSONObject("media").getJSONObject("metadata").getInt("metadataType"))
    }

    @Test
    fun queueLoadPayloadListsItemsInOrder() {
        val items = listOf(
            CastProtocol.QueuedMedia("http://h/1.mp4", "video/mp4", "Un", CastMediaKind.VIDEO),
            CastProtocol.QueuedMedia("http://h/2.mp3", "audio/mpeg", "Deux", CastMediaKind.AUDIO),
            CastProtocol.QueuedMedia("http://h/3.jpg", "image/jpeg", "Trois", CastMediaKind.IMAGE)
        )
        val payload = JSONObject(CastProtocol.queueLoadPayload(2, "session-1", items))
        assertEquals("QUEUE_LOAD", payload.getString("type"))
        assertEquals(2, payload.getInt("requestId"))
        assertEquals("session-1", payload.getString("sessionId"))
        assertEquals(0, payload.getInt("startIndex"))
        assertEquals("REPEAT_OFF", payload.getString("repeatMode"))
        assertTrue(payload.getString("id").isNotBlank())
        val array = payload.getJSONArray("items")
        assertEquals(3, array.length())
        for (i in 0 until 3) {
            val item = array.getJSONObject(i)
            assertTrue(item.getBoolean("autoplay"))
            val media = item.getJSONObject("media")
            assertEquals(items[i].contentId, media.getString("contentId"))
            assertEquals(items[i].contentId, media.getString("contentUrl"))
            assertEquals(items[i].contentType, media.getString("contentType"))
            assertEquals("BUFFERED", media.getString("streamType"))
            assertEquals(items[i].kind.metadataType, media.getJSONObject("metadata").getInt("metadataType"))
            assertEquals(items[i].title, media.getJSONObject("metadata").getString("title"))
        }
        val clamped = JSONObject(CastProtocol.queueLoadPayload(2, "s", items, startIndex = 99))
        assertEquals(2, clamped.getInt("startIndex"))
    }

    @Test
    fun stopAndStatusPayloads() {
        val getStatus = JSONObject(CastProtocol.getStatusPayload(1))
        assertEquals("GET_STATUS", getStatus.getString("type"))
        assertEquals(1, getStatus.getInt("requestId"))

        val stop = JSONObject(CastProtocol.stopPayload(2, "s1"))
        assertEquals("STOP", stop.getString("type"))
        assertEquals(2, stop.getInt("requestId"))
        assertEquals("s1", stop.getString("sessionId"))

        val status = """
            {"type":"RECEIVER_STATUS","requestId":7,"status":{"applications":[
              {"appId":"233637DE","sessionId":"yt","transportId":"yt-t"},
              {"appId":"CC1AD845","sessionId":"s1","transportId":"t1"}
            ]}}
        """.trimIndent()
        assertEquals(7, CastProtocol.receiverStatusRequestId(status))
        val apps = CastProtocol.receiverApplications(status)
        assertNotNull(apps)
        assertEquals(2, apps!!.size)
        assertEquals("s1", CastProtocol.parseReceiverApp(status)?.sessionId)

        val empty = """{"type":"RECEIVER_STATUS","requestId":2,"status":{}}"""
        assertEquals(emptyList<CastProtocol.ReceiverApp>(), CastProtocol.receiverApplications(empty))
        assertEquals(2, CastProtocol.receiverStatusRequestId(empty))
        assertNull(CastProtocol.receiverApplications("""{"type":"MEDIA_STATUS"}"""))
        assertNull(CastProtocol.receiverStatusRequestId("""{"type":"MEDIA_STATUS"}"""))
    }

    @Test
    fun launchAndConnectPayloads() {
        val launch = JSONObject(CastProtocol.launchPayload(1))
        assertEquals("LAUNCH", launch.getString("type"))
        assertEquals("CC1AD845", launch.getString("appId"))
        assertEquals(1, launch.getInt("requestId"))
        assertEquals("CONNECT", JSONObject(CastProtocol.connectPayload()).getString("type"))
    }

    @Test
    fun parseReceiverStatusFindsDefaultMediaReceiverOnly() {
        val status = """
            {"type":"RECEIVER_STATUS","requestId":1,"status":{"applications":[
              {"appId":"233637DE","sessionId":"yt","transportId":"yt-t"},
              {"appId":"CC1AD845","sessionId":"s1","transportId":"t1"}
            ]}}
        """.trimIndent()
        val app = CastProtocol.parseReceiverApp(status)
        assertNotNull(app)
        assertEquals("CC1AD845", app!!.appId)
        assertEquals("s1", app.sessionId)
        assertEquals("t1", app.transportId)

        val otherOnly = """{"type":"RECEIVER_STATUS","status":{"applications":[{"appId":"233637DE","sessionId":"yt","transportId":"yt-t"}]}}"""
        assertNull(CastProtocol.parseReceiverApp(otherOnly))
        assertNull(CastProtocol.parseReceiverApp("not json"))
    }

    @Test
    fun parseMediaStatusAndErrors() {
        val loaded = CastProtocol.parseMediaStatus(
            """{"type":"MEDIA_STATUS","requestId":2,"status":[{"playerState":"PLAYING","mediaSessionId":9,"currentTime":42.5}]}"""
        )
        assertNotNull(loaded)
        assertTrue(loaded!!.hasStatus)
        assertEquals("PLAYING", loaded.playerState)
        assertEquals(2, loaded.requestId)
        assertEquals(9, loaded.mediaSessionId)
        assertEquals(42.5, loaded.currentTime, 0.001)

        val empty = CastProtocol.parseMediaStatus("""{"type":"MEDIA_STATUS","status":[]}""")
        assertNotNull(empty)
        assertFalse(empty!!.hasStatus)

        val error = CastProtocol.errorOf("""{"type":"LAUNCH_ERROR","reason":"NOT_FOUND"}""")
        assertTrue(error!!.contains("LAUNCH_ERROR"))
        assertNotNull(CastProtocol.errorOf("""{"type":"QUEUE_LOAD_FAILED","reason":"NOT_SUPPORTED"}"""))
        assertNotNull(CastProtocol.errorOf("""{"type":"INVALID_REQUEST","reason":"INVALID_PARAMS"}"""))
        assertNull(CastProtocol.errorOf("""{"type":"MEDIA_STATUS"}"""))
        assertEquals("PING", CastProtocol.heartbeatType(CastProtocol.pingPayload()))
    }

    @Test
    fun mediaControlPayloadsAndSeekTarget() {
        val pause = JSONObject(CastProtocol.mediaControlPayload(3, 9, "PAUSE"))
        assertEquals("PAUSE", pause.getString("type"))
        assertEquals(3, pause.getInt("requestId"))
        assertEquals(9, pause.getInt("mediaSessionId"))
        assertFalse(pause.has("currentTime"))

        val play = JSONObject(CastProtocol.mediaControlPayload(3, 9, "PLAY"))
        assertEquals("PLAY", play.getString("type"))
        val stop = JSONObject(CastProtocol.mediaControlPayload(3, 9, "STOP"))
        assertEquals("STOP", stop.getString("type"))

        val seek = JSONObject(CastProtocol.mediaControlPayload(3, 9, "SEEK", 72.5))
        assertEquals("SEEK", seek.getString("type"))
        assertEquals(9, seek.getInt("mediaSessionId"))
        assertEquals(72.5, seek.getDouble("currentTime"), 0.001)

        assertEquals(72.5, CastProtocol.seekTarget(42.5, 30), 0.001)
        assertEquals(30.0, CastProtocol.seekTarget(0.0, 30), 0.001)
        assertEquals(0.0, CastProtocol.seekTarget(-5.0, 0), 0.001)
        assertEquals(12.5, CastProtocol.seekBackwardTarget(42.5, 30), 0.001)
        assertEquals(0.0, CastProtocol.seekBackwardTarget(10.0, 30), 0.001)
        assertEquals(0.0, CastProtocol.seekBackwardTarget(0.0, 30), 0.001)
    }
}
