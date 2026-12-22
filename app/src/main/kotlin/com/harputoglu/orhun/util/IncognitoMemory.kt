package com.harputoglu.orhun.util

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Échange temporaire en mémoire pendant une session incognito. */
data class MemoryTurn(
    val sender: String,
    val message: String,
    val timestamp: Long = System.currentTimeMillis()
)

/**
 * Mémoire vive de la session incognito : questions, réponses et contexte de conversation.
 * Rien n'est écrit sur le disque ; tout est effacé à la fermeture, à la minuterie ou au Panic.
 */
object IncognitoMemory {

    private val _turns = MutableStateFlow<List<MemoryTurn>>(emptyList())
    val turns: StateFlow<List<MemoryTurn>> = _turns

    @Synchronized
    fun add(sender: String, message: String) {
        _turns.value = _turns.value + MemoryTurn(sender = sender, message = message)
    }

    fun snapshot(): List<MemoryTurn> = _turns.value

    fun clear() {
        _turns.value = emptyList()
    }
}
