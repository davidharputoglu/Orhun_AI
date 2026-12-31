package com.harputoglu.orhun.ai

import com.harputoglu.orhun.util.WakeWordMatcher

/** Un message de conversation : role = "system", "user" ou "assistant". */
data class ChatTurn(val role: String, val content: String)

/**
 * Construit la consigne envoyée au modèle local.
 * Fonctions pures, testées par PromptBuilderTest.
 */
object PromptBuilder {
    const val MAX_HISTORY_MESSAGES = 8
    const val MAX_HISTORY_CHARS = 4000
    const val MAX_MESSAGE_CHARS = 1500

    private val languages = mapOf(
        "fr" to "français",
        "en" to "English",
        "tr" to "Türkçe"
    )

    private val personalities = mapOf(
        "pro" to "Tu réponds de façon professionnelle, claire et concise.",
        "friend" to "Tu réponds comme un ami proche, chaleureux et simple.",
        "humor" to "Tu réponds avec humour, sans exagérer.",
        "coach" to "Tu réponds comme un coach motivant et concret.",
        "expert" to "Tu réponds comme un expert précis et rigoureux.",
        "minimal" to "Tu réponds très brièvement, en une ou deux phrases.",
        "teacher" to "Tu réponds comme un pédagogue patient, avec des explications claires.",
        "empathetic" to "Tu réponds avec empathie et bienveillance.",
        "creative" to "Tu réponds de façon créative et originale."
    )

    fun systemPrompt(aiName: String, personality: String, language: String, appellations: String = ""): String {
        val lang = languages[language] ?: "français"
        val style = personalities[personality] ?: personalities.getValue("friend")
        val name = aiName.ifBlank { "Orhun" }
        val extraNames = appellations.split(',', ';', '\n')
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.equals(name, ignoreCase = true) }
            .distinctBy { it.lowercase() }
            .take(8)
        val aliasText = if (extraNames.isEmpty()) "" else
            " L'utilisateur peut aussi t'appeler : ${extraNames.joinToString(", ")}."
        return "Tu es $name, un assistant personnel Android qui fonctionne hors ligne sur l'appareil de l'utilisateur. " +
            "Réponds toujours dans cette langue : $lang. $style$aliasText " +
            "Ne prétends jamais avoir accès à internet ou à des données que tu n'as pas. " +
            "Si tu ne sais pas, dis-le simplement."
    }

    /**
     * Texte d'une question libre envoyée à l'IA : retire le nom d'appel au début
     * (« Orhun, pourquoi le ciel est bleu ? » → « pourquoi le ciel est bleu ? »),
     * avec la même tolérance que le mot d'activation oral.
     * Retourne une chaîne vide si le message ne contient que le nom d'appel.
     */
    fun questionText(
        text: String,
        aiName: String,
        wakeWord: String,
        appellations: String = "",
        sensitivity: Float = 0.5f
    ): String {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return ""
        if (WakeWordMatcher.isOnlyCallName(trimmed, aiName, wakeWord, appellations, sensitivity)) {
            return ""
        }
        return WakeWordMatcher.stripLeadingCallName(
            trimmed, aiName, wakeWord, appellations, sensitivity = sensitivity
        )
    }

    /**
     * Question libre prête à envoyer à l'IA, ou null si le message ne contient aucune
     * demande après le retrait du nom d'appel (« Orhun, » seul) : l'appelant doit alors
     * ignorer le message.
     */
    fun questionToSend(
        text: String,
        aiName: String,
        wakeWord: String,
        appellations: String = "",
        sensitivity: Float = 0.5f
    ): String? = questionText(text, aiName, wakeWord, appellations, sensitivity)
        .takeIf { it.isNotBlank() }

    /**
     * Historique envoyé à l'IA pour une question libre : le nom d'appel est retiré
     * de la question et des messages utilisateur précédents, jamais des réponses.
     */
    fun questionHistory(
        previous: List<ChatTurn>,
        text: String,
        aiName: String,
        wakeWord: String,
        appellations: String = "",
        sensitivity: Float = 0.5f
    ): List<ChatTurn> {
        val cleanPrevious = previous.map { turn ->
            if (turn.role == "user") {
                turn.copy(
                    content = questionText(
                        turn.content, aiName, wakeWord, appellations, sensitivity
                    )
                )
            } else {
                turn
            }
        }
        val question = questionText(text, aiName, wakeWord, appellations, sensitivity)
        return cleanPrevious + ChatTurn("user", question)
    }

    /**
     * Historique d'une question libre quand la question doit aussi être enregistrée
     * dans la conversation (robot flottant). L'historique déjà enregistré est lu AVANT
     * d'enregistrer la question actuelle : sinon [loadStoredTurns] la contient déjà et
     * [questionHistory] l'ajoute une deuxième fois. En incognito, [memoryBefore] est
     * utilisé à la place de l'historique enregistré.
     *
     * Si la question actuelle figure déjà à la fin de l'historique (question enregistrée
     * sans réponse), cette copie est retirée pour qu'elle ne soit envoyée qu'une fois.
     */
    suspend fun questionHistoryAfterRecord(
        incognito: Boolean,
        memoryBefore: List<ChatTurn>,
        loadStoredTurns: suspend () -> List<ChatTurn>,
        recordUserQuestion: suspend () -> Unit,
        text: String,
        aiName: String,
        wakeWord: String,
        appellations: String = "",
        sensitivity: Float = 0.5f
    ): List<ChatTurn> {
        val previous = if (incognito) {
            memoryBefore
        } else {
            loadStoredTurns().takeLast(MAX_HISTORY_MESSAGES)
        }
        recordUserQuestion()
        val question = questionText(text, aiName, wakeWord, appellations, sensitivity)
        val last = previous.lastOrNull()
        val beforeCurrent = if (last?.role == "user" &&
            questionText(last.content, aiName, wakeWord, appellations, sensitivity) == question
        ) {
            previous.dropLast(1)
        } else {
            previous
        }
        return questionHistory(beforeCurrent, text, aiName, wakeWord, appellations, sensitivity)
    }

    /** Garde les messages les plus récents dans la limite de taille, sans couper la paire. */
    fun trimHistory(history: List<ChatTurn>): List<ChatTurn> {
        val recent = history.takeLast(MAX_HISTORY_MESSAGES)
        val kept = ArrayDeque<ChatTurn>()
        var chars = 0
        for (turn in recent.asReversed()) {
            val content = turn.content.take(MAX_MESSAGE_CHARS)
            if (kept.isNotEmpty() && chars + content.length > MAX_HISTORY_CHARS) break
            kept.addFirst(turn.copy(content = content))
            chars += content.length
        }
        return kept.toList()
    }

    /** Construit la liste finale : consigne système + historique récent. */
    fun buildTurns(systemPrompt: String, history: List<ChatTurn>): List<ChatTurn> {
        val turns = ArrayList<ChatTurn>()
        turns.add(ChatTurn("system", systemPrompt))
        turns.addAll(trimHistory(history))
        return turns
    }
}
