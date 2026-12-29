package com.harputoglu.orhun.util

import android.media.AudioManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VolumePanelMathTest {

    @Test
    fun percentIsZeroAtMinimumAndHundredAtMaximum() {
        assertEquals(0, VolumePanelMath.percent(0, 15))
        assertEquals(100, VolumePanelMath.percent(15, 15))
        assertEquals(47, VolumePanelMath.percent(7, 15))
    }

    @Test
    fun percentHandlesInvalidMaxAndOutOfRangeValues() {
        assertEquals(0, VolumePanelMath.percent(4, 0))
        assertEquals(0, VolumePanelMath.percent(-2, 15))
        assertEquals(100, VolumePanelMath.percent(40, 15))
    }

    @Test
    fun stepClampsBetweenZeroAndMax() {
        assertEquals(0, VolumePanelMath.step(0, 10, -1))
        assertEquals(10, VolumePanelMath.step(10, 10, 1))
        assertEquals(5, VolumePanelMath.step(4, 10, 1))
        assertEquals(3, VolumePanelMath.step(4, 10, -1))
        assertEquals(0, VolumePanelMath.step(4, 0, 1))
    }

    @Test
    fun muteStoresLastAudibleVolumeAndRestoresIt() {
        val muted = VolumePanelMath.toggleMute(6, 15, -1)
        assertEquals(0 to 6, muted)
        val restored = VolumePanelMath.toggleMute(0, 15, muted.second)
        assertEquals(6 to 6, restored)
    }

    @Test
    fun unmuteWithoutLastVolumeUsesOneAndStaysWithinMax() {
        assertEquals(1 to 1, VolumePanelMath.toggleMute(0, 15, -1))
        assertEquals(1 to 1, VolumePanelMath.toggleMute(0, 1, 9))
    }

    @Test
    fun mutedOnlyWhenVolumeIsZero() {
        assertTrue(VolumePanelMath.isMuted(0))
        assertFalse(VolumePanelMath.isMuted(1))
    }

    @Test
    fun orhunPanelIsUsedOnlyWhenEnabledAndOverlayIsAllowed() {
        assertTrue(VolumePanelMath.useOrhunPanel(enabled = true, hasOverlayPermission = true))
        assertFalse(VolumePanelMath.useOrhunPanel(enabled = false, hasOverlayPermission = true))
        assertFalse(VolumePanelMath.useOrhunPanel(enabled = true, hasOverlayPermission = false))
        assertFalse(VolumePanelMath.useOrhunPanel(enabled = false, hasOverlayPermission = false))
    }

    @Test
    fun allFourSoundStreamsAreAvailable() {
        assertEquals(
            listOf(
                VolumePanelStream.MEDIA,
                VolumePanelStream.RING_NOTIFICATIONS,
                VolumePanelStream.CALL,
                VolumePanelStream.ALARM
            ),
            VolumePanelStream.entries.toList()
        )
    }

    @Test
    fun everyPanelStreamMapsToItsAudioStreams() {
        assertEquals(
            listOf(AudioManager.STREAM_MUSIC),
            VolumePanelMath.audioTypes(VolumePanelStream.MEDIA)
        )
        assertEquals(
            listOf(AudioManager.STREAM_RING, AudioManager.STREAM_NOTIFICATION),
            VolumePanelMath.audioTypes(VolumePanelStream.RING_NOTIFICATIONS)
        )
        assertEquals(
            listOf(AudioManager.STREAM_VOICE_CALL),
            VolumePanelMath.audioTypes(VolumePanelStream.CALL)
        )
        assertEquals(
            listOf(AudioManager.STREAM_ALARM),
            VolumePanelMath.audioTypes(VolumePanelStream.ALARM)
        )
    }

    @Test
    fun streamVolumeRespectsMinimumAndMaximum() {
        assertEquals(0, VolumePanelMath.clampStreamVolume(0, 0, 15))
        assertEquals(15, VolumePanelMath.clampStreamVolume(20, 0, 15))
        assertEquals(8, VolumePanelMath.clampStreamVolume(8, 0, 15))
        assertEquals(1, VolumePanelMath.clampStreamVolume(0, 1, 5))
        assertEquals(3, VolumePanelMath.clampStreamVolume(3, 1, 5))
        assertEquals(5, VolumePanelMath.clampStreamVolume(9, 1, 5))
        assertEquals(2, VolumePanelMath.clampStreamVolume(0, 2, 1))
    }

    @Test
    fun volumeKeysAreCapturedOnlyWhenPanelAndOptionAreEnabledWithOverlay() {
        assertTrue(VolumePanelMath.shouldCaptureVolumeKey(true, true, true))
        assertFalse(VolumePanelMath.shouldCaptureVolumeKey(false, true, true))
        assertFalse(VolumePanelMath.shouldCaptureVolumeKey(true, false, true))
        assertFalse(VolumePanelMath.shouldCaptureVolumeKey(true, true, false))
        assertFalse(VolumePanelMath.shouldCaptureVolumeKey(false, false, false))
    }

    @Test
    fun physicalVolumeButtonDownUsesOrhunWhenOptionIsOn() {
        assertEquals(
            VolumeKeyAction.VOLUME_UP,
            VolumePanelMath.volumeKeyAction(
                VolumePanelButton.UP,
                actionDown = true,
                panelEnabled = true,
                captureKeys = true,
                hasOverlayPermission = true
            )
        )
        assertEquals(
            VolumeKeyAction.VOLUME_DOWN,
            VolumePanelMath.volumeKeyAction(VolumePanelButton.DOWN, true, true, true, true)
        )
        assertEquals(
            VolumeKeyAction.SHOW_PANEL,
            VolumePanelMath.volumeKeyAction(VolumePanelButton.MUTE, true, true, true, true)
        )
    }

    @Test
    fun physicalVolumeButtonReleaseIsConsumedWithoutSecondAction() {
        for (button in VolumePanelButton.entries) {
            assertEquals(
                VolumeKeyAction.CONSUME,
                VolumePanelMath.volumeKeyAction(
                    button,
                    actionDown = false,
                    panelEnabled = true,
                    captureKeys = true,
                    hasOverlayPermission = true
                )
            )
        }
        assertEquals(
            VolumeKeyAction.IGNORE,
            VolumePanelMath.volumeKeyAction(VolumePanelButton.DOWN, false, true, false, true)
        )
    }

    @Test
    fun physicalVolumeButtonsStayOnSystemPanelWhenOptionOrPermissionIsMissing() {
        assertEquals(
            VolumeKeyAction.IGNORE,
            VolumePanelMath.volumeKeyAction(VolumePanelButton.DOWN, true, true, false, true)
        )
        assertEquals(
            VolumeKeyAction.IGNORE,
            VolumePanelMath.volumeKeyAction(VolumePanelButton.UP, true, false, true, true)
        )
        assertEquals(
            VolumeKeyAction.IGNORE,
            VolumePanelMath.volumeKeyAction(VolumePanelButton.UP, true, true, true, false)
        )
        assertEquals(
            VolumeKeyAction.IGNORE,
            VolumePanelMath.volumeKeyAction(null, true, true, true, true)
        )
    }

    @Test
    fun panelSettingsAreClampedToValidRanges() {
        assertEquals(2, VolumePanelMath.clampTimeout(0))
        assertEquals(15, VolumePanelMath.clampTimeout(99))
        assertEquals(4, VolumePanelMath.clampTimeout(4))
        assertEquals(80, VolumePanelMath.clampScale(20))
        assertEquals(130, VolumePanelMath.clampScale(300))
        assertEquals(100, VolumePanelMath.clampScale(100))
        assertEquals(1, VolumePanelMath.clampStep(0))
        assertEquals(3, VolumePanelMath.clampStep(9))
        assertEquals(2, VolumePanelMath.clampStep(2))
    }

    @Test
    fun panelPositionFallsBackToBottom() {
        assertEquals(VolumePanelMath.POSITION_TOP, VolumePanelMath.normalizePosition("top"))
        assertEquals(VolumePanelMath.POSITION_BOTTOM, VolumePanelMath.normalizePosition("bottom"))
        assertEquals(VolumePanelMath.POSITION_BOTTOM, VolumePanelMath.normalizePosition(null))
        assertEquals(VolumePanelMath.POSITION_BOTTOM, VolumePanelMath.normalizePosition("gauche"))
    }

    @Test
    fun panelWidthFollowsScaleAndStaysWithinBounds() {
        assertEquals(340, VolumePanelMath.panelWidth(340, 100, 200, 400))
        assertEquals(272, VolumePanelMath.panelWidth(340, 80, 200, 400))
        assertEquals(400, VolumePanelMath.panelWidth(340, 130, 200, 400))
        assertEquals(272, VolumePanelMath.panelWidth(340, 80, 200, 300))
        assertEquals(200, VolumePanelMath.panelWidth(220, 80, 200, 400))
        assertEquals(300, VolumePanelMath.panelWidth(340, 100, 200, 300))
        assertEquals(0, VolumePanelMath.panelWidth(0, 100, 0, 300))
    }

    @Test
    fun stepUsesConfiguredButtonStep() {
        assertEquals(7, VolumePanelMath.step(5, 15, 2))
        assertEquals(3, VolumePanelMath.step(5, 15, -2))
        assertEquals(15, VolumePanelMath.step(14, 15, 3))
        assertEquals(0, VolumePanelMath.step(1, 15, -3))
    }
}
