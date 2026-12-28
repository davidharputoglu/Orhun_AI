package com.harputoglu.orhun.service

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.util.TtsVoices
import com.harputoglu.orhun.util.VoiceProfileStore
import com.harputoglu.orhun.util.VoiceTuning
import java.util.Locale
import kotlin.math.max

/**
 * Synthèse vocale Android (voix du système). La vitesse et la hauteur permettent
 * de personnaliser la voix. Le texte lu reste sur l'appareil.
 * Des rappels optionnels donnent la position des mots lus (pour écrire le texte
 * en même temps que la voix) et la fin de la lecture.
 *
 * Un [tuning] optionnel (issu d'un profil vocal local) ajuste la hauteur et la vitesse
 * de la voix système pour se rapprocher de la voix analysée.
 * [voiceKey] permet de choisir une voix hors ligne précise (moteur | nom de voix).
 */
class SpeechService(
    context: Context,
    private val language: String = "fr",
    private val rate: Float = 1f,
    private val pitch: Float = 1f,
    private val tuning: VoiceTuning? = null,
    private val voiceKey: String = "",
    private val onUnavailable: (() -> Unit)? = null
) : TextToSpeech.OnInitListener {

    private val appContext: Context = context.applicationContext
    private val enginePackage: String? = TtsVoices.parseKey(voiceKey)?.first?.takeIf { it.isNotBlank() }
    private val main = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = createTts(enginePackage)
    private var ready = false
    private var released = false
    private var retriedDefaultEngine = false
    private var unavailableNotified = false

    init {
        if (tts == null) main.post { notifyUnavailable() }
    }
    private var pendingText: String? = null
    private var pendingRange: ((Int) -> Unit)? = null
    private var pendingDone: (() -> Unit)? = null
    private var onRange: ((Int) -> Unit)? = null
    private var onDone: (() -> Unit)? = null

    private fun createTts(engine: String?): TextToSpeech? = runCatching {
        if (engine.isNullOrBlank()) {
            TextToSpeech(appContext, this)
        } else {
            runCatching { TextToSpeech(appContext, this, engine) }
                .getOrElse { TextToSpeech(appContext, this) }
        }
    }.getOrNull()

    override fun onInit(status: Int) {
        if (released) return
        if (status != TextToSpeech.SUCCESS) {
            // Le moteur choisi a échoué : on retente une fois avec le moteur par défaut.
            if (!retriedDefaultEngine && enginePackage != null) {
                retriedDefaultEngine = true
                runCatching { tts?.shutdown() }
                tts = createTts(null)
                if (tts == null) notifyUnavailable()
                return
            }
            ready = false
            pendingText = null
            pendingRange = null
            pendingDone = null
            notifyUnavailable()
            return
        }
        ready = true
        val engine = tts ?: return
        val languageOk = runCatching { applyLanguageAndVoice(engine) }.getOrDefault(false)
        if (!languageOk) notifyUnavailable()
        runCatching {
            engine.setSpeechRate(effectiveRate())
            engine.setPitch(effectivePitch())
        }
        runCatching {
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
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

    private fun applyLanguageAndVoice(engine: TextToSpeech): Boolean {
        val wanted = localeFor(language)
        var result = runCatching { engine.setLanguage(wanted) }
            .getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
            result = runCatching { engine.setLanguage(Locale.getDefault()) }
                .getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                result = runCatching { engine.setLanguage(Locale.US) }
                    .getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
            }
        }
        val selected = selectedVoice(engine)
        if (selected != null) {
            runCatching { engine.voice = selected }
        }
        return result != TextToSpeech.LANG_MISSING_DATA && result != TextToSpeech.LANG_NOT_SUPPORTED
    }

    private fun selectedVoice(engine: TextToSpeech): Voice? {
        val parsed = TtsVoices.parseKey(voiceKey) ?: return null
        val voices = runCatching { engine.voices }.getOrNull().orEmpty()
        return voices.firstOrNull { it.name == parsed.second && !it.isNetworkConnectionRequired }
    }

    private fun notifyUnavailable() {
        val callback = onUnavailable ?: return
        main.post {
            if (!unavailableNotified) {
                unavailableNotified = true
                runCatching { callback() }
            }
        }
    }

    private fun effectiveRate(): Float =
        (rate * (tuning?.rate ?: 1f)).coerceIn(0.5f, 2f)

    private fun effectivePitch(): Float =
        (pitch * (tuning?.pitch ?: 1f)).coerceIn(0.5f, 2f)

    /**
     * Lit [text] à voix haute. [onRange] reçoit la position de fin du segment lu
     * (nombre de caractères), [onDone] est appelé à la fin de la lecture.
     */
    fun speak(
        text: String,
        onRange: ((Int) -> Unit)? = null,
        onDone: (() -> Unit)? = null
    ) {
        if (text.isBlank() || released || tuning?.pitch?.isFinite() == false) return
        this.onRange = onRange
        this.onDone = onDone
        val engine = tts
        if (ready && engine != null) {
            val result = runCatching {
                engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, UTTERANCE_ID)
            }.getOrDefault(TextToSpeech.ERROR)
            if (result == TextToSpeech.ERROR) notifyUnavailable()
        } else if (!released && tts != null) {
            pendingText = text
            pendingRange = onRange
            pendingDone = onDone
        } else if (!released) {
            notifyUnavailable()
        }
    }

    fun setLanguage(locale: Locale) {
        if (ready && !released) runCatching { tts?.language = locale }
    }

    fun stop() {
        runCatching { tts?.stop() }
    }

    @Synchronized
    fun shutdown() {
        if (released) return
        released = true
        pendingText = null
        pendingRange = null
        pendingDone = null
        ready = false
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
    }

    companion object {
        private const val UTTERANCE_ID = "orhun"

        /**
         * Lit [text] avec le profil vocal actif du profil utilisateur (ou la voix système
         * si aucun profil n'est actif). Le moteur est libéré à la fin de la lecture.
         */
        fun speakWithActiveVoice(
            context: Context,
            text: String,
            prefs: UserPreferences,
            onRange: ((Int) -> Unit)? = null,
            onDone: (() -> Unit)? = null,
            onUnavailable: (() -> Unit)? = null
        ): Boolean {
            val profile = runCatching { VoiceProfileStore.activeProfile(context) }.getOrNull()
            val tuning = profile?.let { VoiceProfileStore.tuningFor(it.signature) }
            return speakWithTuning(context, text, prefs, tuning, onRange, onDone, onUnavailable)
        }

        /** Lit [text] avec un réglage vocal explicite (par exemple pour tester un profil). */
        fun speakWithTuning(
            context: Context,
            text: String,
            prefs: UserPreferences,
            tuning: VoiceTuning?,
            onRange: ((Int) -> Unit)? = null,
            onDone: (() -> Unit)? = null,
            onUnavailable: (() -> Unit)? = null
        ): Boolean {
            if (text.isBlank()) return false
            val service = SpeechService(
                context.applicationContext,
                prefs.uiLanguage,
                prefs.voiceRate,
                prefs.voicePitch,
                tuning,
                prefs.ttsVoiceKey,
                onUnavailable
            )
            service.speak(text, onRange) {
                service.shutdown()
                onDone?.invoke()
            }
            // Filet de sécurité : libère le moteur si le rappel de fin n'arrive pas.
            Handler(Looper.getMainLooper()).postDelayed(
                { service.shutdown() },
                max(15_000L, 120L * text.length)
            )
            return true
        }

        fun localeFor(language: String): Locale = when (language) {
            "fr" -> Locale.FRENCH
            "en" -> Locale.ENGLISH
            "tr" -> Locale("tr", "TR")
            else -> {
                val tag = language.trim()
                if (tag.length in 2..8) {
                    runCatching { Locale.forLanguageTag(tag) }.getOrNull()
                        ?.takeIf { it.language.isNotBlank() && it.language != "und" }
                        ?: Locale.FRENCH
                } else {
                    Locale.FRENCH
                }
            }
        }
    }
}
