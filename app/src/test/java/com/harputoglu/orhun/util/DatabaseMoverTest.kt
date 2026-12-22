package com.harputoglu.orhun.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DatabaseMoverTest {

    @Test
    fun estimateSecondsIsZeroWhenNothingToCopy() {
        assertEquals(0L, DatabaseMover.estimateSeconds(0L))
        assertEquals(0L, DatabaseMover.estimateSeconds(-5L))
    }

    @Test
    fun estimateSecondsRoundsUpAndIsAtLeastOneSecond() {
        assertEquals(1L, DatabaseMover.estimateSeconds(1L))
        assertEquals(1L, DatabaseMover.estimateSeconds(10_000_000L))
        assertEquals(2L, DatabaseMover.estimateSeconds(10_000_001L))
        assertEquals(15L, DatabaseMover.estimateSeconds(150_000_000L))
    }

    @Test
    fun estimateSecondsFallsBackOnInvalidSpeed() {
        assertEquals(2L, DatabaseMover.estimateSeconds(20_000_000L, 0.0))
        assertEquals(1L, DatabaseMover.estimateSeconds(5_000_000L, -3.0))
    }

    @Test
    fun remainingSecondsDecreasesWithProgress() {
        assertEquals(10L, DatabaseMover.remainingSeconds(10L, 0))
        assertEquals(5L, DatabaseMover.remainingSeconds(10L, 50))
        assertEquals(1L, DatabaseMover.remainingSeconds(10L, 99))
        assertEquals(0L, DatabaseMover.remainingSeconds(10L, 100))
        assertEquals(0L, DatabaseMover.remainingSeconds(0L, 10))
    }

    @Test
    fun errorCodesAreStable() {
        assertTrue(DatabaseMover.ERR_REOPEN.isNotBlank())
        assertTrue(DatabaseMover.ERR_SD_UNAVAILABLE.isNotBlank())
        assertEquals("copy_failed", DatabaseMover.ERR_COPY)
        assertEquals("verify_failed", DatabaseMover.ERR_VERIFY)
    }
}
