package com.harputoglu.orhun.data.local

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.SecureRandom
import java.util.Base64

class DatabaseCipherTest {

    @Test
    fun randomKeyHasAes256LengthAndIsNotConstant() {
        val a = DatabaseKeyManager.randomKey(SecureRandom())
        val b = DatabaseKeyManager.randomKey(SecureRandom())
        assertEquals(32, a.size)
        assertEquals(32, b.size)
        assertFalse(a.contentEquals(b))
        assertTrue(DatabaseKeyManager.isValidKey(a))
    }

    @Test
    fun keyEncodingRoundTripsAndRejectsInvalidValues() {
        val key = DatabaseKeyManager.randomKey()
        val encoded = DatabaseKeyManager.encodeKey(key)
        assertArrayEquals(key, DatabaseKeyManager.decodeKey(encoded))
        assertNull(DatabaseKeyManager.decodeKey(""))
        assertNull(DatabaseKeyManager.decodeKey("pas-du-base64-!!"))
        assertNull(DatabaseKeyManager.decodeKey(Base64.getEncoder().encodeToString(ByteArray(16))))
        assertFalse(DatabaseKeyManager.isValidKey(ByteArray(31)))
        assertFalse(DatabaseKeyManager.isValidKey(null))
    }

    @Test
    fun plaintextSqliteHeaderIsDetected() {
        val sqlite = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII) + ByteArray(84)
        assertTrue(DatabaseKeyManager.isPlaintextSqliteHeader(sqlite.copyOf(16)))
        assertTrue(DatabaseKeyManager.isPlaintextSqliteHeader(sqlite))
        val encrypted = ByteArray(100) { (it * 31 + 7).toByte() }
        assertFalse(DatabaseKeyManager.isPlaintextSqliteHeader(encrypted))
        assertFalse(DatabaseKeyManager.isPlaintextSqliteHeader(ByteArray(8)))
        assertFalse(DatabaseKeyManager.isPlaintextSqliteHeader(ByteArray(0)))
    }

    @Test
    fun plaintextMagicIsExactlySixteenBytes() {
        val magic = "SQLite format 3".toByteArray(Charsets.US_ASCII)
        assertEquals(15, magic.size)
        assertFalse(DatabaseKeyManager.isPlaintextSqliteHeader(magic))
        assertTrue(DatabaseKeyManager.isPlaintextSqliteHeader(magic + byteArrayOf(0)))
    }

    @Test
    fun validKeyCheckAcceptsOnlySingleKeyLength() {
        assertTrue(DatabaseKeyManager.isValidKey(DatabaseKeyManager.randomKey()))
        assertFalse(DatabaseKeyManager.isValidKey(ByteArray(0)))
        assertFalse(DatabaseKeyManager.isValidKey(ByteArray(33)))
        assertNotEquals(0, DatabaseKeyManager.randomKey().count { it.toInt() != 0 })
        assertNotNull(DatabaseKeyManager.encodeKey(ByteArray(32)))
    }
}
