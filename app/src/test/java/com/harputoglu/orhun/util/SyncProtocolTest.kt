package com.harputoglu.orhun.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncProtocolTest {

    @Test
    fun encodeThenDecodeRoundTrips() {
        val token = "ABCDE23456"
        val raw = SyncProtocol.encode(token, "play_media", "https://a.b/v|Titre|thumb")
        val msg = SyncProtocol.decode(raw)
        assertNotNull(msg)
        assertEquals("PLAY_MEDIA", msg!!.command)
        assertEquals("https://a.b/v|Titre|thumb", msg.data)
        assertEquals(token, SyncProtocol.tokenOf(raw))
    }

    @Test
    fun rejectsWrongVersionMissingTokenOrUnknownCommand() {
        assertNull(SyncProtocol.decode("ORHUN2|TOKEN123|VOLUME_UP|"))
        assertNull(SyncProtocol.decode("ORHUN1||VOLUME_UP|"))
        assertNull(SyncProtocol.decode("ORHUN1|TOKEN123|DELETE_EVERYTHING|"))
        assertNull(SyncProtocol.decode("n'importe quoi"))
        assertNull(SyncProtocol.decode("ORHUN1|TOKEN123"))
        assertNull(SyncProtocol.decode("ORHUN1|" + "A".repeat(200) + "|VOLUME_UP|"))
    }

    @Test
    fun tokenComparisonIsExact() {
        val token = SyncProtocol.generateToken()
        assertEquals(10, token.length)
        assertTrue(SyncProtocol.tokenMatches(token, token))
        assertFalse(SyncProtocol.tokenMatches(token, token.dropLast(1)))
        assertFalse(SyncProtocol.tokenMatches("", ""))
        assertNotEquals(token, SyncProtocol.generateToken())
    }

    @Test
    fun syncCommandsAreAcceptedAndRecognized() {
        val token = "ABCDE23456"
        listOf(
            SyncProtocol.CMD_SYNC_EXCHANGE,
            SyncProtocol.CMD_SYNC_PULL,
            SyncProtocol.CMD_SYNC_PUSH,
            SyncProtocol.CMD_SYNC_SNAPSHOT
        ).forEach { command ->
            val raw = SyncProtocol.encode(token, command, "AQID")
            val msg = SyncProtocol.decode(raw)
            assertNotNull(msg)
            assertEquals(command, msg!!.command)
            assertEquals("AQID", msg.data)
            assertTrue(SyncProtocol.isSyncCommand(msg.command))
        }
        assertNull(SyncProtocol.decode("ORHUN1|$token|SYNC_UNKNOWN|AQID"))
        assertFalse(SyncProtocol.isSyncCommand("VOLUME_UP"))
    }

    @Test
    fun syncSnapshotPayloadRoundTripsThroughGzipBase64() {
        val snapshot = SyncSnapshot(
            device = "TestPhone",
            profileName = "Moi",
            profileKind = "main",
            settings = mapOf("ui_language" to "fr", "ai_name" to "Orhun"),
            notes = listOf(
                SyncNote(
                    title = "Note test", content = "Contenu", timestamp = 100L, updatedAt = 200L,
                    category = "Général", tags = "a,b", isPinned = true, isArchived = false,
                    deletedAt = null, hasInk = false
                )
            ),
            documents = listOf(SyncDocument("Doc", "Texte", "blank", 300L, 400L)),
            chats = listOf(SyncChat("user", "Bonjour", 500L, true)),
            commands = listOf(SyncCommand("salut", "notify:Bonjour", "general", true, 600L)),
            scenarios = listOf(SyncScenario("matin", "time", "08:00", "notify", "Debout", true, 700L)),
            styleSamples = listOf(SyncStyleSample("Un texte assez long", "manual", 800L))
        )
        val payload = SyncSnapshots.encodePayload(snapshot)
        assertFalse(payload.contains('|'))
        val decoded = SyncSnapshots.decodePayload(payload)
        assertNotNull(decoded)
        assertEquals("TestPhone", decoded!!.device)
        assertEquals("Moi", decoded.profileName)
        assertEquals("main", decoded.profileKind)
        assertEquals("fr", decoded.settings["ui_language"])
        assertEquals(1, decoded.notes.size)
        assertEquals("Note test", decoded.notes.first().title)
        assertEquals(true, decoded.notes.first().isPinned)
        assertNull(decoded.notes.first().deletedAt)
        assertEquals(1, decoded.documents.size)
        assertEquals("Doc", decoded.documents.first().title)
        assertEquals(1, decoded.chats.size)
        assertEquals("Bonjour", decoded.chats.first().message)
        assertEquals(1, decoded.commands.size)
        assertEquals("notify:Bonjour", decoded.commands.first().action)
        assertEquals(1, decoded.scenarios.size)
        assertEquals("08:00", decoded.scenarios.first().conditionValue)
        assertEquals(1, decoded.styleSamples.size)
        assertEquals(7, decoded.totalItems)
    }

    @Test
    fun invalidSnapshotPayloadIsRejected() {
        assertNull(SyncSnapshots.decodePayload("pas du base64"))
        assertNull(SyncSnapshots.decodePayload(""))
        // Base64 valide mais JSON invalide après décompression.
        val bad = java.io.ByteArrayOutputStream().also { out ->
            java.util.zip.GZIPOutputStream(out).use { it.write("not json".toByteArray()) }
        }.toByteArray()
        assertNull(SyncSnapshots.decodePayload(java.util.Base64.getEncoder().encodeToString(bad)))
    }

    @Test
    fun snapshotJsonRejectsUnknownVersion() {
        assertNull(SyncSnapshots.fromJson("{\"version\":99}"))
        assertNull(SyncSnapshots.fromJson("n'importe quoi"))
    }
}
