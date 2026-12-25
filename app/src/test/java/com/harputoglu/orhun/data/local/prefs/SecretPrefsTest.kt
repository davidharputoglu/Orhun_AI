package com.harputoglu.orhun.data.local.prefs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec

class SecretPrefsTest {

    private fun key(): SecretKey {
        val generator = KeyGenerator.getInstance("AES")
        generator.init(256)
        return generator.generateKey()
    }

    @Test
    fun encryptDecryptRoundTripWithUnicode() {
        val secret = key()
        val plain = "{\"apiKey\":\"sk-Çağla-2026-😀\"}"
        val sealed = SecretPrefs.encrypt(plain, secret)
        assertTrue(SecretPrefs.isEncrypted(sealed))
        assertFalse(sealed.contains("sk-Çağla"))
        assertEquals(plain, SecretPrefs.decrypt(sealed, secret))
    }

    @Test
    fun samePlaintextGivesDifferentCiphertext() {
        val secret = key()
        val a = SecretPrefs.encrypt("même secret", secret)
        val b = SecretPrefs.encrypt("même secret", secret)
        assertNotEquals(a, b)
        assertEquals("même secret", SecretPrefs.decrypt(a, secret))
        assertEquals("même secret", SecretPrefs.decrypt(b, secret))
    }

    @Test
    fun legacyPlaintextIsNotEncrypted() {
        assertFalse(SecretPrefs.isEncrypted("sk-1234"))
        assertFalse(SecretPrefs.isEncrypted(null))
        assertNull(SecretPrefs.decrypt("sk-1234", key()))
    }

    @Test
    fun wrongKeyAndTamperedEnvelopeReturnNull() {
        val secret = key()
        val sealed = SecretPrefs.encrypt("sk-secret", secret)
        assertNull(SecretPrefs.decrypt(sealed, SecretKeySpec(ByteArray(32), "AES")))

        val parts = sealed.removePrefix("enc:v1:").split(':')
        val tamperedCt = parts[1].dropLast(1) + if (parts[1].last() == 'A') 'B' else 'A'
        assertNull(SecretPrefs.decrypt("enc:v1:${parts[0]}:$tamperedCt", secret))
        assertNull(SecretPrefs.decrypt("enc:v1:pas-du-base64", secret))
        assertNull(SecretPrefs.decrypt("enc:v1:%%%:%%%", secret))
    }

    @Test
    fun emptyValueRoundTrip() {
        val secret = key()
        val sealed = SecretPrefs.encrypt("", secret)
        assertNotNull(SecretPrefs.decrypt(sealed, secret))
        assertEquals("", SecretPrefs.decrypt(sealed, secret))
    }
}
