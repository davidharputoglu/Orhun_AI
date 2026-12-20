package com.harputoglu.orhun.util

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PinLockTest {

    @Test
    fun validPinsHaveFourToEightDigits() {
        assertTrue(PinLock.isValidPin("1234"))
        assertTrue(PinLock.isValidPin("12345678"))
        assertFalse(PinLock.isValidPin("123"))
        assertFalse(PinLock.isValidPin("123456789"))
        assertFalse(PinLock.isValidPin("12a4"))
        assertFalse(PinLock.isValidPin(""))
        assertFalse(PinLock.isValidPin("12 34"))
    }

    @Test
    fun hashAndVerifyRoundTrip() {
        val stored = PinLock.hashPin("482913")
        assertTrue(stored.contains(":"))
        assertTrue(PinLock.verifyPin("482913", stored))
        assertFalse(PinLock.verifyPin("482914", stored))
        assertFalse(PinLock.verifyPin("0000", stored))
    }

    @Test
    fun hashUsesRandomSalt() {
        val a = PinLock.hashPin("1234")
        val b = PinLock.hashPin("1234")
        assertNotEquals(a, b)
        assertTrue(PinLock.verifyPin("1234", a))
        assertTrue(PinLock.verifyPin("1234", b))
    }

    @Test
    fun invalidOrCorruptedStoredValuesAreRejected() {
        assertFalse(PinLock.verifyPin("1234", ""))
        assertFalse(PinLock.verifyPin("1234", "abc"))
        assertFalse(PinLock.verifyPin("1234", "zz:zz"))
        assertFalse(PinLock.verifyPin("1234", "abcd:ef01"))
        assertFalse(PinLock.verifyPin("12", PinLock.hashPin("1234")))
    }
}
