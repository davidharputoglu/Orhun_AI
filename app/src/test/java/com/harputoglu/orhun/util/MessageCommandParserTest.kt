package com.harputoglu.orhun.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class MessageCommandParserTest {

    @Test
    fun immediateWhatsAppMessageToContact() {
        val req = MessageCommandParser.parse("envoie un whatsapp à Emre : bonjour ça va ?")
        assertNotNull(req)
        assertEquals("whatsapp", req!!.app)
        assertEquals("Emre", req.target)
        assertEquals("bonjour ça va ?", req.message)
        assertNull(req.schedule)
    }

    @Test
    fun immediateMessageUsesDefaultAppAndPourDire() {
        val req = MessageCommandParser.parse("envoie un message à Emre pour dire à bientôt", UserPreferencesLike.WHATSAPP)
        assertNotNull(req)
        assertEquals("whatsapp", req!!.app)
        assertEquals("Emre", req.target)
        assertEquals("à bientôt", req.message)
        assertNull(req.schedule)
    }

    @Test
    fun scheduledWhatsAppTomorrowAtTime() {
        val req = MessageCommandParser.parse("programme un message à Emre demain à 14h30 pour dire bonjour")
        assertNotNull(req)
        assertEquals("sms", req!!.app)
        assertEquals("Emre", req.target)
        assertEquals("bonjour", req.message)
        assertEquals(MessageSchedule(1, 14, 30), req.schedule)
    }

    @Test
    fun timeAloneSchedulesTheMessage() {
        val req = MessageCommandParser.parse("envoie un whatsapp à Emre à 9h05 : rendez-vous confirmé")
        assertNotNull(req)
        assertEquals("whatsapp", req!!.app)
        assertEquals("Emre", req.target)
        assertEquals("rendez-vous confirmé", req.message)
        assertEquals(MessageSchedule(0, 9, 5), req.schedule)
    }

    @Test
    fun englishCommandWithColonTime() {
        val req = MessageCommandParser.parse("send a whatsapp to Emre at 14:30: hello")
        assertNotNull(req)
        assertEquals("whatsapp", req!!.app)
        assertEquals("Emre", req.target)
        assertEquals("hello", req.message)
        assertEquals(MessageSchedule(0, 14, 30), req.schedule)
    }

    @Test
    fun timeInsideMessageIsNotASchedule() {
        val req = MessageCommandParser.parse("envoie un sms à Emre pour dire rendez-vous à 14h30")
        assertNotNull(req)
        assertEquals("sms", req!!.app)
        assertEquals("Emre", req.target)
        assertEquals("rendez-vous à 14h30", req.message)
        assertNull(req.schedule)
    }

    @Test
    fun scheduleVerbWithoutTimeIsRejected() {
        assertNull(MessageCommandParser.parse("programme un message à Emre pour dire bonjour"))
    }

    @Test
    fun invalidHourIsRejected() {
        assertNull(MessageCommandParser.parse("envoie un whatsapp à Emre à 25h30 : bonjour"))
    }

    @Test
    fun normalChatSentenceIsIgnored() {
        assertNull(MessageCommandParser.parse("raconte-moi une histoire"))
        assertNull(MessageCommandParser.parse("envoie un fichier à Emre"))
        assertNull(MessageCommandParser.parse("envoie un message à Emre"))
    }

    @Test
    fun phoneNumberCanBeUsedDirectly() {
        val req = MessageCommandParser.parse("envoie un sms à 06 12 34 56 78 : coucou")
        assertNotNull(req)
        assertEquals("sms", req!!.app)
        assertEquals("06 12 34 56 78", req.target)
        assertEquals("coucou", req.message)
    }

    private object UserPreferencesLike {
        const val WHATSAPP = "whatsapp"
    }
}
