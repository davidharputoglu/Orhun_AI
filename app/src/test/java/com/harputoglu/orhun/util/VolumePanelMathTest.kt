package com.harputoglu.orhun.util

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
}
