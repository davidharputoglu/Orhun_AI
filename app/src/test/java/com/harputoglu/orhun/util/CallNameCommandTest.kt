package com.harputoglu.orhun.util

import com.harputoglu.orhun.ai.ChatTurn
import com.harputoglu.orhun.ai.PromptBuilder
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CallNameCommandTest {

    private fun strip(
        text: String,
        aiName: String = "Orhun",
        wakeWord: String = "Orhun",
        sensitivity: Float = 0.5f
    ): String = WakeWordMatcher.stripLeadingCallName(
        text, aiName = aiName, wakeWord = wakeWord, sensitivity = sensitivity
    )

    @Test
    fun writtenOrDictatedCallNameOpensGallery() {
        // « Orhun, ouvre Gallery » écrit ou dicté (hors service de mot d'activation).
        val written = strip("Orhun, ouvre Gallery")
        assertEquals("ouvre Gallery", written)
        assertEquals(LocalCommand.OpenApp("gallery"), LocalCommandParser.parse(written))

        // Dictée avec petite erreur sur le nom (« orun » au lieu de « orhun »).
        val dictated = strip("orun, ouvre Gallery")
        assertEquals("ouvre Gallery", dictated)
        assertEquals(LocalCommand.OpenApp("gallery"), LocalCommandParser.parse(dictated))
    }

    @Test
    fun callNameAloneOrAbsentLeavesTextUnchanged() {
        assertEquals("ouvre Gallery", strip("ouvre Gallery"))
        assertEquals("Orhun", strip("Orhun"))
        assertEquals(
            "Orhun, ouvre Gallery",
            WakeWordMatcher.stripLeadingCallName("Orhun, ouvre Gallery", aiName = "Aria", wakeWord = "")
        )
    }

    @Test
    fun callNameFollowsWakeWordSensitivity() {
        // Sensibilité basse (0.1) : la faute « orun » est refusée, comme à l'oral.
        assertEquals("", WakeWordMatcher.commandAfterWake("orun, ouvre Gallery", "orhun", 0.1f))
        assertEquals("orun, ouvre Gallery", strip("orun, ouvre Gallery", sensitivity = 0.1f))

        // Sensibilité par défaut (0.5) : la petite faute de dictée est acceptée.
        assertEquals("ouvre Gallery", WakeWordMatcher.commandAfterWake("orun, ouvre Gallery", "orhun", 0.5f))
        assertEquals("ouvre Gallery", strip("orun, ouvre Gallery", sensitivity = 0.5f))

        // Sensibilité haute (0.9) : deux fautes sont acceptées sur un nom long.
        assertEquals("", WakeWordMatcher.commandAfterWake("orhmlar, ouvre Gallery", "orhunlar", 0.5f))
        assertEquals(
            "orhmlar, ouvre Gallery",
            strip("orhmlar, ouvre Gallery", aiName = "orhunlar", wakeWord = "orhunlar", sensitivity = 0.5f)
        )
        assertEquals("ouvre Gallery", WakeWordMatcher.commandAfterWake("orhmlar, ouvre Gallery", "orhunlar", 0.9f))
        assertEquals(
            "ouvre Gallery",
            strip("orhmlar, ouvre Gallery", aiName = "orhunlar", wakeWord = "orhunlar", sensitivity = 0.9f)
        )
    }

    @Test
    fun freeQuestionLosesCallNameLikeSpokenWakeWord() {
        val written = PromptBuilder.questionText(
            "Orhun, pourquoi le ciel est bleu ?",
            aiName = "Orhun", wakeWord = "Orhun", sensitivity = 0.5f
        )
        // Comme à l'oral, la ponctuation de fin est retirée avec le nom d'appel.
        assertEquals("pourquoi le ciel est bleu", written)
        // Même résultat que le mot d'activation oral.
        assertEquals(
            WakeWordMatcher.commandAfterWake("Orhun, pourquoi le ciel est bleu ?", "Orhun", 0.5f),
            written
        )

        // Dictée avec petite erreur sur le nom.
        assertEquals(
            "pourquoi le ciel est bleu",
            PromptBuilder.questionText(
                "orun, pourquoi le ciel est bleu ?",
                aiName = "Orhun", wakeWord = "Orhun", sensitivity = 0.5f
            )
        )

        // Sensibilité basse : la faute de dictée n'est pas retirée, comme à l'oral.
        assertEquals("", WakeWordMatcher.commandAfterWake("orun, pourquoi le ciel est bleu ?", "orhun", 0.1f))
        assertEquals(
            "orun, pourquoi le ciel est bleu ?",
            PromptBuilder.questionText(
                "orun, pourquoi le ciel est bleu ?",
                aiName = "Orhun", wakeWord = "Orhun", sensitivity = 0.1f
            )
        )

        // Sans nom d'appel : texte inchangé.
        assertEquals(
            "pourquoi le ciel est bleu ?",
            PromptBuilder.questionText(
                "pourquoi le ciel est bleu ?",
                aiName = "Orhun", wakeWord = "Orhun", sensitivity = 0.5f
            )
        )

        // Appellation personnalisée.
        assertEquals(
            "pourquoi le ciel est bleu",
            PromptBuilder.questionText(
                "Aria, pourquoi le ciel est bleu ?",
                aiName = "Orhun", wakeWord = "Orhun", appellations = "Aria", sensitivity = 0.5f
            )
        )
    }

    @Test
    fun freeQuestionHistorySentToAiHasNoCallName() {
        val previous = listOf(
            ChatTurn("user", "Orhun, ouvre Gallery"),
            ChatTurn("assistant", "Galerie ouverte."),
            ChatTurn("user", "orun, quelle heure est-il ?"),
            ChatTurn("assistant", "Il est 10 h.")
        )
        val history = PromptBuilder.questionHistory(
            previous,
            "Orhun, pourquoi le ciel est bleu ?",
            aiName = "Orhun", wakeWord = "Orhun", sensitivity = 0.5f
        )
        assertEquals(
            listOf(
                ChatTurn("user", "ouvre Gallery"),
                ChatTurn("assistant", "Galerie ouverte."),
                ChatTurn("user", "quelle heure est-il"),
                ChatTurn("assistant", "Il est 10 h."),
                ChatTurn("user", "pourquoi le ciel est bleu")
            ),
            history
        )
        assertTrue(
            history.filter { it.role == "user" }.none { it.content.startsWith("Orhun") }
        )
    }

    @Test
    fun robotQuestionHistoryRecordsCurrentQuestionOnce() = runBlocking {
        // Simule le stockage du robot flottant : la question actuelle est enregistrée
        // pendant la construction de l'historique, comme dans OverlayService.
        val stored = mutableListOf(
            ChatTurn("user", "Orhun, ouvre Gallery"),
            ChatTurn("assistant", "Galerie ouverte."),
            ChatTurn("user", "orun, quelle heure est-il ?"),
            ChatTurn("assistant", "Il est 10 h.")
        )
        val history = PromptBuilder.questionHistoryAfterRecord(
            incognito = false,
            memoryBefore = emptyList(),
            loadStoredTurns = { stored.toList() },
            recordUserQuestion = { stored.add(ChatTurn("user", "pourquoi le ciel est bleu")) },
            text = "Orhun, pourquoi le ciel est bleu ?",
            aiName = "Orhun", wakeWord = "Orhun", sensitivity = 0.5f
        )
        assertEquals(
            listOf(
                ChatTurn("user", "ouvre Gallery"),
                ChatTurn("assistant", "Galerie ouverte."),
                ChatTurn("user", "quelle heure est-il"),
                ChatTurn("assistant", "Il est 10 h."),
                ChatTurn("user", "pourquoi le ciel est bleu")
            ),
            history
        )
        assertEquals(
            1,
            history.count { it.role == "user" && it.content == "pourquoi le ciel est bleu" }
        )
        assertEquals(5, stored.size)
    }

    @Test
    fun robotQuestionHistoryDropsCurrentQuestionAlreadyStored() = runBlocking {
        // La question actuelle est déjà en fin d'historique (enregistrée sans réponse) :
        // elle ne doit pas être ajoutée une deuxième fois pour l'IA.
        val stored = mutableListOf(
            ChatTurn("user", "Orhun, ouvre Gallery"),
            ChatTurn("assistant", "Galerie ouverte."),
            ChatTurn("user", "Orhun, pourquoi le ciel est bleu ?")
        )
        var recorded = 0
        val history = PromptBuilder.questionHistoryAfterRecord(
            incognito = false,
            memoryBefore = emptyList(),
            loadStoredTurns = { stored.toList() },
            recordUserQuestion = { recorded++ },
            text = "Orhun, pourquoi le ciel est bleu ?",
            aiName = "Orhun", wakeWord = "Orhun", sensitivity = 0.5f
        )
        assertEquals(
            listOf(
                ChatTurn("user", "ouvre Gallery"),
                ChatTurn("assistant", "Galerie ouverte."),
                ChatTurn("user", "pourquoi le ciel est bleu")
            ),
            history
        )
        assertEquals(
            1,
            history.count { it.role == "user" && it.content == "pourquoi le ciel est bleu" }
        )
        assertEquals(1, recorded)
    }

    @Test
    fun robotRepeatedQuestionAfterReplyKeepsBothTurns() = runBlocking {
        // Deux questions identiques séparées par une réponse restent deux échanges.
        val stored = mutableListOf(
            ChatTurn("user", "pourquoi le ciel est bleu"),
            ChatTurn("assistant", "Reponse robot #1: pourquoi le ciel est bleu")
        )
        val history = PromptBuilder.questionHistoryAfterRecord(
            incognito = false,
            memoryBefore = emptyList(),
            loadStoredTurns = { stored.toList() },
            recordUserQuestion = { stored.add(ChatTurn("user", "pourquoi le ciel est bleu")) },
            text = "Orhun, pourquoi le ciel est bleu ?",
            aiName = "Orhun", wakeWord = "Orhun", sensitivity = 0.5f
        )
        assertEquals(
            listOf(
                ChatTurn("user", "pourquoi le ciel est bleu"),
                ChatTurn("assistant", "Reponse robot #1: pourquoi le ciel est bleu"),
                ChatTurn("user", "pourquoi le ciel est bleu")
            ),
            history
        )
        assertEquals(2, history.count { it.role == "user" && it.content == "pourquoi le ciel est bleu" })
        assertEquals(3, stored.size)
    }

    @Test
    fun robotIncognitoQuestionHistoryHasCurrentQuestionOnce() = runBlocking {
        val memory = listOf(
            ChatTurn("user", "Orhun, ouvre Gallery"),
            ChatTurn("assistant", "Galerie ouverte.")
        )
        var recorded = 0
        val history = PromptBuilder.questionHistoryAfterRecord(
            incognito = true,
            memoryBefore = memory,
            loadStoredTurns = { error("ne doit pas lire la base en incognito") },
            recordUserQuestion = { recorded++ },
            text = "Orhun, et la lune",
            aiName = "Orhun", wakeWord = "Orhun", sensitivity = 0.5f
        )
        assertEquals(
            listOf(
                ChatTurn("user", "ouvre Gallery"),
                ChatTurn("assistant", "Galerie ouverte."),
                ChatTurn("user", "et la lune")
            ),
            history
        )
        assertEquals(1, recorded)
    }

    @Test
    fun writtenCallNameAcceptsExactlyTheSpokenVariants() {
        val cases = listOf(
            "orhun" to listOf("orhun", "orun", "orhu", "or un", "or hun", "bonjour"),
            "orhunlar" to listOf("orhunlar", "orhunla", "orhmlar", "or hun lar", "bonjour"),
            "orca" to listOf("orca", "orcx", "orxy", "ora", "or ca", "bonjour"),
            "hey orhun" to listOf("hey orhun", "hey orun", "heyorun", "hey or un", "bonjour")
        )
        for (sensitivity in listOf(0.1f, 0.5f, 0.9f)) {
            for ((name, variants) in cases) {
                for (variant in variants) {
                    val sentence = "$variant, calcule 2+2"
                    val spoken = WakeWordMatcher.commandAfterWake(sentence, name, sensitivity)
                    val written = strip(
                        sentence, aiName = name, wakeWord = name, sensitivity = sensitivity
                    )
                    val spokenAccepted = spoken == "calcule 2+2"
                    val writtenAccepted = written == "calcule 2+2"
                    assertEquals(
                        "Variante « $variant » pour « $name » à $sensitivity : oral=$spoken, écrit=$written",
                        spokenAccepted,
                        writtenAccepted
                    )
                    if (spokenAccepted) assertEquals(spoken, written)
                }
            }
        }
    }
}
