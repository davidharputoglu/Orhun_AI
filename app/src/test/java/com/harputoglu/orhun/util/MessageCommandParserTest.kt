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
    fun messageOnTelegramSignalMessengerInstagram() {
        val tg = MessageCommandParser.parse("envoie un message à Emre sur Telegram : bonjour")
        assertNotNull(tg)
        assertEquals("telegram", tg!!.app)
        assertEquals("Emre", tg.target)
        assertEquals("bonjour", tg.message)

        val signal = MessageCommandParser.parse("envoie un message à Emre via Signal pour dire salut")
        assertNotNull(signal)
        assertEquals("signal", signal!!.app)
        assertEquals("Emre", signal.target)
        assertEquals("salut", signal.message)

        val messenger = MessageCommandParser.parse("send a message to Emre on Messenger: hello")
        assertNotNull(messenger)
        assertEquals("messenger", messenger!!.app)
        assertEquals("Emre", messenger.target)
        assertEquals("hello", messenger.message)

        val insta = MessageCommandParser.parse("envoie un message à Emre sur Instagram : coucou")
        assertNotNull(insta)
        assertEquals("instagram", insta!!.app)
        assertEquals("Emre", insta.target)
        assertEquals("coucou", insta.message)
    }

    @Test
    fun turkishTelegramMessage() {
        val req = MessageCommandParser.parse("Emre'ye Telegram mesajı gönder: merhaba")
        assertNotNull(req)
        assertEquals("telegram", req!!.app)
        assertEquals("Emre", req.target)
        assertEquals("merhaba", req.message)
    }

    @Test
    fun phoneNumberCanBeUsedDirectly() {
        val req = MessageCommandParser.parse("envoie un sms à 06 12 34 56 78 : coucou")
        assertNotNull(req)
        assertEquals("sms", req!!.app)
        assertEquals("06 12 34 56 78", req.target)
        assertEquals("coucou", req.message)
    }

    @Test
    fun turkishWhatsAppImmediate() {
        val req = MessageCommandParser.parse("Emre'ye WhatsApp mesajı gönder: merhaba")
        assertNotNull(req)
        assertEquals("whatsapp", req!!.app)
        assertEquals("Emre", req.target)
        assertEquals("merhaba", req.message)
        assertNull(req.schedule)
    }

    @Test
    fun turkishScheduledTomorrowAtTime() {
        val req = MessageCommandParser.parse("Emre'ye yarın saat 14:30'da mesaj gönder: yarın görüşürüz")
        assertNotNull(req)
        assertEquals("sms", req!!.app)
        assertEquals("Emre", req.target)
        assertEquals("yarın görüşürüz", req.message)
        assertEquals(MessageSchedule(1, 14, 30), req.schedule)
    }

    @Test
    fun turkishSmsImmediate() {
        val req = MessageCommandParser.parse("Emre'ye SMS gönder: geliyorum")
        assertNotNull(req)
        assertEquals("sms", req!!.app)
        assertEquals("Emre", req.target)
        assertEquals("geliyorum", req.message)
        assertNull(req.schedule)
    }

    @Test
    fun turkishWhatsAppScheduledDefaultApp() {
        val req = MessageCommandParser.parse("Ayşe'ye yarın saat 9'da whatsapp mesajı yolla: günaydın")
        assertNotNull(req)
        assertEquals("whatsapp", req!!.app)
        assertEquals("Ayşe", req.target)
        assertEquals("günaydın", req.message)
        assertEquals(MessageSchedule(1, 9, 0), req.schedule)
    }

    @Test
    fun turkishWithoutApostrophe() {
        val req = MessageCommandParser.parse("Mehmete mesaj at: tamam")
        assertNotNull(req)
        assertEquals("Mehmet", req!!.target)
        assertEquals("tamam", req.message)
        assertNull(req.schedule)
    }

    private val spanishCommands = PackCommands(
        sendVerbs = listOf("envía", "envia", "manda"),
        messageWords = listOf("mensaje"),
        whatsappWords = listOf("whatsapp"),
        smsWords = listOf("sms"),
        toWords = listOf("a"),
        sayingWords = listOf("diciendo"),
        todayWords = listOf("hoy"),
        tomorrowWords = listOf("mañana")
    )

    private val germanCommands = PackCommands(
        sendVerbs = listOf("schicke", "senden"),
        messageWords = listOf("nachricht"),
        whatsappWords = listOf("whatsapp"),
        smsWords = listOf("sms"),
        toWords = listOf("an"),
        sayingWords = listOf("sagend"),
        todayWords = listOf("heute"),
        tomorrowWords = listOf("morgen")
    )

    @Test
    fun packSpanishWhatsAppImmediate() {
        val req = MessageCommandParser.parseWithPack("Envía un WhatsApp a Emre: hola", "sms", spanishCommands)
        assertNotNull(req)
        assertEquals("whatsapp", req!!.app)
        assertEquals("Emre", req.target)
        assertEquals("hola", req.message)
        assertNull(req.schedule)
    }

    @Test
    fun packGermanScheduledTomorrow() {
        val req = MessageCommandParser.parseWithPack(
            "Schicke morgen um 14:30 eine WhatsApp an Emre: bis morgen",
            "whatsapp",
            germanCommands
        )
        assertNotNull(req)
        req!!
        assertEquals("whatsapp", req.app)
        assertEquals("Emre", req.target)
        assertEquals("bis morgen", req.message)
        assertEquals(MessageSchedule(1, 14, 30), req.schedule)
    }

    @Test
    fun packDefaultAppForMessageWord() {
        val req = MessageCommandParser.parseWithPack("Envía un mensaje a Emre: llego", "whatsapp", spanishCommands)
        assertNotNull(req)
        assertEquals("whatsapp", req!!.app)
        assertEquals("Emre", req.target)
    }

    @Test
    fun packTurkicDativeSuffix() {
        val az = PackCommands(
            sendVerbs = listOf("göndər"),
            messageWords = listOf("mesaj"),
            whatsappWords = listOf("whatsapp"),
            sayingWords = listOf("deyə"),
            dativeSuffixes = listOf("'a", "'ə", "'ya", "'yə")
        )
        val req = MessageCommandParser.parseWithPack("Emre'yə WhatsApp mesaj göndər deyə salam", "sms", az)
        assertNotNull(req)
        assertEquals("whatsapp", req!!.app)
        assertEquals("Emre", req.target)
        assertEquals("salam", req.message)
    }

    @Test
    fun packRequiresVerbAndAppWord() {
        assertNull(MessageCommandParser.parseWithPack("Emre: hola", "sms", spanishCommands))
        assertNull(MessageCommandParser.parseWithPack("Llama a Emre: hola", "sms", spanishCommands))
        assertNull(MessageCommandParser.parseWithPack("Envía un WhatsApp a Emre sin mensaje", "sms", spanishCommands))
    }

    private object UserPreferencesLike {
        const val WHATSAPP = "whatsapp"
    }
}
