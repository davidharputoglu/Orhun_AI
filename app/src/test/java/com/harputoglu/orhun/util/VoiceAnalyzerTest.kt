package com.harputoglu.orhun.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin

class VoiceAnalyzerTest {

    private fun sine(freq: Double, seconds: Double = 2.0, rate: Int = 16000, amp: Double = 0.4): ShortArray {
        val count = (rate * seconds).toInt()
        return ShortArray(count) { i ->
            (sin(2.0 * PI * freq * i / rate) * amp * Short.MAX_VALUE).toInt().toShort()
        }
    }

    @Test
    fun analyseDetectsPitchOfSyntheticVoice() {
        val signature = VoiceAnalyzer.analyze(sine(150.0), 16000)
        assertTrue(signature.isUsable)
        assertTrue("pitch=${signature.pitchMeanHz}", signature.pitchMeanHz in 135f..165f)
        assertTrue(signature.frames >= 2)
        assertTrue(signature.durationMs in 1900L..2100L)
        assertTrue(signature.pitchStdHz < 25f)
        assertTrue(signature.centroidHz in 80f..300f)
    }

    @Test
    fun silenceAndTooShortAudioAreNotUsable() {
        assertFalse(VoiceAnalyzer.analyze(ShortArray(16000), 16000).isUsable)
        assertFalse(VoiceAnalyzer.analyze(ShortArray(100) { 1000 }, 16000).isUsable)
    }

    @Test
    fun sameSpeakerIsAcceptedAndDifferentPitchIsRejected() {
        val reference = VoiceAnalyzer.analyze(sine(150.0), 16000)
        val close = VoiceAnalyzer.analyze(sine(154.0), 16000)
        val different = VoiceAnalyzer.analyze(sine(260.0), 16000)
        val highSame = VoiceAnalyzer.similarity(reference, close)
        val lowDifferent = VoiceAnalyzer.similarity(reference, different)
        assertTrue("same=$highSame", highSame > 0.75f)
        assertTrue("diff=$lowDifferent", lowDifferent < 0.55f)
        assertTrue(VoiceAnalyzer.isSameSpeaker(reference, close, 0.6f))
        assertFalse(VoiceAnalyzer.isSameSpeaker(reference, different, 0.6f))
        assertTrue(VoiceAnalyzer.isSameSpeaker(VoiceSignature(), different, 0.6f))
    }

    @Test
    fun mergeCombinesWeightedSignatures() {
        val a = VoiceAnalyzer.analyze(sine(140.0), 16000)
        val b = VoiceAnalyzer.analyze(sine(160.0), 16000)
        val merged = VoiceAnalyzer.merge(listOf(a, b))
        assertTrue(merged.isUsable)
        assertTrue(merged.pitchMeanHz in 140f..160f)
        assertEquals(a.frames + b.frames, merged.frames)
        assertEquals(VoiceSignature().frames, VoiceAnalyzer.merge(emptyList()).frames)
    }

    @Test
    fun signatureJsonRoundTrip() {
        val original = VoiceAnalyzer.analyze(sine(180.0, seconds = 1.0), 16000)
        val json = VoiceAnalyzer.toJson(original)
        val parsed = requireNotNull(VoiceAnalyzer.fromJson(json))
        assertEquals(original.frames, parsed.frames)
        assertEquals(original.pitchMeanHz, parsed.pitchMeanHz, 0.01f)
        assertEquals(original.centroidHz, parsed.centroidHz, 0.01f)
        assertEquals(original.durationMs, parsed.durationMs)
        assertNull(VoiceAnalyzer.fromJson("not-json"))
    }

    @Test
    fun tuningStaysInNaturalBounds() {
        val low = VoiceAnalyzer.analyze(sine(90.0), 16000)
        val high = VoiceAnalyzer.analyze(sine(300.0), 16000)
        val lowTuning = VoiceProfileStore.tuningFor(low)
        val highTuning = VoiceProfileStore.tuningFor(high)
        assertTrue(lowTuning.pitch in 0.75f..1.35f)
        assertTrue(highTuning.pitch in 0.75f..1.35f)
        assertTrue(lowTuning.pitch < 1f)
        assertTrue(highTuning.pitch > 1f)
    }

    @Test
    fun wavPcm16MonoIsDecoded() {
        val rate = 16000
        val pcm = sine(440.0, seconds = 0.5, rate = rate)
        val bytes = buildWav(pcm, rate, channels = 1)
        assertNotNull(AudioPcmDecoder.decodeWav(bytes))
        val data = requireNotNull(AudioPcmDecoder.decodeWav(bytes))
        assertEquals(rate, data.sampleRate)
        assertEquals(pcm.size, data.samples.size)
        assertEquals(pcm[10].toInt(), data.samples[10].toInt())
        assertNull(AudioPcmDecoder.decodeWav(ByteArray(20)))
    }

    @Test
    fun wavStereoSamplesAreDownmixed() {
        val left = sine(200.0, seconds = 0.2, rate = 16000)
        val right = sine(300.0, seconds = 0.2, rate = 16000)
        val stereo = ShortArray(left.size * 2)
        for (i in left.indices) {
            stereo[i * 2] = left[i]
            stereo[i * 2 + 1] = right[i]
        }
        val decoded = AudioPcmDecoder.decodeWav(buildWav(stereo, 16000, channels = 2))
        assertNotNull(decoded)
        val data = requireNotNull(decoded)
        assertEquals(left.size, data.samples.size)
        assertTrue(data.samples.indices.all { kotlin.math.abs(data.samples[it].toInt()) <= 32767 })
    }

    @Test
    fun pureHelpersResampleDownmixAndEndian() {
        assertEquals(150, AudioPcmDecoder.downmixToMono(shortArrayOf(100, 200, 300, 400), 2)[0].toInt())
        assertEquals(350, AudioPcmDecoder.downmixToMono(shortArrayOf(100, 200, 300, 400), 2)[1].toInt())
        val constant = ShortArray(16000) { 1000 }
        val down = AudioPcmDecoder.resampleLinear(constant, 16000, 8000)
        assertEquals(8000, down.size)
        assertEquals(1000, down[100].toInt())
        val raw = byteArrayOf(0x34, 0x12, 0xFF.toByte(), 0xFF.toByte())
        val shorts = AudioPcmDecoder.pcm16LittleEndianToShorts(raw)
        assertEquals(0x1234, shorts[0].toInt() and 0xFFFF)
        assertEquals(-1, shorts[1].toInt())
    }

    private fun buildWav(samples: ShortArray, sampleRate: Int, channels: Int): ByteArray {
        val dataSize = samples.size * 2
        val out = ByteBuffer.allocate(44 + dataSize).order(ByteOrder.LITTLE_ENDIAN)
        out.put("RIFF".toByteArray(Charsets.US_ASCII))
        out.putInt(36 + dataSize)
        out.put("WAVE".toByteArray(Charsets.US_ASCII))
        out.put("fmt ".toByteArray(Charsets.US_ASCII))
        out.putInt(16)
        out.putShort(1.toShort())
        out.putShort(channels.toShort())
        out.putInt(sampleRate)
        out.putInt(sampleRate * channels * 2)
        out.putShort((channels * 2).toShort())
        out.putShort(16.toShort())
        out.put("data".toByteArray(Charsets.US_ASCII))
        out.putInt(dataSize)
        for (s in samples) out.putShort(s)
        return out.array()
    }
}
