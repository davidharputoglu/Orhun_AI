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
        assertEquals(20, token.length)
        assertTrue(token.matches(Regex("[A-HJ-NP-Z2-9]{20}")))
        assertTrue(SyncProtocol.tokenMatches(token, token))
        assertFalse(SyncProtocol.tokenMatches(token, token.dropLast(1)))
        assertFalse(SyncProtocol.tokenMatches(token, token + "A"))
        assertFalse(SyncProtocol.tokenMatches("", ""))
        assertFalse(SyncProtocol.tokenMatches("   ", "   "))
        assertFalse(SyncProtocol.tokenMatches("jeton", "autre"))
        assertFalse(SyncProtocol.tokenMatches("A".repeat(65), "A".repeat(65)))
        assertNotEquals(token, SyncProtocol.generateToken())
    }

    @Test
    fun tokenValidationRejectsControlCharactersAndOversizedTokens() {
        assertTrue(SyncProtocol.isValidToken("ABCDE23456"))
        assertTrue(SyncProtocol.isValidToken("jeton avec espaces"))
        assertTrue(SyncProtocol.isValidToken("A".repeat(SyncProtocol.MAX_TOKEN_LENGTH)))
        assertFalse(SyncProtocol.isValidToken(""))
        assertFalse(SyncProtocol.isValidToken("   "))
        assertFalse(SyncProtocol.isValidToken("A\nB"))
        assertFalse(SyncProtocol.isValidToken("A\u0000B"))
        assertFalse(SyncProtocol.isValidToken("A".repeat(SyncProtocol.MAX_TOKEN_LENGTH + 1)))
        assertNull(SyncProtocol.decode("ORHUN1|TOKEN\n123|VOLUME_UP|"))
        assertNull(SyncProtocol.tokenOf("ORHUN1|TOKEN\n123|VOLUME_UP|"))
    }

    @Test
    fun authenticatedRequestHidesTokenAndVerifiesHmac() {
        val token = SyncProtocol.generateToken()
        val frame = SyncProtocol.encodeAuthenticated(token, "PLAY_MEDIA", "https://a.b/v|Titre")
        assertTrue(frame.raw.startsWith("ORHUN1|S2."))
        assertFalse(frame.raw.contains(token))
        assertEquals("ORHUN1", frame.raw.substringBefore('|'))
        val auth = frame.raw.split("|", limit = 4)[1]
        assertTrue(auth.length <= SyncProtocol.MAX_TOKEN_LENGTH)

        val verified = SyncProtocol.verifyFrame(frame.raw, token)
        assertNotNull(verified)
        assertTrue(verified!!.v2)
        assertEquals("PLAY_MEDIA", verified.message.command)
        assertEquals("https://a.b/v|Titre", verified.message.data)
        assertEquals(frame.nonce, verified.nonce)

        assertNull(SyncProtocol.verifyFrame(frame.raw, SyncProtocol.generateToken()))
        assertNull(SyncProtocol.verifyFrame(frame.raw, ""))
        assertNull(SyncProtocol.verifyFrame(frame.raw, token, expectedCommand = SyncProtocol.CMD_SYNC_SNAPSHOT))

        val parts = frame.raw.split("|", limit = 4)
        val tamperedData = parts[0] + "|" + parts[1] + "|" + parts[2] + "|" + parts[3] + "x"
        assertNull(SyncProtocol.verifyFrame(tamperedData, token))
        val tamperedCommand = parts[0] + "|" + parts[1] + "|VOLUME_UP|" + parts[3]
        assertNull(SyncProtocol.verifyFrame(tamperedCommand, token))
        val last = parts[1].last()
        val replaced = if (last == 'A') 'B' else 'A'
        val tamperedAuth = parts[0] + "|" + parts[1].dropLast(1) + replaced + "|" + parts[2] + "|" + parts[3]
        assertNull(SyncProtocol.verifyFrame(tamperedAuth, token))
    }

    @Test
    fun authenticatedFramesUseFreshNonces() {
        val token = SyncProtocol.generateToken()
        val a = SyncProtocol.encodeAuthenticated(token, SyncProtocol.CMD_SYNC_PULL)
        val b = SyncProtocol.encodeAuthenticated(token, SyncProtocol.CMD_SYNC_PULL)
        assertNotEquals(a.nonce, b.nonce)
        assertNotEquals(a.raw, b.raw)
        assertNull(SyncProtocol.verifyFrame(a.raw, token, expectedCommand = "SYNC_UNKNOWN"))
    }

    @Test
    fun authenticatedResponseIsBoundToRequestNonce() {
        val token = SyncProtocol.generateToken()
        val request = SyncProtocol.encodeAuthenticated(token, SyncProtocol.CMD_SYNC_EXCHANGE, "donnees")
        val response = SyncProtocol.encodeResponse(
            token, SyncProtocol.CMD_SYNC_SNAPSHOT, "reponse", request.nonce
        )
        val verified = SyncProtocol.verifyFrame(
            response,
            token,
            role = "response",
            expectedCommand = SyncProtocol.CMD_SYNC_SNAPSHOT,
            requestNonce = request.nonce
        )
        assertNotNull(verified)
        assertTrue(verified!!.v2)
        assertEquals("reponse", verified.message.data)
        assertNull(
            SyncProtocol.verifyFrame(
                response, token, role = "response",
                expectedCommand = SyncProtocol.CMD_SYNC_SNAPSHOT, requestNonce = "autre-nonce"
            )
        )
        assertNull(SyncProtocol.verifyFrame(response, token, role = "request"))
        assertNull(
            SyncProtocol.verifyFrame(
                response, token, role = "response",
                expectedCommand = SyncProtocol.CMD_SYNC_EXCHANGE, requestNonce = request.nonce
            )
        )
        assertNull(
            SyncProtocol.verifyFrame(
                response, SyncProtocol.generateToken(), role = "response",
                expectedCommand = SyncProtocol.CMD_SYNC_SNAPSHOT, requestNonce = request.nonce
            )
        )
    }

    @Test
    fun legacyRawTokenFrameStillAcceptedForCompatibility() {
        val token = "ABCDE23456"
        val legacy = SyncProtocol.encode(token, SyncProtocol.CMD_SYNC_PULL)
        val verified = SyncProtocol.verifyFrame(legacy, token, expectedCommand = SyncProtocol.CMD_SYNC_PULL)
        assertNotNull(verified)
        assertFalse(verified!!.v2)
        assertNull(verified.nonce)
        assertEquals(SyncProtocol.CMD_SYNC_PULL, verified.message.command)
        assertNull(SyncProtocol.verifyFrame(legacy, SyncProtocol.generateToken()))
        assertNull(SyncProtocol.verifyFrame(legacy, token, expectedCommand = SyncProtocol.CMD_SYNC_SNAPSHOT))
    }

    @Test
    fun manualTokenStartingWithS2PrefixStillWorksAsLegacyToken() {
        val token = "S2.mon-jeton-manuel"
        val legacy = SyncProtocol.encode(token, SyncProtocol.CMD_SYNC_PULL)
        val verified = SyncProtocol.verifyFrame(legacy, token)
        assertNotNull(verified)
        assertFalse(verified!!.v2)
        val frame = SyncProtocol.encodeAuthenticated(token, SyncProtocol.CMD_SYNC_PULL)
        val modern = SyncProtocol.verifyFrame(frame.raw, token)
        assertNotNull(modern)
        assertTrue(modern!!.v2)
    }

    @Test
    fun readLineIsBoundedAndHandlesCrlf() {
        val reader = java.io.BufferedReader(java.io.StringReader("premiere\r\nseconde\n"))
        assertEquals("premiere", SyncProtocol.readLine(reader))
        assertEquals("seconde", SyncProtocol.readLine(reader))
        assertNull(SyncProtocol.readLine(reader))
        val empty = java.io.BufferedReader(java.io.StringReader("\n"))
        assertEquals("", SyncProtocol.readLine(empty))
        val tooLong = java.io.BufferedReader(java.io.StringReader("12345\n"))
        assertNull(SyncProtocol.readLine(tooLong, maxChars = 4))
        val exact = java.io.BufferedReader(java.io.StringReader("1234\n"))
        assertEquals("1234", SyncProtocol.readLine(exact, maxChars = 4))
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

    private fun sampleSnapshot() = SyncSnapshot(
        device = "TestPhone",
        profileName = "Moi",
        profileKind = "main",
        settings = mapOf("ui_language" to "fr"),
        notes = listOf(
            SyncNote(
                title = "Note secrète", content = "Contenu confidentiel", timestamp = 100L,
                updatedAt = 200L, category = "Général", tags = "", isPinned = false,
                isArchived = false, deletedAt = null, hasInk = false
            )
        )
    )

    @Test
    fun encryptedSnapshotRoundTripsAndRejectsWrongToken() {
        val snapshot = sampleSnapshot()
        val token = "ABCDE23456"
        val encrypted = SyncSnapshots.encodeEncryptedPayload(snapshot, token)
        assertTrue(encrypted.startsWith(SyncSnapshots.ENCRYPTED_PREFIX))
        assertFalse(encrypted.contains('|'))
        assertFalse(encrypted.contains("Contenu confidentiel"))
        assertNotEquals(SyncSnapshots.encodePayload(snapshot), encrypted)

        val decoded = SyncSnapshots.decodePayload(encrypted, token)
        assertNotNull(decoded)
        assertEquals("TestPhone", decoded!!.device)
        assertEquals("Note secrète", decoded.notes.first().title)
        assertEquals("Contenu confidentiel", decoded.notes.first().content)

        assertNull(SyncSnapshots.decodePayload(encrypted, "autre-jeton"))
        assertNull(SyncSnapshots.decodePayload(encrypted, null))
        assertNull(SyncSnapshots.decodePayload(encrypted, ""))
    }

    @Test
    fun encryptedSnapshotDetectsTampering() {
        val token = "ABCDE23456"
        val encrypted = SyncSnapshots.encodeEncryptedPayload(sampleSnapshot(), token)
        val prefix = SyncSnapshots.ENCRYPTED_PREFIX
        val body = encrypted.removePrefix(prefix)
        val index = body.length / 2
        val replacement = if (body[index] == 'A') 'B' else 'A'
        val tampered = prefix + body.substring(0, index) + replacement + body.substring(index + 1)
        assertNull(SyncSnapshots.decodePayload(tampered, token))
        assertNull(SyncSnapshots.decodePayload(prefix + "%%%", token))
    }

    @Test
    fun legacyPlaintextSnapshotRemainsReadable() {
        val snapshot = sampleSnapshot()
        val plain = SyncSnapshots.encodePayload(snapshot)
        assertFalse(plain.startsWith(SyncSnapshots.ENCRYPTED_PREFIX))
        assertNotNull(SyncSnapshots.decodePayload(plain))
        assertNotNull(SyncSnapshots.decodePayload(plain, "ABCDE23456"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun encryptedSnapshotRequiresValidToken() {
        SyncSnapshots.encodeEncryptedPayload(sampleSnapshot(), "   ")
    }
}
