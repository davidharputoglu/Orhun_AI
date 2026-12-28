package com.harputoglu.orhun.util

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceReplyPolicyTest {
    @Test
    fun voiceRequestSpeaksEvenWhenOptionIsOff() {
        assertTrue(VoiceReplyPolicy.shouldSpeak(fromVoice = true, speakReplies = false))
        assertTrue(VoiceReplyPolicy.shouldSpeak(fromVoice = true, speakReplies = true))
    }

    @Test
    fun typedRequestFollowsOption() {
        assertTrue(VoiceReplyPolicy.shouldSpeak(fromVoice = false, speakReplies = true))
        assertFalse(VoiceReplyPolicy.shouldSpeak(fromVoice = false, speakReplies = false))
    }
}
