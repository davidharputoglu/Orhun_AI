package com.harputoglu.orhun.ui.tv

import com.harputoglu.orhun.ai.ChatTurn
import com.harputoglu.orhun.ai.PromptBuilder

/**
 * Historique de conversation de l'écran TV, conservé en mémoire comme le fil de
 * l'assistant du téléphone : chaque demande et sa réponse sont ajoutées, puis les
 * messages précédents sont envoyés à l'IA avec la question en cours.
 */
internal object TvConversation {

    /** Même limite que l'assistant du téléphone : les 8 derniers messages précédents. */
    const val MAX_PREVIOUS_MESSAGES = PromptBuilder.MAX_HISTORY_MESSAGES

    /** Messages précédents à donner à l'IA : les plus récents, sans le prompt système. */
    fun previousForAi(turns: List<ChatTurn>): List<ChatTurn> =
        turns.filter { it.role == "user" || it.role == "assistant" }.takeLast(MAX_PREVIOUS_MESSAGES)

    /** Ajoute une demande et sa réponse à l'historique de l'écran TV. */
    fun withExchange(turns: List<ChatTurn>, userText: String, reply: String): List<ChatTurn> =
        turns + ChatTurn("user", userText) + ChatTurn("assistant", reply)

    /** Fil TV après un changement d'incognito : on repart d'une conversation vide. */
    fun afterIncognitoChange(
        turns: List<ChatTurn>,
        previousIncognito: Boolean,
        incognito: Boolean
    ): List<ChatTurn> = if (previousIncognito != incognito) emptyList() else turns

    /** Ajoute le message d'indisponibilité de la voix à la dernière réponse, une seule fois. */
    fun withTtsUnavailable(turns: List<ChatTurn>, suffix: String): List<ChatTurn> {
        if (suffix.isBlank()) return turns
        val index = turns.indexOfLast { it.role == "assistant" }
        if (index < 0) return turns
        val last = turns[index]
        if (last.content.contains(suffix)) return turns
        return turns.toMutableList().also { it[index] = last.copy(content = "${last.content}\n\n$suffix") }
    }

    /**
     * Historique envoyé à l'IA pour [text] : les échanges précédents (nom d'appel retiré
     * des messages utilisateur par [PromptBuilder.questionHistory]) puis la question en cours.
     */
    fun historyForAi(
        turns: List<ChatTurn>,
        text: String,
        aiName: String,
        wakeWord: String,
        appellations: String = "",
        sensitivity: Float = 0.5f
    ): List<ChatTurn> = PromptBuilder.questionHistory(
        previousForAi(turns), text, aiName, wakeWord, appellations, sensitivity
    )
}
