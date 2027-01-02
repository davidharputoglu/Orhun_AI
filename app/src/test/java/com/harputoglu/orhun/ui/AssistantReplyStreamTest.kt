package com.harputoglu.orhun.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AssistantReplyStreamTest {

    @Test
    fun lateTokenAfterStoredReplyDoesNotLeaveSecondBubble() {
        val stream = AssistantReplyStream()
        val token = stream.start()

        // L'IA en ligne renvoie sa réponse en un morceau, publié sur le thread principal.
        stream.append(token, "REPONSE MOCK A11: bonjour")
        assertEquals("REPONSE MOCK A11: bonjour", stream.text)

        // L'écran termine l'envoi et enregistre la réponse dans le chat.
        stream.finish()
        assertNull(stream.text)

        // Le morceau publié arrive maintenant après l'enregistrement : il est ignoré.
        assertFalse(stream.append(token, "REPONSE MOCK A11: bonjour"))
        assertNull(stream.text)
    }

    @Test
    fun nextSendIgnoresTokensFromPreviousSend() {
        val stream = AssistantReplyStream()
        val first = stream.start()
        stream.finish()
        val second = stream.start()

        assertFalse(stream.append(first, "ancienne réponse"))
        assertEquals("", stream.text)
        assertTrue(stream.append(second, "nouvelle réponse"))
        assertEquals("nouvelle réponse", stream.text)
    }

    @Test
    fun switchingFromLocalToOnlineIgnoresOldLocalTokens() {
        val stream = AssistantReplyStream()
        val local = stream.start()
        stream.append(local, "morceau local")
        val online = stream.start()

        stream.finish()
        assertFalse(stream.append(local, "morceau local"))
        assertFalse(stream.append(online, "réponse en ligne"))
        assertNull(stream.text)
    }
}
