package com.harputoglu.orhun.util

import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Verrouillage par code PIN.
 * Le code n'est jamais stocké en clair : on garde un sel aléatoire et une empreinte
 * PBKDF2-HMAC-SHA256 (120 000 itérations, 256 bits) au format « selHex:empreinteHex ».
 */
object PinLock {

    private const val ITERATIONS = 120_000
    private const val KEY_BITS = 256
    private const val SALT_BYTES = 16
    private const val SEPARATOR = ":"

    /** Vrai si le code contient 4 à 8 chiffres. */
    fun isValidPin(pin: String): Boolean = pin.length in 4..8 && pin.all { it.isDigit() }

    /** Calcule l'empreinte à stocker pour un code PIN valide. */
    fun hashPin(pin: String): String {
        require(isValidPin(pin)) { "PIN invalide" }
        val salt = ByteArray(SALT_BYTES).also { SecureRandom().nextBytes(it) }
        val hash = derive(pin, salt)
        return toHex(salt) + SEPARATOR + toHex(hash)
    }

    /** Vérifie un code PIN en temps constant contre l'empreinte stockée. */
    fun verifyPin(pin: String, stored: String): Boolean {
        if (!isValidPin(pin) || stored.isBlank()) return false
        val parts = stored.split(SEPARATOR)
        if (parts.size != 2) return false
        val salt = fromHex(parts[0]) ?: return false
        val expected = fromHex(parts[1]) ?: return false
        val actual = derive(pin, salt)
        if (actual.size != expected.size) return false
        var diff = 0
        for (i in actual.indices) diff = diff or (actual[i].toInt() xor expected[i].toInt())
        return diff == 0
    }

    private fun derive(pin: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, ITERATIONS, KEY_BITS)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun toHex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it) }

    private fun fromHex(hex: String): ByteArray? {
        if (hex.isEmpty() || hex.length % 2 != 0) return null
        return runCatching {
            ByteArray(hex.length / 2) { i -> hex.substring(i * 2, i * 2 + 2).toInt(16).toByte() }
        }.getOrNull()
    }
}
