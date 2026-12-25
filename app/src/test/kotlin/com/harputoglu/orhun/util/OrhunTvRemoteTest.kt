package com.harputoglu.orhun.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class OrhunTvRemoteTest {

    @Test
    fun openTabFrameIsAcceptedByTvProtocol() {
        val token = SyncProtocol.generateToken()
        val raw = OrhunTvRemote.encodeFrame(token, OrhunTvRemote.Action.OPEN_TAB, "notes")
        assertNotNull(raw)
        val verified = SyncProtocol.verifyFrame(raw!!, token)
        assertNotNull(verified)
        assertEquals("TV_COMMAND", verified!!.message.command)
        assertEquals("OPEN_TAB|notes", verified.message.data)
        assertNull(SyncProtocol.verifyFrame(raw, SyncProtocol.generateToken()))
    }

    @Test
    fun actionFramesAndValidation() {
        val token = SyncProtocol.generateToken()
        for (action in listOf(
            OrhunTvRemote.Action.VOLUME_UP,
            OrhunTvRemote.Action.VOLUME_DOWN,
            OrhunTvRemote.Action.MEDIA_PLAY,
            OrhunTvRemote.Action.MEDIA_PAUSE
        )) {
            val raw = OrhunTvRemote.encodeFrame(token, action)
            val verified = SyncProtocol.verifyFrame(raw!!, token)
            assertNotNull(verified)
            assertEquals("TV_COMMAND", verified!!.message.command)
            assertEquals(action.wire, verified.message.data)
        }
        val message = OrhunTvRemote.encodeFrame(token, OrhunTvRemote.Action.SHOW_MESSAGE, "Bonjour\nTV")
        val verified = SyncProtocol.verifyFrame(message!!, token)
        assertEquals("SHOW_MESSAGE|Bonjour TV", verified!!.message.data)

        for (tab in OrhunTvRemote.Tab.values()) {
            val frame = OrhunTvRemote.encodeFrame(token, OrhunTvRemote.Action.OPEN_TAB, tab.key)
            assertNotNull(frame)
            assertEquals("OPEN_TAB|${tab.key}", SyncProtocol.verifyFrame(frame!!, token)!!.message.data)
        }
        assertNull(OrhunTvRemote.encodeFrame(token, OrhunTvRemote.Action.OPEN_TAB, "inconnu"))
        assertNull(OrhunTvRemote.encodeFrame(token, OrhunTvRemote.Action.SHOW_MESSAGE, "  "))
        assertNull(OrhunTvRemote.encodeFrame("", OrhunTvRemote.Action.VOLUME_UP))
    }
}
