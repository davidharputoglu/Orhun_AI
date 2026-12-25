package com.harputoglu.orhun.ui.tv

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.speech.RecognizerIntent
import com.harputoglu.orhun.R
import com.harputoglu.orhun.ai.ChatTurn
import com.harputoglu.orhun.ai.LlmEngine
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.service.SpeechService
import com.harputoglu.orhun.util.CommandRouter
import java.util.Locale

/**
 * Télécommande vocale Android TV : prépare l'intent de reconnaissance vocale
 * système, lit le texte reconnu (ou la requête d'un intent ASSIST / VOICE_COMMAND /
 * SEARCH), puis transmet la demande au routeur de commandes locales ou au modèle
 * local. La synthèse vocale de la réponse utilise [SpeechService] si l'option
 * « lire les réponses » est active.
 */
object TvVoiceRemote {

    const val ACTION_VOICE_COMMAND = "android.intent.action.VOICE_COMMAND"
    const val EXTRA_ASSIST_QUERY = "android.intent.extra.ASSIST_INPUT"
    const val EXTRA_QUERY = "android.speech.extra.QUERY"
    const val EXTRA_VOICE_QUERY = "query"

    /** Vrai si l'intent vient de la télécommande vocale ou d'une recherche vocale. */
    fun handlesIntent(intent: Intent?): Boolean {
        val action = intent?.action ?: return false
        return action == Intent.ACTION_ASSIST ||
            action == ACTION_VOICE_COMMAND ||
            action == Intent.ACTION_SEARCH ||
            action == RecognizerIntent.ACTION_RECOGNIZE_SPEECH
    }

    /** Extrait le texte déjà reconnu d'un intent entrant, ou null s'il faut écouter. */
    fun extractQuery(intent: Intent?): String? {
        if (intent == null) return null
        val results = intent.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
        val first = results?.firstOrNull()?.trim()
        if (!first.isNullOrEmpty()) return first
        val extras = listOf(
            Intent.EXTRA_TEXT,
            android.app.SearchManager.QUERY,
            EXTRA_QUERY,
            EXTRA_VOICE_QUERY,
            EXTRA_ASSIST_QUERY
        )
        for (key in extras) {
            val value = intent.getStringExtra(key)?.trim()
            if (!value.isNullOrEmpty()) return value
        }
        val charSequence = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()?.trim()
        return charSequence?.takeIf { it.isNotEmpty() }
    }

    /** Intent standard de reconnaissance vocale pour la télécommande / le micro. */
    fun recognitionIntent(context: Context, prompt: String, language: String = "fr"): Intent =
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            putExtra(RecognizerIntent.EXTRA_PROMPT, prompt)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, bcp47(language))
        }

    /** Texte reconnu retourné par l'activité système de reconnaissance vocale. */
    fun parseResult(resultCode: Int, data: Intent?): String? {
        if (resultCode != Activity.RESULT_OK || data == null) return null
        val results = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
        return results?.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() }
    }

    /**
     * Envoie [text] à l'assistant : commandes locales d'abord, puis modèle IA local.
     * Ne bloque jamais l'appelant : toute exception devient un message lisible.
     */
    suspend fun ask(context: Context, prefs: UserPreferences, text: String): String {
        val clean = text.trim()
        if (clean.isEmpty()) return ""
        val app = context.applicationContext
        val routed = runCatching { CommandRouter.handle(app, prefs, clean) }.getOrNull()
        if (!routed.isNullOrBlank()) return routed

        val model = runCatching { LlmEngine.installedModel(app) }.getOrNull()
            ?: return app.getString(R.string.tvx_no_model)
        if (!runCatching { LlmEngine.isInstalled(app, model) }.getOrDefault(false)) {
            return app.getString(R.string.tvx_error_no_model)
        }
        val result = runCatching {
            LlmEngine.generate(
                context = app,
                history = listOf(ChatTurn("user", clean)),
                maxTokens = prefs.aiMaxTokens,
                temperature = prefs.aiTemperature
            )
        }.getOrNull() ?: return app.getString(R.string.tvx_error_generic)

        val reply = result.text.trim()
        if (reply.isNotEmpty()) return reply
        return when (result.errorCode) {
            -2 -> app.getString(R.string.tvx_error_context)
            -20, -21, -22 -> app.getString(R.string.tvx_error_no_model)
            else -> app.getString(R.string.tvx_error_generic)
        }
    }

    /** Lit la réponse à voix haute si l'option est activée (sans stockage). */
    fun speak(context: Context, prefs: UserPreferences, text: String) {
        if (!prefs.speakReplies || text.isBlank()) return
        runCatching {
            val main = Handler(Looper.getMainLooper())
            main.post {
                runCatching {
                    val tts = SpeechService(
                        context.applicationContext,
                        prefs.uiLanguage,
                        prefs.voiceRate,
                        prefs.voicePitch,
                        voiceKey = prefs.ttsVoiceKey
                    )
                    tts.speak(text)
                    main.postDelayed({ runCatching { tts.shutdown() } }, 15_000)
                }
            }
        }
    }

    private fun bcp47(language: String): String = when (language.lowercase(Locale.ROOT)) {
        "fr" -> "fr-FR"
        "en" -> "en-US"
        "tr" -> "tr-TR"
        else -> Locale.forLanguageTag(language).toLanguageTag().ifBlank { "fr-FR" }
    }
}
