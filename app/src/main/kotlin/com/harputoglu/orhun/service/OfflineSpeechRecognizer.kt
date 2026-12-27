package com.harputoglu.orhun.service

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.SystemClock
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer

/**
 * Reconnaissance vocale hors ligne (Vosk). Capture le micro en 16 kHz mono,
 * puis renvoie le texte reconnu. Aucune donnée ne quitte l'appareil.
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
    private companion object {
        const val SAMPLE_RATE = 16000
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

    @SuppressLint("MissingPermission")
    private fun loop() {
        var model: Model? = null
        var recognizer: Recognizer? = null
        try {
            model = Model(modelPath)
            recognizer = Recognizer(model, SAMPLE_RATE.toFloat())
            val minBuf = AudioRecord.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            val bufBytes = maxOf(minBuf, 8192)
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
            val buffer = ShortArray(2048)
            var lastPartial = 0L
            val startedAt = SystemClock.elapsedRealtime()
            var lastVoiceAt = startedAt
            var partialText = ""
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
                    if (rms >= 450.0) lastVoiceAt = now
                }
                runCatching { onPcm?.invoke(buffer, n) }
                if (recognizer.acceptWaveForm(buffer, n)) {
                    val text = JSONObject(recognizer.result).optString("text").trim()
                    if (text.isNotEmpty()) {
                        onResult(text)
                        done = true
                    }
                } else {
                    if (now - lastPartial >= 250) {
                        lastPartial = now
                        partialText = JSONObject(recognizer.partialResult).optString("partial").trim()
                        onPartial(partialText)
                    }
                }
                // Les délais s'appliquent aussi quand Vosk renvoie un résultat vide
                // (acceptWaveForm vrai sans texte), pas seulement dans la branche partielle.
                if (!done) {
                    if (silenceTimeoutMs > 0 && partialText.isNotEmpty() && now - lastVoiceAt >= silenceTimeoutMs) break
                    if (maxDurationMs > 0 && now - startedAt >= maxDurationMs) break
                }
            }
            if (running && !done) {
                val text = JSONObject(recognizer.finalResult).optString("text").trim()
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
            runCatching { model?.close() }
        }
    }
}
