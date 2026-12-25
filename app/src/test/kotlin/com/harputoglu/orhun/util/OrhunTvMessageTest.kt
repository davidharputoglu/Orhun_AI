package com.harputoglu.orhun.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class OrhunTvMessageTest {

    @Test
    fun announcementFrameIsAcceptedByTvProtocol() {
        val token = SyncProtocol.generateToken()
        val raw = OrhunTvMessage.encodeFrame(token, "Bonjour\nla TV")
        assertNotNull(raw)
        val verified = SyncProtocol.verifyFrame(raw!!, token)
        assertNotNull(verified)
        assertEquals("SHOW_ANNOUNCEMENT", verified!!.message.command)
        assertEquals("Bonjour la TV", verified.message.data)
        assertNull(SyncProtocol.verifyFrame(raw, SyncProtocol.generateToken()))
    }

    @Test
    fun invalidMessagesAndTokensAreRejected() {
        val token = SyncProtocol.generateToken()
        assertNull(OrhunTvMessage.encodeFrame(token, "   \n  "))
        assertNull(OrhunTvMessage.encodeFrame("", "Bonjour"))
        assertNull(OrhunTvMessage.encodeFrame("jeton\ninvalide", "Bonjour"))
        val tooLong = "x".repeat(OrhunTvMessage.MAX_MESSAGE_CHARS + 1)
        assertNull(OrhunTvMessage.encodeFrame(token, tooLong))
        assertEquals("a b", OrhunTvMessage.normalizeMessage("  a\r\n\tb  "))
    }
}
