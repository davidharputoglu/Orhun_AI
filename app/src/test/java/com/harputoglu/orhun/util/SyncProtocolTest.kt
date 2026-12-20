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
}
