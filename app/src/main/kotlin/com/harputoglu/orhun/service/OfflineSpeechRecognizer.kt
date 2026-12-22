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
    private val onPcm: ((ShortArray, Int) -> Unit)? = null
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
            var done = false
            while (running && !done) {
                val n = rec.read(buffer, 0, buffer.size)
                if (n <= 0) continue
                if (gain != 1f) {
                    val g = gain.coerceIn(1f, 4f)
                    for (i in 0 until n) {
                        val scaled = (buffer[i].toFloat() * g).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                        buffer[i] = scaled.toShort()
                    }
                }
                runCatching { onPcm?.invoke(buffer, n) }
                if (recognizer.acceptWaveForm(buffer, n)) {
                    val text = JSONObject(recognizer.result).optString("text").trim()
                    if (text.isNotEmpty()) {
                        onResult(text)
                        done = true
                    }
                } else {
                    val now = SystemClock.elapsedRealtime()
                    if (now - lastPartial >= 250) {
                        lastPartial = now
                        val partial = JSONObject(recognizer.partialResult).optString("partial").trim()
                        onPartial(partial)
                    }
                }
            }
            if (running && !done) {
                val text = JSONObject(recognizer.finalResult).optString("text").trim()
                if (text.isNotEmpty()) onResult(text) else onPartial("")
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
