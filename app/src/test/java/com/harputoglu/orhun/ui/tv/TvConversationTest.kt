package com.harputoglu.orhun.ui.tv

import com.harputoglu.orhun.ai.ChatTurn
import com.harputoglu.orhun.ai.PromptBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TvConversationTest {

    private fun history(turns: List<ChatTurn>, text: String): List<ChatTurn> =
        TvConversation.historyForAi(
            turns, text, aiName = "Orhun", wakeWord = "Orhun", sensitivity = 0.5f
        )

    @Test
    fun firstQuestionHasOnlyCurrentQuestion() {
        val history = history(emptyList(), "Orhun, pourquoi le ciel est bleu ?")
        assertEquals(listOf(ChatTurn("user", "pourquoi le ciel est bleu")), history)

        val sent = PromptBuilder.buildTurns("sys", history)
        assertEquals(listOf("system", "user"), sent.map { it.role })
        assertEquals("pourquoi le ciel est bleu", sent.last().content)
    }

    @Test
    fun secondQuestionReceivesPreviousExchangesCleanedOfCallName() {
        var turns = emptyList<ChatTurn>()
        turns = TvConversation.withExchange(turns, "Orhun, pourquoi le ciel est bleu", "Reponse test IA TV.")
        turns = TvConversation.withExchange(turns, "Orhun, calcule 2+2", "4")

        val history = history(turns, "Orhun, pourquoi la lune est ronde ?")
        assertEquals(
            listOf(
                ChatTurn("user", "pourquoi le ciel est bleu"),
                ChatTurn("assistant", "Reponse test IA TV."),
                ChatTurn("user", "calcule 2+2"),
                ChatTurn("assistant", "4"),
                ChatTurn("user", "pourquoi la lune est ronde")
            ),
            history
        )
        // La question en cours n'est envoyée qu'une fois.
        assertEquals(1, history.count { it.content == "pourquoi la lune est ronde" })
        // Les messages utilisateur précédents n'ont plus le nom d'appel.
        assertTrue(history.filter { it.role == "user" }.none { it.content.startsWith("Orhun") })

        val sent = PromptBuilder.buildTurns("sys", history)
        assertEquals("system", sent.first().role)
        assertEquals("pourquoi la lune est ronde", sent.last().content)
        assertTrue(sent.any { it.content == "Reponse test IA TV." })
        assertTrue(sent.any { it.content == "4" })
    }

    @Test
    fun previousTurnsKeepOnlyTheLastEightMessagesLikePhone() {
        var turns = emptyList<ChatTurn>()
        for (i in 1..6) {
            turns = TvConversation.withExchange(turns, "question $i", "reponse $i")
        }
        val previous = TvConversation.previousForAi(turns)
        assertEquals(PromptBuilder.MAX_HISTORY_MESSAGES, previous.size)
        assertEquals("question 3", previous.first().content)
        assertEquals("reponse 6", previous.last().content)

        val history = history(turns, "question 7")
        assertTrue(history.last().content == "question 7")
        // La liste finale (prompt système + historique) reste limitée à 8 messages précédents.
        val sent = PromptBuilder.buildTurns("sys", history)
        assertEquals(PromptBuilder.MAX_HISTORY_MESSAGES + 1, sent.size)
        assertEquals("question 7", sent.last().content)
    }

    @Test
    fun ttsUnavailableIsAddedOnceToLastAssistantReply() {
        val turns = TvConversation.withExchange(emptyList(), "bonjour", "Salut")
        val once = TvConversation.withTtsUnavailable(turns, "Voix indisponible")
        assertEquals("Salut\n\nVoix indisponible", once.last().content)
        assertEquals("bonjour", once.first().content)
        assertEquals(once, TvConversation.withTtsUnavailable(once, "Voix indisponible"))
        assertEquals(emptyList<ChatTurn>(), TvConversation.withTtsUnavailable(emptyList(), "Voix indisponible"))
    }

    @Test
    fun clearedConversationSendsNoPreviousExchange() {
        val turns = TvConversation.withExchange(emptyList(), "Orhun, bonjour", "Bonjour")
        assertEquals(3, history(turns, "Orhun, et ensuite ?").size)

        // Après « Effacer », l'écran repart d'une liste vide.
        val cleared = emptyList<ChatTurn>()
        assertEquals(listOf(ChatTurn("user", "et ensuite")), history(cleared, "Orhun, et ensuite ?"))
    }

    @Test
    fun switchingToIncognitoClearsTvThreadAndNextQuestionSendsEmptyHistory() {
        val turns = TvConversation.withExchange(
            emptyList(),
            "Orhun, pourquoi le ciel est bleu",
            "Reponse test IA TV."
        )
        assertEquals(3, history(turns, "Orhun, et ensuite ?").size)

        // Passage en incognito : le fil TV est vidé.
        val cleared = TvConversation.afterIncognitoChange(
            turns = turns,
            previousIncognito = false,
            incognito = true
        )
        assertTrue("Le fil TV doit être vide après le passage en incognito", cleared.isEmpty())

        // La question suivante part avec un historique vide : uniquement la question en cours.
        val nextHistory = history(cleared, "Orhun, et ensuite ?")
        assertEquals(listOf(ChatTurn("user", "et ensuite")), nextHistory)
        val sent = PromptBuilder.buildTurns("sys", nextHistory)
        assertEquals(listOf("system", "user"), sent.map { it.role })
        assertEquals("et ensuite", sent.last().content)
        assertFalse(sent.any { it.content == "pourquoi le ciel est bleu" })
        assertFalse(sent.any { it.content == "Reponse test IA TV." })
    }
}
