package com.harputoglu.orhun.service

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.SystemClock
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import java.util.concurrent.ConcurrentHashMap

/**
 * Reconnaissance vocale hors ligne (Vosk). Capture le micro en 16 kHz mono,
 * puis renvoie le texte reconnu. Aucune donnée ne quitte l'appareil.
 *
 * Le modèle est chargé une fois puis réutilisé. La capture démarre avant le
 * chargement du modèle et l'écoute continue après le premier segment reconnu,
 * jusqu'à un vrai silence ou la durée maximale.
 */
class OfflineSpeechRecognizer(
    private val modelPath: String,
    private val onPartial: (String) -> Unit = {},
    private val onResult: (String) -> Unit,
    private val onError: (String) -> Unit = {},
    /** Gain appliqué aux échantillons captés (mode chuchotement : > 1f). */
    private val gain: Float = 1f,
    /** Reçoit une copie logique des échantillons PCM (16 kHz mono) pour l'analyse du locuteur. */
    private val onPcm: ((ShortArray, Int) -> Unit)? = null,
    /** Silence après une parole reconnue avant de rendre le texte final (0 = jamais). */
    private val silenceTimeoutMs: Long = 0L,
    /** Durée maximale d'écoute avant de rendre le texte final (0 = illimitée). */
    private val maxDurationMs: Long = 0L,
    /** Appelé quand l'écoute se termine sans aucun texte reconnu. */
    private val onEmpty: () -> Unit = {}
) {
    companion object {
        const val SAMPLE_RATE = 16000
        private const val VOICE_RMS = 250.0
        private val modelCache = ConcurrentHashMap<String, Model>()

        /** Charge le modèle une seule fois et le garde en mémoire pour les écoutes suivantes. */
        @Synchronized
        internal fun modelFor(path: String): Model =
            modelCache[path] ?: Model(path).also { modelCache[path] = it }

        /** Libère les modèles en cache (avant suppression ou remplacement d'un modèle). */
        @Synchronized
        fun clearModelCache() {
            modelCache.values.forEach { runCatching { it.close() } }
            modelCache.clear()
        }
    }

    @Volatile
    private var running = false
    private var thread: Thread? = null
    private var recorder: AudioRecord? = null

    fun start() {
        if (running) return
        running = true
        thread = Thread({ loop() }, "orhun-stt").also { it.start() }
    }

    /** Arrête la capture. Le résultat final éventuel est encore transmis. */
    fun stop() {
        running = false
        runCatching { recorder?.stop() }
    }

    /** Arrête la capture sans attendre de résultat. */
    fun cancel() {
        running = false
        runCatching { recorder?.stop() }
    }

    private fun joinSpace(first: String, second: String): String {
        val a = first.trim()
        val b = second.trim()
        return when {
            a.isEmpty() -> b
            b.isEmpty() -> a
            else -> "$a $b"
        }
    }

    @SuppressLint("MissingPermission")
    private fun loop() {
        var recognizer: Recognizer? = null
        try {
            val minBuf = AudioRecord.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            // Tampon plus grand pour garder les premiers mots pendant le chargement du modèle.
            val bufBytes = maxOf(minBuf, 32_000)
            val rec = AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufBytes
            )
            if (rec.state != AudioRecord.STATE_INITIALIZED) {
                onError("mic")
                return
            }
            recorder = rec
            rec.startRecording()
            val model = modelFor(modelPath)
            val activeRecognizer = Recognizer(model, SAMPLE_RATE.toFloat())
            recognizer = activeRecognizer
            val buffer = ShortArray(2048)
            var lastPartial = 0L
            val startedAt = SystemClock.elapsedRealtime()
            var lastVoiceAt = startedAt
            var partialText = ""
            var lastSegmentPartial = ""
            var accumulated = ""
            var heardSpeech = false
            var done = false
            while (running && !done) {
                val n = rec.read(buffer, 0, buffer.size)
                val now = SystemClock.elapsedRealtime()
                if (n <= 0) {
                    if (maxDurationMs > 0 && now - startedAt >= maxDurationMs) break
                    continue
                }
                if (gain != 1f) {
                    val g = gain.coerceIn(1f, 4f)
                    for (i in 0 until n) {
                        val scaled = (buffer[i].toFloat() * g).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                        buffer[i] = scaled.toShort()
                    }
                }
                // Niveau sonore : remet à zéro le compteur de silence quand la voix est présente.
                if (silenceTimeoutMs > 0) {
                    var sum = 0.0
                    for (i in 0 until n) {
                        val s = buffer[i].toDouble()
                        sum += s * s
                    }
                    val rms = kotlin.math.sqrt(sum / n)
                    if (rms >= VOICE_RMS) {
                        lastVoiceAt = now
                        heardSpeech = true
                    }
                }
                runCatching { onPcm?.invoke(buffer, n) }
                if (activeRecognizer.acceptWaveForm(buffer, n)) {
                    val text = JSONObject(activeRecognizer.result).optString("text").trim()
                    if (text.isNotEmpty()) {
                        // Segment terminé : on garde le texte et on continue la phrase.
                        accumulated = joinSpace(accumulated, text)
                        partialText = accumulated
                        lastSegmentPartial = ""
                        lastPartial = now
                        lastVoiceAt = now
                        heardSpeech = true
                        onPartial(accumulated)
                    }
                } else {
                    if (now - lastPartial >= 250) {
                        lastPartial = now
                        val partial = JSONObject(activeRecognizer.partialResult).optString("partial").trim()
                        partialText = joinSpace(accumulated, partial)
                        if (partial.isNotEmpty()) {
                            heardSpeech = true
                            if (partial != lastSegmentPartial) {
                                lastSegmentPartial = partial
                                lastVoiceAt = now
                            }
                        }
                        onPartial(partialText)
                    }
                }
                // Les délais s'appliquent aussi quand Vosk renvoie un résultat vide
                // (acceptWaveForm vrai sans texte), pas seulement dans la branche partielle.
                if (!done) {
                    if (silenceTimeoutMs > 0 && heardSpeech && now - lastVoiceAt >= silenceTimeoutMs) break
                    if (maxDurationMs > 0 && now - startedAt >= maxDurationMs) break
                }
            }
            if (running && !done) {
                val tail = JSONObject(activeRecognizer.finalResult).optString("text").trim()
                val text = joinSpace(accumulated, tail)
                if (text.isNotEmpty()) {
                    onResult(text)
                } else {
                    onPartial("")
                    onEmpty()
                }
            }
        } catch (e: Throwable) {
            if (running) onError(e.message ?: "stt")
        } finally {
            running = false
            runCatching { recorder?.stop() }
            runCatching { recorder?.release() }
            recorder = null
            runCatching { recognizer?.close() }
        }
    }
}
