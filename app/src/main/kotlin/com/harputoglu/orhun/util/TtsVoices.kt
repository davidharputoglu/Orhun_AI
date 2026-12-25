package com.harputoglu.orhun.util

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale

/** Voix de synthèse installée sur l'appareil et utilisable hors ligne. */
data class OfflineTtsVoice(
    val enginePackage: String,
    val engineLabel: String,
    val voiceName: String,
    val locale: Locale,
    val isDefaultEngineVoice: Boolean
) {
    val key: String get() = TtsVoices.encodeKey(enginePackage, voiceName)

    val label: String
        get() {
            val language = locale.displayName.replaceFirstChar {
                if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString()
            }
            val engine = if (isDefaultEngineVoice) "" else " (${engineLabel.ifBlank { enginePackage }})"
            return "$language · $voiceName$engine"
        }
}

/**
 * Liste les voix de synthèse hors ligne des moteurs TextToSpeech installés.
 * Aucune voix neuronale n'est téléchargée : la liste vient des moteurs Android.
 */
object TtsVoices {
    private const val KEY_SEPARATOR = "|"
    private const val PROBE_TIMEOUT_MS = 3_000L
    private const val ENGINE_TIMEOUT_MS = 2_500L
    private const val MAX_ENGINES = 6

    fun encodeKey(enginePackage: String, voiceName: String): String =
        enginePackage.trim() + KEY_SEPARATOR + voiceName.trim()

    fun parseKey(key: String): Pair<String, String>? {
        if (key.isBlank()) return null
        val index = key.indexOf(KEY_SEPARATOR)
        if (index <= 0 || index >= key.lastIndex) return null
        val engine = key.substring(0, index).trim()
        val voice = key.substring(index + 1).trim()
        if (engine.isEmpty() || voice.isEmpty()) return null
        return engine to voice
    }

    /** Liste toutes les voix hors ligne (sans réseau) des moteurs installés. */
    suspend fun listOffline(context: Context): List<OfflineTtsVoice> = withContext(Dispatchers.Main) {
        val app = context.applicationContext
        val (defaultEngine, engines) = probeEngines(app) ?: return@withContext emptyList()
        if (engines.isEmpty()) return@withContext emptyList()

        val out = ArrayList<OfflineTtsVoice>()
        val seen = HashSet<String>()
        for (engine in engines.take(MAX_ENGINES)) {
            val voices = voicesForEngine(app, engine.name)
            val engineLabel = engine.label.ifBlank { engine.name }
            for (voice in voices) {
                if (voice.isNetworkConnectionRequired) continue
                if (voice.name.isBlank()) continue
                val key = encodeKey(engine.name, voice.name)
                if (!seen.add(key)) continue
                out.add(
                    OfflineTtsVoice(
                        enginePackage = engine.name,
                        engineLabel = engineLabel,
                        voiceName = voice.name,
                        locale = voice.locale,
                        isDefaultEngineVoice = engine.name == defaultEngine
                    )
                )
            }
        }
        out.sortedWith(
            compareBy(
                { !it.isDefaultEngineVoice },
                { it.locale.language },
                { it.locale.country },
                { it.voiceName }
            )
        )
    }

    /** Interroge le moteur TTS par défaut ; libère toujours le moteur après usage. */
    private suspend fun probeEngines(app: Context): Pair<String?, List<TextToSpeech.EngineInfo>>? {
        var probe: TextToSpeech? = null
        try {
            val ready = CompletableDeferred<Pair<String?, List<TextToSpeech.EngineInfo>>>()
            probe = runCatching {
                TextToSpeech(app) { status ->
                    val engines = if (status == TextToSpeech.SUCCESS) {
                        runCatching { probe?.engines.orEmpty() }.getOrDefault(emptyList())
                    } else emptyList()
                    val defaultEngine = if (status == TextToSpeech.SUCCESS) {
                        runCatching { probe?.defaultEngine }.getOrNull()
                    } else null
                    ready.complete(defaultEngine to engines)
                }
            }.getOrNull() ?: return null
            return withTimeoutOrNull(PROBE_TIMEOUT_MS) { ready.await() }
        } finally {
            runCatching { probe?.shutdown() }
        }
    }

    /** Voix d'un moteur TTS ; libère toujours le moteur après usage. */
    private suspend fun voicesForEngine(app: Context, enginePackage: String): List<Voice> {
        var tts: TextToSpeech? = null
        try {
            val ready = CompletableDeferred<List<Voice>>()
            tts = runCatching {
                TextToSpeech(app, { status ->
                    val voices = if (status == TextToSpeech.SUCCESS) {
                        runCatching { tts?.voices?.toList().orEmpty() }.getOrDefault(emptyList())
                    } else emptyList()
                    ready.complete(voices)
                }, enginePackage)
            }.getOrNull() ?: return emptyList()
            return withTimeoutOrNull(ENGINE_TIMEOUT_MS) { ready.await() }.orEmpty()
        } finally {
            runCatching { tts?.shutdown() }
        }
    }
}
