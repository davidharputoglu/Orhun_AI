package com.harputoglu.orhun.ui.tv

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TvAskSessionTest {

    @Test
    fun stopMarksSessionStoppedAndIsIdempotent() {
        val session = TvAskSession()
        assertFalse(session.stopped)
        session.stop()
        assertTrue(session.stopped)
        session.stop()
        assertTrue(session.stopped)
    }
}
