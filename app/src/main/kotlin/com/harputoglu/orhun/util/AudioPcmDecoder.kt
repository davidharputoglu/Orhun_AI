package com.harputoglu.orhun.util

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaRecorder
import android.net.Uri
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.min
import kotlin.math.roundToInt

/** Échantillons PCM 16 bits mono. */
data class PcmData(val samples: ShortArray, val sampleRate: Int) {
    val durationMs: Long get() = if (sampleRate > 0) samples.size * 1000L / sampleRate else 0L
}

/**
 * Décode un fichier audio (MP3, WAV, M4A, FLAC, OGG) en PCM 16 bits mono 16 kHz,
 * hors ligne et sans dépendance externe, avec MediaExtractor + MediaCodec.
 */
object AudioPcmDecoder {

    const val TARGET_SAMPLE_RATE = 16000

    /** Décode [uri] en PCM mono 16 kHz, limité à [maxDurationMs]. Retourne null en cas d'échec. */
    fun decode(
        context: Context,
        uri: Uri,
        targetSampleRate: Int = TARGET_SAMPLE_RATE,
        maxDurationMs: Long = 15 * 60 * 1000L
    ): PcmData? {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        return try {
            extractor.setDataSource(context, uri, null)
            var trackIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    trackIndex = i
                    format = f
                    break
                }
            }
            val trackFormat = format ?: return null
            if (trackIndex < 0) return null
            extractor.selectTrack(trackIndex)

            val mime = trackFormat.getString(MediaFormat.KEY_MIME) ?: return null
            val activeCodec = MediaCodec.createDecoderByType(mime)
            codec = activeCodec
            activeCodec.configure(trackFormat, null, null, 0)
            activeCodec.start()

            var sourceRate = trackFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = trackFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
            var encoding = if (trackFormat.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                trackFormat.getInteger(MediaFormat.KEY_PCM_ENCODING)
            } else {
                AudioFormat.ENCODING_PCM_16BIT
            }
            val builder = ShortBuilder(16384)
            val info = MediaCodec.BufferInfo()
            val maxInput = runCatching {
                if (trackFormat.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                    maxOf(64 * 1024, trackFormat.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE))
                } else 64 * 1024
            }.getOrDefault(64 * 1024)

            var inputDone = false
            var outputDone = false
            while (!outputDone) {
                if (!inputDone) {
                    val inIndex = activeCodec.dequeueInputBuffer(10_000)
                    if (inIndex >= 0) {
                        val input = activeCodec.getInputBuffer(inIndex)
                        if (input == null) {
                            activeCodec.queueInputBuffer(inIndex, 0, 0, 0, 0)
                        } else {
                            input.clear()
                            val size = extractor.readSampleData(input, 0)
                            if (size < 0) {
                                activeCodec.queueInputBuffer(inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                activeCodec.queueInputBuffer(inIndex, 0, size.coerceAtMost(maxInput), extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }
                }
                val outIndex = activeCodec.dequeueOutputBuffer(info, 10_000)
                when {
                    outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFormat = activeCodec.outputFormat
                        sourceRate = outFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(1)
                        channels = outFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                        encoding = if (outFormat.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                            outFormat.getInteger(MediaFormat.KEY_PCM_ENCODING)
                        } else {
                            AudioFormat.ENCODING_PCM_16BIT
                        }
                    }
                    outIndex >= 0 -> {
                        val out = activeCodec.getOutputBuffer(outIndex)
                        if (out != null && info.size > 0) {
                            out.position(info.offset)
                            out.limit(info.offset + info.size)
                            val chunk = ByteArray(info.size)
                            out.get(chunk)
                            appendChunk(builder, chunk, channels, encoding)
                        }
                        activeCodec.releaseOutputBuffer(outIndex, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) outputDone = true
                        if (builder.size >= maxDurationMs * sourceRate / 1000L) outputDone = true
                    }
                }
            }
            val mono = downmixToMono(builder.toArray(), channels)
            val resampled = resampleLinear(mono, sourceRate, targetSampleRate)
            PcmData(resampled, targetSampleRate)
        } catch (e: Throwable) {
            null
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    /** Décode un WAV PCM 16 bits contenu dans [bytes] (fonction pure, testable). */
    fun decodeWav(bytes: ByteArray): PcmData? {
        if (bytes.size < 44) return null
        if (bytes[0] != 'R'.code.toByte() || bytes[1] != 'I'.code.toByte() ||
            bytes[2] != 'F'.code.toByte() || bytes[3] != 'F'.code.toByte()
        ) return null
        if (bytes[8] != 'W'.code.toByte() || bytes[9] != 'A'.code.toByte() ||
            bytes[10] != 'V'.code.toByte() || bytes[11] != 'E'.code.toByte()
        ) return null
        var offset = 12
        var channels = 1
        var sampleRate = 16000
        var bits = 16
        var audioFormat = 1
        var dataOffset = -1
        var dataSize = 0
        while (offset + 8 <= bytes.size) {
            val id = String(bytes, offset, 4, Charsets.US_ASCII)
            val size = intLe(bytes, offset + 4)
            val body = offset + 8
            if (id == "fmt " && size >= 16 && body + 16 <= bytes.size) {
                audioFormat = shortLe(bytes, body).toInt() and 0xFFFF
                channels = (shortLe(bytes, body + 2).toInt() and 0xFFFF).coerceAtLeast(1)
                sampleRate = intLe(bytes, body + 4).coerceAtLeast(1)
                bits = (shortLe(bytes, body + 14).toInt() and 0xFFFF)
            } else if (id == "data" && body <= bytes.size) {
                dataOffset = body
                dataSize = min(size, bytes.size - body)
                break
            }
            offset = body + size + (size and 1)
        }
        if (audioFormat != 1 || bits != 16 || dataOffset < 0 || dataSize <= 0) return null
        val sampleBytes = min(dataSize, bytes.size - dataOffset)
        val shorts = pcm16LittleEndianToShorts(bytes, dataOffset, sampleBytes)
        return PcmData(downmixToMono(shorts, channels), sampleRate)
    }

    /** Convertit des octets PCM 16 bits little-endian en ShortArray. */
    fun pcm16LittleEndianToShorts(bytes: ByteArray, offset: Int = 0, length: Int = bytes.size - offset): ShortArray {
        val count = min(length, bytes.size - offset).coerceAtLeast(0) / 2
        val out = ShortArray(count)
        for (i in 0 until count) {
            val lo = bytes[offset + i * 2].toInt() and 0xFF
            val hi = bytes[offset + i * 2 + 1].toInt()
            out[i] = ((hi shl 8) or lo).toShort()
        }
        return out
    }

    /** Réduit des échantillons entrelacés (N canaux) en mono par moyenne. */
    fun downmixToMono(interleaved: ShortArray, channels: Int): ShortArray {
        val ch = channels.coerceAtLeast(1)
        if (ch == 1) return interleaved
        val frames = interleaved.size / ch
        val out = ShortArray(frames)
        for (i in 0 until frames) {
            var sum = 0
            for (c in 0 until ch) sum += interleaved[i * ch + c]
            out[i] = (sum / ch).toShort()
        }
        return out
    }

    /** Rééchantillonnage linéaire simple (par exemple 44,1 kHz vers 16 kHz). */
    fun resampleLinear(samples: ShortArray, fromRate: Int, toRate: Int): ShortArray {
        if (samples.isEmpty() || fromRate <= 0 || toRate <= 0 || fromRate == toRate) return samples
        val targetLength = (samples.size.toLong() * toRate / fromRate).toInt().coerceAtLeast(1)
        val out = ShortArray(targetLength)
        val ratio = fromRate.toDouble() / toRate.toDouble()
        for (i in 0 until targetLength) {
            val pos = i * ratio
            val index = pos.toInt()
            val frac = pos - index
            val a = samples[index.coerceIn(0, samples.lastIndex)].toDouble()
            val b = samples[(index + 1).coerceIn(0, samples.lastIndex)].toDouble()
            out[i] = (a + (b - a) * frac).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return out
    }

    private fun appendChunk(builder: ShortBuilder, chunk: ByteArray, channels: Int, encoding: Int) {
        if (encoding == AudioFormat.ENCODING_PCM_FLOAT) {
            val count = chunk.size / 4
            val floats = FloatArray(count)
            ByteBuffer.wrap(chunk).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().get(floats)
            val ch = channels.coerceAtLeast(1)
            val frames = count / ch
            for (i in 0 until frames) {
                var sum = 0f
                for (c in 0 until ch) sum += floats[i * ch + c]
                val v = (sum / ch * 32767f).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                builder.add(v.toShort())
            }
        } else {
            val shorts = pcm16LittleEndianToShorts(chunk)
            val ch = channels.coerceAtLeast(1)
            if (ch == 1) {
                builder.add(shorts, 0, shorts.size)
            } else {
                val frames = shorts.size / ch
                for (i in 0 until frames) {
                    var sum = 0
                    for (c in 0 until ch) sum += shorts[i * ch + c]
                    builder.add((sum / ch).toShort())
                }
            }
        }
    }

    private fun intLe(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 3].toInt() and 0xFF) shl 24)

    private fun shortLe(bytes: ByteArray, offset: Int): Short =
        ((bytes[offset].toInt() and 0xFF) or ((bytes[offset + 1].toInt() and 0xFF) shl 8)).toShort()
}

/** Tableau de shorts extensible, sans boxe. */
class ShortBuilder(initialCapacity: Int = 4096) {
    private var data = ShortArray(initialCapacity.coerceAtLeast(16))
    var size: Int = 0
        private set

    fun add(value: Short) {
        ensure(size + 1)
        data[size++] = value
    }

    fun add(values: ShortArray, offset: Int = 0, length: Int = values.size - offset) {
        if (length <= 0) return
        ensure(size + length)
        System.arraycopy(values, offset, data, size, length)
        size += length
    }

    fun toArray(): ShortArray = data.copyOf(size)

    fun clear() {
        size = 0
    }

    private fun ensure(needed: Int) {
        if (needed <= data.size) return
        var next = data.size
        while (next < needed) next *= 2
        data = data.copyOf(next)
    }
}

/**
 * Enregistreur micro simple hors ligne (PCM 16 bits mono, 16 kHz).
 * L'appelant vérifie la permission RECORD_AUDIO avant [start].
 */
class LivePcmRecorder(
    private val sampleRate: Int = 16000,
    private val maxDurationMs: Long = 10 * 60 * 1000L,
    private val source: Int = MediaRecorder.AudioSource.VOICE_RECOGNITION
) {
    @Volatile
    var error: String? = null
        private set

    @Volatile
    private var running = false
    private var thread: Thread? = null
    private var recorder: AudioRecord? = null
    private val builder = ShortBuilder(16384)

    val isRecording: Boolean get() = running

    fun start(): Boolean {
        if (running) return false
        error = null
        builder.clear()
        running = true
        thread = Thread({ loop() }, "orhun-pcm-rec").also { it.start() }
        return true
    }

    /** Arrête l'enregistrement et retourne les échantillons captés. */
    fun stop(): ShortArray {
        running = false
        runCatching { recorder?.stop() }
        runCatching { thread?.join(2500) }
        runCatching { recorder?.release() }
        recorder = null
        thread = null
        return builder.toArray()
    }

    fun cancel() {
        running = false
        runCatching { recorder?.stop() }
        runCatching { thread?.join(1500) }
        runCatching { recorder?.release() }
        recorder = null
        thread = null
        builder.clear()
    }

    @SuppressLint("MissingPermission")
    private fun loop() {
        try {
            val minBuf = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            if (minBuf <= 0) {
                error = "mic"
                running = false
                return
            }
            val rec = AudioRecord(
                source,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                maxOf(minBuf, 4096)
            )
            if (rec.state != AudioRecord.STATE_INITIALIZED) {
                error = "mic"
                runCatching { rec.release() }
                running = false
                return
            }
            recorder = rec
            rec.startRecording()
            val buffer = ShortArray(2048)
            val maxSamples = (sampleRate.toLong() * maxDurationMs / 1000L).toInt().coerceAtLeast(1)
            while (running && builder.size < maxSamples) {
                val n = rec.read(buffer, 0, buffer.size)
                if (n <= 0) continue
                val take = min(n, maxSamples - builder.size)
                builder.add(buffer, 0, take)
            }
        } catch (e: Throwable) {
            error = e.message ?: "mic"
        } finally {
            running = false
            runCatching { recorder?.stop() }
            runCatching { recorder?.release() }
            recorder = null
        }
    }
}
