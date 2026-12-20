package com.harputoglu.orhun.service

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

/**
 * Synthèse vocale Android (voix du système). La vitesse et la hauteur permettent
 * de personnaliser la voix. Le texte lu reste sur l'appareil.
 * Des rappels optionnels donnent la position des mots lus (pour écrire le texte
 * en même temps que la voix) et la fin de la lecture.
 */
class SpeechService(
    context: Context,
    private val language: String = "fr",
    private val rate: Float = 1f,
    private val pitch: Float = 1f
) : TextToSpeech.OnInitListener {

    private val tts: TextToSpeech = TextToSpeech(context.applicationContext, this)
    private val main = Handler(Looper.getMainLooper())
    private var ready = false
    private var pendingText: String? = null
    private var pendingRange: ((Int) -> Unit)? = null
    private var pendingDone: (() -> Unit)? = null
    private var onRange: ((Int) -> Unit)? = null
    private var onDone: (() -> Unit)? = null

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            ready = true
            runCatching {
                tts.language = localeFor(language)
                tts.setSpeechRate(rate.coerceIn(0.5f, 2f))
                tts.setPitch(pitch.coerceIn(0.5f, 2f))
            }
            runCatching {
                tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {}

                    override fun onDone(utteranceId: String?) {
                        main.post { onDone?.invoke() }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        main.post { onDone?.invoke() }
                    }

                    override fun onRangeStart(utteranceId: String?, start: Int, end: Int, frame: Int) {
                        main.post { onRange?.invoke(end) }
                    }
                })
            }
            pendingText?.let { text ->
                val range = pendingRange
                val done = pendingDone
                pendingText = null
                pendingRange = null
                pendingDone = null
                speak(text, range, done)
            }
        }
    }

    /**
     * Lit [text] à voix haute. [onRange] reçoit la position de fin du segment lu
     * (nombre de caractères), [onDone] est appelé à la fin de la lecture.
     */
    fun speak(
        text: String,
        onRange: ((Int) -> Unit)? = null,
        onDone: (() -> Unit)? = null
    ) {
        if (text.isBlank()) return
        this.onRange = onRange
        this.onDone = onDone
        if (ready) {
            runCatching { tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, UTTERANCE_ID) }
        } else {
            pendingText = text
            pendingRange = onRange
            pendingDone = onDone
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
        private const val UTTERANCE_ID = "orhun"

        fun localeFor(language: String): Locale = when (language) {
            "en" -> Locale.ENGLISH
            "tr" -> Locale("tr", "TR")
            else -> Locale.FRENCH
        }
    }
}
