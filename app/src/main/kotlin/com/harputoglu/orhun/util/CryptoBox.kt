package com.harputoglu.orhun.util

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Chiffrement local AES-256-GCM avec mot de passe (PBKDF2-HMAC-SHA256).
 * Format binaire : [version 1 octet][sel 16 octets][IV 12 octets][texte chiffré + tag 16 octets].
 * Aucune donnée ne quitte l'appareil.
 */
object CryptoBox {

    private const val VERSION: Byte = 1
    private const val SALT_LEN = 16
    private const val IV_LEN = 12
    private const val ITERATIONS = 120_000
    private const val KEY_BITS = 256
    private const val TAG_BITS = 128
    private const val TAG_BYTES = TAG_BITS / 8
    private const val HEADER = 1 + SALT_LEN + IV_LEN + TAG_BYTES

    fun encryptBytes(data: ByteArray, password: String): ByteArray {
        val random = SecureRandom()
        val salt = ByteArray(SALT_LEN).also { random.nextBytes(it) }
        val iv = ByteArray(IV_LEN).also { random.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(deriveKey(password, salt), "AES"), GCMParameterSpec(TAG_BITS, iv))
        val encrypted = cipher.doFinal(data)
        val out = ByteArray(1 + SALT_LEN + IV_LEN + encrypted.size)
        out[0] = VERSION
        System.arraycopy(salt, 0, out, 1, SALT_LEN)
        System.arraycopy(iv, 0, out, 1 + SALT_LEN, IV_LEN)
        System.arraycopy(encrypted, 0, out, 1 + SALT_LEN + IV_LEN, encrypted.size)
        return out
    }

    /** Retourne null si le mot de passe est faux ou si les données sont abîmées. */
    fun decryptBytes(data: ByteArray, password: String): ByteArray? {
        if (data.size < HEADER || data[0] != VERSION) return null
        return try {
            val salt = data.copyOfRange(1, 1 + SALT_LEN)
            val iv = data.copyOfRange(1 + SALT_LEN, 1 + SALT_LEN + IV_LEN)
            val encrypted = data.copyOfRange(1 + SALT_LEN + IV_LEN, data.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(deriveKey(password, salt), "AES"), GCMParameterSpec(TAG_BITS, iv))
            cipher.doFinal(encrypted)
        } catch (e: Exception) {
            null
        }
    }

    fun encryptText(text: String, password: String): String =
        Base64.getEncoder().encodeToString(encryptBytes(text.toByteArray(Charsets.UTF_8), password))

    fun decryptText(encoded: String, password: String): String? {
        val bytes = try {
            Base64.getDecoder().decode(encoded)
        } catch (e: Exception) {
            return null
        }
        return decryptBytes(bytes, password)?.toString(Charsets.UTF_8)
    }

    fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    fun sha256Hex(text: String): String = sha256Hex(text.toByteArray(Charsets.UTF_8))

    private fun deriveKey(password: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, ITERATIONS, KEY_BITS)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }
}
