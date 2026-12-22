package com.harputoglu.orhun.util

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CryptoBoxTest {

    @Test
    fun sha256KnownVectors() {
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            CryptoBox.sha256Hex("abc")
        )
        assertEquals(
            "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
            CryptoBox.sha256Hex("")
        )
    }

    @Test
    fun bytesRoundTripWithPassword() {
        val data = ByteArray(256) { it.toByte() }
        val encrypted = CryptoBox.encryptBytes(data, "mot-de-passe")
        assertFalse(data.contentEquals(encrypted))
        assertArrayEquals(data, CryptoBox.decryptBytes(encrypted, "mot-de-passe"))
    }

    @Test
    fun textRoundTripWithUnicode() {
        val text = "Çağla, İstanbul — 2026 😀"
        val encrypted = CryptoBox.encryptText(text, "pässwörd-ü")
        assertEquals(text, CryptoBox.decryptText(encrypted, "pässwörd-ü"))
    }

    @Test
    fun emptyTextRoundTrip() {
        val encrypted = CryptoBox.encryptText("", "secret")
        assertEquals("", CryptoBox.decryptText(encrypted, "secret"))
    }

    @Test
    fun samePlaintextGivesDifferentCiphertext() {
        val a = CryptoBox.encryptBytes("bonjour".toByteArray(), "secret")
        val b = CryptoBox.encryptBytes("bonjour".toByteArray(), "secret")
        assertFalse(a.contentEquals(b))
        assertTrue(a.size >= 45)
    }

    @Test
    fun wrongPasswordReturnsNull() {
        val encrypted = CryptoBox.encryptBytes("bonjour".toByteArray(), "secret")
        assertNull(CryptoBox.decryptBytes(encrypted, "mauvais"))
        val encoded = CryptoBox.encryptText("bonjour", "secret")
        assertNull(CryptoBox.decryptText(encoded, "mauvais"))
    }

    @Test
    fun tamperedOrTruncatedDataReturnsNull() {
        val encrypted = CryptoBox.encryptBytes("bonjour".toByteArray(), "secret")
        val tampered = encrypted.copyOf()
        tampered[tampered.size - 1] = (tampered[tampered.size - 1].toInt() xor 0xFF).toByte()
        assertNull(CryptoBox.decryptBytes(tampered, "secret"))
        assertNull(CryptoBox.decryptBytes(encrypted.copyOf(10), "secret"))
        assertNull(CryptoBox.decryptBytes(ByteArray(0), "secret"))
        val wrongVersion = encrypted.copyOf()
        wrongVersion[0] = 9
        assertNull(CryptoBox.decryptBytes(wrongVersion, "secret"))
    }

    @Test
    fun invalidBase64ReturnsNull() {
        assertNull(CryptoBox.decryptText("%%%pas-du-base64%%%", "secret"))
    }

    @Test
    fun sha256IsStableAndNotNull() {
        val h1 = CryptoBox.sha256Hex("Orhun")
        val h2 = CryptoBox.sha256Hex("Orhun".toByteArray())
        assertNotNull(h1)
        assertEquals(64, h1.length)
        assertEquals(h1, h2)
        assertNotEquals(h1, CryptoBox.sha256Hex("orhun"))
    }
}
