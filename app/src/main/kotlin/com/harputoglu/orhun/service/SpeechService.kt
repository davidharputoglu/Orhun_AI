package com.harputoglu.orhun.service

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale

/**
 * Synthèse vocale Android (voix du système). La vitesse et la hauteur permettent
 * de personnaliser la voix. Le texte lu reste sur l'appareil.
 */
class SpeechService(
    context: Context,
    private val language: String = "fr",
    private val rate: Float = 1f,
    private val pitch: Float = 1f
) : TextToSpeech.OnInitListener {

    private val tts: TextToSpeech = TextToSpeech(context.applicationContext, this)
    private var ready = false
    private var pending: String? = null

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            ready = true
            runCatching {
                tts.language = localeFor(language)
                tts.setSpeechRate(rate.coerceIn(0.5f, 2f))
                tts.setPitch(pitch.coerceIn(0.5f, 2f))
            }
            pending?.let { text ->
                pending = null
                tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "orhun")
            }
        }
    }

    fun speak(text: String) {
        if (text.isBlank()) return
        if (ready) {
            runCatching { tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "orhun") }
        } else {
            pending = text
        }
    }

    fun setLanguage(locale: Locale) {
        if (ready) runCatching { tts.language = locale }
    }

    fun stop() {
        runCatching { tts.stop() }
    }

    fun shutdown() {
        runCatching {
            tts.stop()
            tts.shutdown()
        }
    }

    companion object {
        fun localeFor(language: String): Locale = when (language) {
            "en" -> Locale.ENGLISH
            "tr" -> Locale("tr", "TR")
            else -> Locale.FRENCH
        }
    }
}
