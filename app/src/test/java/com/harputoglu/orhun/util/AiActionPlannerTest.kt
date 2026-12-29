package com.harputoglu.orhun.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiActionPlannerTest {

    @Test
    fun actionRequestsAreDetectedInSeveralWays() {
        assertTrue(AiActionPlanner.looksLikeActionRequest("Peux-tu ouvrir WhatsApp s'il te plaît ?"))
        assertTrue(AiActionPlanner.looksLikeActionRequest("envoie un message à Maman"))
        assertTrue(AiActionPlanner.looksLikeActionRequest("fais-moi un message pour Emre : salut"))
        assertTrue(AiActionPlanner.looksLikeActionRequest("open Spotify"))
        assertTrue(AiActionPlanner.looksLikeActionRequest("WhatsApp"))
        assertTrue(AiActionPlanner.looksLikeActionRequest("WhatsApp uygulamasını açar mısın"))
        assertTrue(AiActionPlanner.looksLikeActionRequest("fais-moi un rappel pour 8h"))
        assertTrue(AiActionPlanner.looksLikeActionRequest("donne-moi un rappel pour 8h"))
        assertFalse(AiActionPlanner.looksLikeActionRequest("bonjour"))
        assertFalse(AiActionPlanner.looksLikeActionRequest("raconte-moi une histoire drôle"))
        assertFalse(AiActionPlanner.looksLikeActionRequest(""))
    }

    @Test
    fun conversationalRequestsDoNotTriggerActionPlanning() {
        assertFalse(AiActionPlanner.looksLikeActionRequest("dis-moi une blague"))
        assertFalse(AiActionPlanner.looksLikeActionRequest("dis-moi l'heure"))
        assertFalse(AiActionPlanner.looksLikeActionRequest("donne-moi la météo"))
        assertFalse(AiActionPlanner.looksLikeActionRequest("donne-moi une idée de recette"))
        assertFalse(AiActionPlanner.looksLikeActionRequest("fais-moi un résumé"))
        assertFalse(AiActionPlanner.looksLikeActionRequest("fais-moi un résumé de WhatsApp"))
        assertFalse(AiActionPlanner.looksLikeActionRequest("fais un résumé"))
        assertFalse(AiActionPlanner.looksLikeActionRequest("peux-tu me dire comment ouvrir WhatsApp ?"))
        assertFalse(AiActionPlanner.looksLikeActionRequest("tell me a joke"))
        assertFalse(AiActionPlanner.looksLikeActionRequest("give me a summary"))
    }

    @Test
    fun nearbyHowToAndExplanationPhrasesDoNotTriggerActionPlanning() {
        assertFalse(AiActionPlanner.looksLikeActionRequest("montre-moi comment ouvrir WhatsApp ?"))
        assertFalse(AiActionPlanner.looksLikeActionRequest("montre-moi comment envoyer un message sur WhatsApp"))
        assertFalse(AiActionPlanner.looksLikeActionRequest("montrez-moi comment appeler avec Spotify"))
        assertFalse(AiActionPlanner.looksLikeActionRequest("explique-moi comment ouvrir WhatsApp"))
        assertFalse(AiActionPlanner.looksLikeActionRequest("explique-moi la différence entre WhatsApp et Telegram"))
        assertFalse(AiActionPlanner.looksLikeActionRequest("expliquez-moi comment fonctionne Spotify"))
        assertFalse(AiActionPlanner.looksLikeActionRequest("apprends-moi à utiliser WhatsApp"))
        assertFalse(AiActionPlanner.looksLikeActionRequest("peux-tu m'expliquer comment ouvrir WhatsApp ?"))
        assertFalse(AiActionPlanner.looksLikeActionRequest("comment ouvrir WhatsApp ?"))
        assertFalse(AiActionPlanner.looksLikeActionRequest("explain to me how to open WhatsApp"))
        assertFalse(AiActionPlanner.looksLikeActionRequest("teach me how to use Spotify"))
        assertFalse(AiActionPlanner.looksLikeActionRequest("how to open WhatsApp"))
        assertTrue(AiActionPlanner.looksLikeActionRequest("ouvre WhatsApp"))
        assertTrue(AiActionPlanner.looksLikeActionRequest("montre-moi WhatsApp"))
        assertTrue(AiActionPlanner.looksLikeActionRequest("envoie un message à Maman pour lui expliquer"))
    }

    @Test
    fun questionAndAdvicePhrasesDoNotTriggerActionPlanning() {
        assertFalse(AiActionPlanner.looksLikeActionRequest("comment faire pour ouvrir WhatsApp ?"))
        assertFalse(AiActionPlanner.looksLikeActionRequest("comment faire pour envoyer un message sur WhatsApp ?"))
        assertFalse(AiActionPlanner.looksLikeActionRequest("c'est quoi WhatsApp ?"))
        assertFalse(AiActionPlanner.looksLikeActionRequest("c'est quoi la différence entre Spotify et WhatsApp ?"))
        assertFalse(AiActionPlanner.looksLikeActionRequest("pourquoi WhatsApp demande mon numéro ?"))
        assertFalse(AiActionPlanner.looksLikeActionRequest("pourquoi Spotify ne démarre pas ?"))
        assertFalse(AiActionPlanner.looksLikeActionRequest("qu'est-ce que WhatsApp ?"))
        assertFalse(AiActionPlanner.looksLikeActionRequest("qu'est-ce que la 5G ?"))
        assertFalse(AiActionPlanner.looksLikeActionRequest("à quoi sert Spotify ?"))
        assertFalse(AiActionPlanner.looksLikeActionRequest("ça sert à quoi WhatsApp ?"))
        assertFalse(AiActionPlanner.looksLikeActionRequest("combien coûte Spotify ?"))
        assertFalse(AiActionPlanner.looksLikeActionRequest("quelle est la différence entre WhatsApp et Telegram ?"))
        assertFalse(AiActionPlanner.looksLikeActionRequest("je voudrais savoir pourquoi Spotify ne marche pas"))
        assertFalse(AiActionPlanner.looksLikeActionRequest("what is WhatsApp"))
        assertFalse(AiActionPlanner.looksLikeActionRequest("why does Spotify stop"))
        assertTrue(AiActionPlanner.looksLikeActionRequest("ouvre WhatsApp"))
        assertTrue(AiActionPlanner.looksLikeActionRequest("ouvre Spotify s'il te plaît"))
        assertTrue(AiActionPlanner.looksLikeActionRequest("fais-moi un rappel pour 8h"))
        assertTrue(AiActionPlanner.looksLikeActionRequest("envoie un message à Maman pour lui expliquer"))
    }

    @Test
    fun turkishQuestionAndAdvicePhrasesDoNotTriggerActionPlanning() {
        assertFalse(AiActionPlanner.looksLikeActionRequest("bana göster"))
        assertFalse(AiActionPlanner.looksLikeActionRequest("bana nasıl yapılacağını göster"))
        assertFalse(AiActionPlanner.looksLikeActionRequest("bana bunu açıkla"))
        assertFalse(AiActionPlanner.looksLikeActionRequest("bana anlat"))
        assertFalse(AiActionPlanner.looksLikeActionRequest("bana öğret"))
        assertFalse(AiActionPlanner.looksLikeActionRequest("göster bana"))
        assertFalse(AiActionPlanner.looksLikeActionRequest("nasıl yapılır"))
        assertFalse(AiActionPlanner.looksLikeActionRequest("nasıl yapılır WhatsApp"))
        assertFalse(AiActionPlanner.looksLikeActionRequest("WhatsApp nasıl kullanılır"))
        assertFalse(AiActionPlanner.looksLikeActionRequest("Bu uygulama ne işe yarar?"))
        assertFalse(AiActionPlanner.looksLikeActionRequest("Spotify nedir?"))
        assertFalse(AiActionPlanner.looksLikeActionRequest("WhatsApp neden açılmıyor?"))
        assertFalse(AiActionPlanner.looksLikeActionRequest("ne demek bu?"))
        assertFalse(AiActionPlanner.looksLikeActionRequest("hangi uygulama daha iyi?"))
        assertTrue(AiActionPlanner.looksLikeActionRequest("WhatsApp'ı aç"))
        assertTrue(AiActionPlanner.looksLikeActionRequest("WhatsApp uygulamasını açar mısın"))
        assertTrue(AiActionPlanner.looksLikeActionRequest("bana mesaj gönder"))
        assertTrue(AiActionPlanner.looksLikeActionRequest("saat 8'e hatırlat"))
        assertTrue(AiActionPlanner.looksLikeActionRequest("müzik çal"))
    }

    @Test
    fun realActionVerbsAndAppNamesStillTriggerPlanning() {
        assertTrue(AiActionPlanner.looksLikeActionRequest("ouvre WhatsApp"))
        assertTrue(AiActionPlanner.looksLikeActionRequest("lance Spotify"))
        assertTrue(AiActionPlanner.looksLikeActionRequest("appelle Maman"))
        assertTrue(AiActionPlanner.looksLikeActionRequest("recherche une recette de couscous"))
        assertTrue(AiActionPlanner.looksLikeActionRequest("WhatsApp"))
        assertTrue(AiActionPlanner.looksLikeActionRequest("fais-moi une recherche sur WhatsApp"))
        assertTrue(AiActionPlanner.looksLikeActionRequest("donne-moi un message pour Emre : salut"))
    }

    @Test
    fun openAppAndMessageJsonAreParsed() {
        val open = AiActionPlanner.parse("""{"action":"open_app","app":"whatsapp"}""")
        assertNotNull(open)
        assertEquals(AiActionPlanner.ACTION_OPEN_APP, open!!.action)
        assertEquals("whatsapp", open.app)

        val msg = AiActionPlanner.parse(
            """{"action":"envoyer_message","app":"whatsapp","target":"Maman","message":"Salut"}"""
        )
        assertNotNull(msg)
        assertEquals(AiActionPlanner.ACTION_MESSAGE, msg!!.action)
        assertEquals("whatsapp", msg.app)
        assertEquals("Maman", msg.target)
        assertEquals("Salut", msg.message)

        val emptyMsg = AiActionPlanner.parse("""{"action":"message","target":"+33612345678","message":""}""")
        assertNotNull(emptyMsg)
        assertEquals("+33612345678", emptyMsg!!.target)
        assertEquals("", emptyMsg.message)
    }

    @Test
    fun commonActionsAreParsed() {
        val call = AiActionPlanner.parse("""{"action":"call","app":"whatsapp","target":"Emre"}""")
        assertEquals("Emre", call!!.target)

        val search = AiActionPlanner.parse("""{"action":"search","query":"recette couscous"}""")
        assertEquals("recette couscous", search!!.query)

        val url = AiActionPlanner.parse("""{"action":"open_url","url":"https://example.com"}""")
        assertEquals("https://example.com", url!!.url)

        val note = AiActionPlanner.parse("""{"action":"note","text":"acheter du pain"}""")
        assertEquals("acheter du pain", note!!.text)

        val reminder = AiActionPlanner.parse("""{"action":"reminder","text":"appeler le médecin","time":"8h30"}""")
        assertEquals("appeler le médecin", reminder!!.text)
        assertEquals("8h30", reminder.time)

        val alarm = AiActionPlanner.parse("""{"action":"alarm","time":"07:00"}""")
        assertEquals("07:00", alarm!!.time)

        val media = AiActionPlanner.parse("""{"action":"media","command":"pause"}""")
        assertEquals("pause", media!!.value)

        val theme = AiActionPlanner.parse("""{"action":"theme","value":"dark"}""")
        assertEquals("dark", theme!!.value)

        val settings = AiActionPlanner.parse("""{"action":"settings","value":"wifi"}""")
        assertEquals("wifi", settings!!.value)
    }

    @Test
    fun plainConversationOrBrokenAnswerDoesNotBecomeAction() {
        assertNull(AiActionPlanner.parse("""{"action":"none"}"""))
        assertNull(AiActionPlanner.parse("Je ne peux pas faire cela."))
        assertNull(AiActionPlanner.parse("""{"action":"open_app"}"""))
        assertNull(AiActionPlanner.parse("""{"action":"message","app":"whatsapp"}"""))
        assertNull(AiActionPlanner.parse("""{"action":"reminder","text":"appeler","time":"25:99"}"""))
    }

    @Test
    fun fencedAndLooseAnswersAreAccepted() {
        val fenced = AiActionPlanner.parse(
            "Voici l'action :\n```json\n{\"action\":\"open_app\",\"app\":\"WhatsApp\"}\n```"
        )
        assertNotNull(fenced)
        assertEquals("WhatsApp", fenced!!.app)

        val loose = AiActionPlanner.parse("action=open_app, app=telegram")
        assertNotNull(loose)
        assertEquals(AiActionPlanner.ACTION_OPEN_APP, loose!!.action)
        assertEquals("telegram", loose.app)
    }

    @Test
    fun timesAreParsedInSeveralFormats() {
        assertEquals(8 to 30, AiActionPlanner.parseTime("8h30"))
        assertEquals(8 to 30, AiActionPlanner.parseTime("08:30"))
        assertEquals(8 to 0, AiActionPlanner.parseTime("8 heures"))
        assertEquals(7 to 0, AiActionPlanner.parseTime("7h"))
        assertEquals(20 to 0, AiActionPlanner.parseTime("20"))
        assertEquals(20 to 15, AiActionPlanner.parseTime("20:15"))
        assertNull(AiActionPlanner.parseTime("25:00"))
        assertNull(AiActionPlanner.parseTime(""))
    }
}
