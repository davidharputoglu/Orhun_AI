package com.harputoglu.orhun.util

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceEndpointPolicyTest {

    @Test
    fun waitsForRealSilenceAfterSpeech() {
        assertFalse(
            VoiceEndpointPolicy.hasEnded(
                now = 10_500L,
                startedAt = 0L,
                lastVoiceAt = 8_000L,
                heardSpeech = true,
                silenceTimeoutMs = 3_000L,
                maxDurationMs = 20_000L
            )
        )
        assertTrue(
            VoiceEndpointPolicy.hasEnded(
                now = 11_000L,
                startedAt = 0L,
                lastVoiceAt = 8_000L,
                heardSpeech = true,
                silenceTimeoutMs = 3_000L,
                maxDurationMs = 20_000L
            )
        )
    }

    @Test
    fun doesNotEndOnSilenceBeforeAnySpeech() {
        assertFalse(
            VoiceEndpointPolicy.hasEnded(
                now = 12_000L,
                startedAt = 0L,
                lastVoiceAt = 0L,
                heardSpeech = false,
                silenceTimeoutMs = 3_000L,
                maxDurationMs = 20_000L
            )
        )
    }

    @Test
    fun stopsAtMaximumDurationEvenWithNoSilence() {
        assertTrue(
            VoiceEndpointPolicy.hasEnded(
                now = 20_000L,
                startedAt = 0L,
                lastVoiceAt = 19_000L,
                heardSpeech = true,
                silenceTimeoutMs = 3_000L,
                maxDurationMs = 20_000L
            )
        )
    }
}
