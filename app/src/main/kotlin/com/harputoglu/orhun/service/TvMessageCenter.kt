package com.harputoglu.orhun.service

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Message texte reçu sur Android TV, affiché en plein écran par l'accueil Orhun TV. */
object TvMessageCenter {
    data class TvMessage(val id: Long, val text: String)

    private val _message = MutableStateFlow<TvMessage?>(null)
    val message: StateFlow<TvMessage?> = _message

    fun show(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        _message.value = TvMessage(System.nanoTime(), clean)
    }

    fun dismiss() {
        _message.value = null
    }
}
