package com.harputoglu.orhun.ui.tv

import android.media.AudioDeviceInfo
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TvVoiceUiAvailabilityTest {

    @Test
    fun noMicrophoneFeatureNeverCountsAsPhysicalMicrophone() {
        assertFalse(
            TvVoiceRemote.hasPhysicalMicrophone(
                hasMicrophoneFeature = false,
                inputTypes = listOf(AudioDeviceInfo.TYPE_BUILTIN_MIC)
            )
        )
    }

    @Test
    fun fakeInputsWithoutRealMicrophoneAreIgnored() {
        assertFalse(
            TvVoiceRemote.hasPhysicalMicrophone(
                hasMicrophoneFeature = true,
                inputTypes = listOf(AudioDeviceInfo.TYPE_TELEPHONY, AudioDeviceInfo.TYPE_FM_TUNER)
            )
        )
        assertTrue(
            TvVoiceRemote.hasPhysicalMicrophone(
                hasMicrophoneFeature = true,
                inputTypes = listOf(AudioDeviceInfo.TYPE_TELEPHONY, AudioDeviceInfo.TYPE_USB_DEVICE)
            )
        )
    }

    @Test
    fun deviceWithoutMicrophoneHidesTvVoiceUiEvenWithSpeechRecognition() {
        assertFalse(
            TvVoiceRemote.isTvVoiceUiVisible(
                hasPhysicalMicrophone = false,
                hasSpeechRecognition = true
            )
        )
        assertTrue(
            TvVoiceRemote.isTvVoiceUiVisible(
                hasPhysicalMicrophone = true,
                hasSpeechRecognition = true
            )
        )
    }
}
