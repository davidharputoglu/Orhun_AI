package com.harputoglu.orhun.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class VolumePanelMediaTest {

    @Test
    fun playButtonUsesPlayAction() {
        assertEquals(VolumePanelMedia.ACTION_PLAY, VolumePanelMedia.action(play = true))
        assertEquals("PLAY", VolumePanelMedia.action(play = true))
    }

    @Test
    fun pauseButtonUsesPauseAction() {
        assertEquals(VolumePanelMedia.ACTION_PAUSE, VolumePanelMedia.action(play = false))
        assertEquals("PAUSE", VolumePanelMedia.action(play = false))
    }

    @Test
    fun playAndPauseActionsAreDistinct() {
        assertNotEquals(VolumePanelMedia.action(play = true), VolumePanelMedia.action(play = false))
    }
}
