package com.harputoglu.orhun.util

import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

private const val FRAME_SIZE = 256
private const val MIN_RMS = 0.012f
private const val MIN_CORRELATION = 0.52f
private const val MIN_PITCH_HZ = 60f
private const val MAX_PITCH_HZ = 400f
private const val ANALYSIS_STRIDE = 2
private const val MAX_CENTROID_FRAMES = 240

/**
 * Signature vocale locale (aucune donnée ne quitte l'appareil).
 * Elle décrit la hauteur, la stabilité et la couleur de la voix, sans conserver l'audio.
 */
data class VoiceSignature(
    /** Nombre de trames voisées analysées. */
    val frames: Int = 0,
    /** Nombre total de trames analysées (voisées ou non). */
    val totalFrames: Int = 0,
    val durationMs: Long = 0L,
    val pitchMeanHz: Float = 0f,
    val pitchStdHz: Float = 0f,
    val pitchMinHz: Float = 0f,
    val pitchMaxHz: Float = 0f,
    /** Variation moyenne entre deux hauteurs consécutives, en fraction de la hauteur moyenne. */
    val jitter: Float = 0f,
    val centroidHz: Float = 0f,
    val rms: Float = 0f,
    val voicedRatio: Float = 0f
) {
    val isUsable: Boolean get() = frames > 0 && pitchMeanHz in 50f..500f
}

/**
 * Analyse pure et légère de la voix : hauteur F0 par autocorrélation, jitter,
 * centroïde spectral simplifié (DFT limitée), énergie et taux de voisement.
 * Fonctionne sur des échantillons PCM 16 bits mono, sans dépendance Android.
 */
object VoiceAnalyzer {

    /** Analyse complète d'un enregistrement PCM 16 bits mono. */
    fun analyze(samples: ShortArray, sampleRate: Int = 16000): VoiceSignature =
        VoiceAccumulator(sampleRate).apply { add(samples, 0, samples.size) }.finish()

    /** Fusionne plusieurs signatures (par exemple 5 à 10 échantillons du même locuteur). */
    fun merge(signatures: List<VoiceSignature>): VoiceSignature {
        val valid = signatures.filter { it.isUsable }
        if (valid.isEmpty()) return VoiceSignature()
        val voiced = valid.sumOf { it.frames }.coerceAtLeast(1)
        val totalFrames = valid.sumOf { it.totalFrames }
        val duration = valid.sumOf { it.durationMs }
        val meanPitch = valid.sumOf { (it.pitchMeanHz * it.frames).toDouble() } / voiced
        val variance = valid.sumOf {
            it.frames.toDouble() * (it.pitchStdHz.toDouble().pow(2) + (it.pitchMeanHz - meanPitch).pow(2))
        } / voiced
        val meanCentroid = valid.filter { it.centroidHz > 0f }.let { list ->
            val frames = list.sumOf { it.frames }.coerceAtLeast(1)
            if (list.isEmpty()) 0f else (list.sumOf { (it.centroidHz * it.frames).toDouble() } / frames).toFloat()
        }
        val meanJitter = valid.sumOf { (it.jitter * it.frames).toDouble() } / voiced
        val meanRms = valid.sumOf { (it.rms * it.frames).toDouble() } / voiced
        return VoiceSignature(
            frames = valid.sumOf { it.frames },
            totalFrames = totalFrames,
            durationMs = duration,
            pitchMeanHz = meanPitch.toFloat(),
            pitchStdHz = sqrt(max(0.0, variance)).toFloat(),
            pitchMinHz = valid.minOf { it.pitchMinHz },
            pitchMaxHz = valid.maxOf { it.pitchMaxHz },
            jitter = meanJitter.toFloat(),
            centroidHz = meanCentroid,
            rms = meanRms.toFloat(),
            voicedRatio = if (totalFrames > 0) (valid.sumOf { it.frames }.toFloat() / totalFrames) else 0f
        )
    }

    /** Similarité entre deux signatures, de 0 (très différent) à 1 (très proche). */
    fun similarity(a: VoiceSignature, b: VoiceSignature): Float {
        if (!a.isUsable || !b.isUsable) return 0f
        val semitones = abs(12.0 * log2(a.pitchMeanHz.toDouble() / b.pitchMeanHz.toDouble())).toFloat()
        val pitchScore = (1f - semitones / 4.5f).coerceIn(0f, 1f)
        val centroidScore = (1f - abs(a.centroidHz - b.centroidHz) / 1500f).coerceIn(0f, 1f)
        val spread = abs(a.pitchStdHz - b.pitchStdHz) / max(25f, max(a.pitchStdHz, b.pitchStdHz))
        val spreadScore = (1f - spread).coerceIn(0f, 1f)
        val voicingScore = (1f - abs(a.voicedRatio - b.voicedRatio)).coerceIn(0f, 1f)
        return (0.58f * pitchScore + 0.22f * centroidScore + 0.12f * spreadScore + 0.08f * voicingScore)
            .coerceIn(0f, 1f)
    }

    /** Vrai si [candidate] semble prononcée par le même locuteur que [reference]. */
    fun isSameSpeaker(
        reference: VoiceSignature,
        candidate: VoiceSignature,
        threshold: Float = 0.60f
    ): Boolean {
        if (!reference.isUsable) return true
        if (!candidate.isUsable || candidate.frames < 2) return false
        return similarity(reference, candidate) >= threshold.coerceIn(0.3f, 0.95f)
    }

    fun toJson(signature: VoiceSignature): String = JSONObject()
        .put("v", 1)
        .put("frames", signature.frames)
        .put("totalFrames", signature.totalFrames)
        .put("durationMs", signature.durationMs)
        .put("pitchMeanHz", signature.pitchMeanHz.toDouble())
        .put("pitchStdHz", signature.pitchStdHz.toDouble())
        .put("pitchMinHz", signature.pitchMinHz.toDouble())
        .put("pitchMaxHz", signature.pitchMaxHz.toDouble())
        .put("jitter", signature.jitter.toDouble())
        .put("centroidHz", signature.centroidHz.toDouble())
        .put("rms", signature.rms.toDouble())
        .put("voicedRatio", signature.voicedRatio.toDouble())
        .toString()

    fun fromJson(json: String): VoiceSignature? = runCatching {
        val o = JSONObject(json)
        VoiceSignature(
            frames = o.optInt("frames", 0),
            totalFrames = o.optInt("totalFrames", 0),
            durationMs = o.optLong("durationMs", 0L),
            pitchMeanHz = o.optDouble("pitchMeanHz", 0.0).toFloat(),
            pitchStdHz = o.optDouble("pitchStdHz", 0.0).toFloat(),
            pitchMinHz = o.optDouble("pitchMinHz", 0.0).toFloat(),
            pitchMaxHz = o.optDouble("pitchMaxHz", 0.0).toFloat(),
            jitter = o.optDouble("jitter", 0.0).toFloat(),
            centroidHz = o.optDouble("centroidHz", 0.0).toFloat(),
            rms = o.optDouble("rms", 0.0).toFloat(),
            voicedRatio = o.optDouble("voicedRatio", 0.0).toFloat()
        )
    }.getOrNull()
}

/**
 * Accumulateur incrémental pour analyser un long enregistrement (5 à 10 minutes)
 * sans bloquer ni stocker de copies intermédiaires de l'audio.
 */
class VoiceAccumulator(private val sampleRate: Int = 16000) {

    private val decoder = max(1, sampleRate / 8000)
    private val downRate = max(1000, sampleRate / decoder)
    private val frame = FloatArray(FRAME_SIZE)
    private var fill = 0
    private var downSum = 0f
    private var downCount = 0
    private var inputSamples = 0L
    private var analyzedFrames = 0
    private var voicedFrames = 0
    private var rmsSum = 0.0
    private val pitches = ArrayList<Float>()
    private val centroids = ArrayList<Float>()
    private val minLag = max(2, (downRate / 400.0).toInt())
    private val maxLag = (downRate / 60.0).toInt()

    private companion object {
        val HANN = DoubleArray(FRAME_SIZE) {
            0.5 - 0.5 * Math.cos(2.0 * Math.PI * it / (FRAME_SIZE - 1))
        }
    }

    /** Ajoute [length] échantillons PCM 16 bits à partir de [offset]. */
    fun add(samples: ShortArray, offset: Int = 0, length: Int = samples.size - offset) {
        if (length <= 0) return
        val end = min(samples.size, offset + max(0, length))
        var i = offset
        while (i < end) {
            inputSamples++
            downSum += samples[i] / 32768f
            downCount++
            i++
            if (downCount >= decoder) {
                pushDownsampled(downSum / downCount)
                downSum = 0f
                downCount = 0
            }
        }
    }

    /** Remet l'accumulateur à zéro (utile après un rejet de locuteur). */
    fun reset() {
        fill = 0
        downSum = 0f
        downCount = 0
        inputSamples = 0L
        analyzedFrames = 0
        voicedFrames = 0
        rmsSum = 0.0
        pitches.clear()
        centroids.clear()
        frame.fill(0f)
    }

    fun finish(): VoiceSignature {
        val duration = if (sampleRate > 0) inputSamples * 1000L / sampleRate else 0L
        if (pitches.isEmpty()) {
            return VoiceSignature(
                frames = 0,
                totalFrames = analyzedFrames,
                durationMs = duration,
                voicedRatio = 0f
            )
        }
        val mean = pitches.average().toFloat()
        var variance = 0.0
        var minPitch = Float.MAX_VALUE
        var maxPitch = 0f
        for (p in pitches) {
            variance += (p - mean).toDouble() * (p - mean).toDouble()
            if (p < minPitch) minPitch = p
            if (p > maxPitch) maxPitch = p
        }
        variance /= pitches.size
        var deltaSum = 0.0
        for (i in 1 until pitches.size) deltaSum += abs(pitches[i] - pitches[i - 1]).toDouble()
        val jitter = if (pitches.size >= 2 && mean > 0f) (deltaSum / (pitches.size - 1) / mean).toFloat() else 0f
        val centroid = if (centroids.isEmpty()) 0f else centroids.average().toFloat()
        return VoiceSignature(
            frames = voicedFrames,
            totalFrames = analyzedFrames,
            durationMs = duration,
            pitchMeanHz = mean,
            pitchStdHz = sqrt(max(0.0, variance)).toFloat(),
            pitchMinHz = minPitch,
            pitchMaxHz = maxPitch,
            jitter = jitter.coerceIn(0f, 2f),
            centroidHz = centroid,
            rms = if (voicedFrames > 0) (rmsSum / voicedFrames).toFloat() else 0f,
            voicedRatio = if (analyzedFrames > 0) voicedFrames.toFloat() / analyzedFrames else 0f
        )
    }

    private fun pushDownsampled(value: Float) {
        frame[fill++] = value
        if (fill < FRAME_SIZE) return
        analyzedFrames++
        if (analyzedFrames % ANALYSIS_STRIDE == 0) analyzeFrame(frame)
        fill = 0
    }

    private fun analyzeFrame(frame: FloatArray) {
        var energy = 0f
        for (v in frame) energy += v * v
        val rms = sqrt(energy / frame.size)
        if (rms < MIN_RMS) return
        val pitch = estimatePitch(frame) ?: return
        if (pitch !in MIN_PITCH_HZ..MAX_PITCH_HZ) return
        voicedFrames++
        pitches.add(pitch)
        rmsSum += rms
        if (centroids.size < MAX_CENTROID_FRAMES) {
            val c = spectralCentroid(frame)
            if (c > 0f) centroids.add(c)
        }
    }

    private fun estimatePitch(frame: FloatArray): Float? {
        val n = frame.size
        val lastLag = min(maxLag, n - 1)
        if (lastLag <= minLag) return null
        var bestLag = -1
        var bestScore = 0f
        val scores = FloatArray(lastLag + 2)
        for (lag in minLag..lastLag) {
            var corr = 0f
            var e1 = 0f
            var e2 = 0f
            val limit = n - lag
            var i = 0
            while (i < limit) {
                val a = frame[i]
                val b = frame[i + lag]
                corr += a * b
                e1 += a * a
                e2 += b * b
                i++
            }
            val norm = sqrt(e1 * e2)
            if (norm <= 1e-9f) continue
            val score = corr / norm
            scores[lag] = score
            if (score > bestScore) {
                bestScore = score
                bestLag = lag
            }
        }
        if (bestLag <= 0 || bestScore < MIN_CORRELATION) return null
        // Choisit le premier pic fort plutôt que le maximum global : évite de prendre
        // un sous-multiple (période double ou triple) de la hauteur réelle.
        val peakThreshold = max(MIN_CORRELATION, bestScore * 0.88f)
        var chosen = -1
        for (lag in minLag..lastLag) {
            val score = scores[lag]
            if (score < peakThreshold) continue
            val previous = if (lag > minLag) scores[lag - 1] else -1f
            val next = if (lag < lastLag) scores[lag + 1] else -1f
            if (score >= previous && score >= next) {
                chosen = lag
                break
            }
        }
        if (chosen <= 0) chosen = bestLag
        // Affinage parabolique autour du pic pour une hauteur plus stable.
        var refined = chosen.toFloat()
        if (chosen > minLag && chosen < lastLag) {
            val left = normalizedCorrelation(frame, chosen - 1)
            val center = normalizedCorrelation(frame, chosen)
            val right = normalizedCorrelation(frame, chosen + 1)
            val denom = left - 2f * center + right
            if (abs(denom) > 1e-6f) {
                refined = chosen + 0.5f * (left - right) / denom
            }
        }
        return downRate / refined.coerceAtLeast(1f)
    }

    private fun normalizedCorrelation(frame: FloatArray, lag: Int): Float {
        val limit = frame.size - lag
        if (limit <= 0) return 0f
        var corr = 0f
        var e1 = 0f
        var e2 = 0f
        for (i in 0 until limit) {
            val a = frame[i]
            val b = frame[i + lag]
            corr += a * b
            e1 += a * a
            e2 += b * b
        }
        val norm = sqrt(e1 * e2)
        return if (norm <= 1e-9f) 0f else corr / norm
    }

    /** Centroïde spectral approché par une DFT limitée aux 127 premières composantes. */
    private fun spectralCentroid(frame: FloatArray): Float {
        val n = frame.size
        var weighted = 0.0
        var magnitudeSum = 0.0
        // Une composante sur deux suffit pour estimer le centroïde et reste très légère.
        for (k in 1 until n / 2 step 2) {
            var real = 0.0
            var imag = 0.0
            val step = -2.0 * Math.PI * k / n
            val wr = Math.cos(step)
            val wi = Math.sin(step)
            var cr = 1.0
            var ci = 0.0
            for (i in 0 until n) {
                val sample = frame[i] * HANN[i]
                real += sample * cr
                imag += sample * ci
                val nr = cr * wr - ci * wi
                ci = cr * wi + ci * wr
                cr = nr
            }
            val mag = sqrt(real * real + imag * imag).toFloat()
            val freq = k.toFloat() * downRate / n
            weighted += freq * mag
            magnitudeSum += mag
        }
        if (magnitudeSum <= 1e-9) return 0f
        return (weighted / magnitudeSum).toFloat().coerceIn(0f, downRate / 2f)
    }
}
