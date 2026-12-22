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

/**
 * Fonctions pures du motif de verrouillage Android (grille 3x3, points 0..8) :
 * 0 1 2
 * 3 4 5
 * 6 7 8
 * Le motif est encodé par les points séparés par « - » (ex. « 0-4-8 »).
 * L'empreinte utilise PBKDF2-HMAC-SHA256 avec sel aléatoire, comme le PIN.
 */
object PatternLockPure {

    const val MIN_POINTS = 4
    private const val ITERATIONS = 120_000
    private const val KEY_BITS = 256
    private const val SALT_BYTES = 16
    private const val SEPARATOR = ":"

    fun encode(points: List<Int>): String = points.joinToString("-")

    fun parse(encoded: String): List<Int> =
        encoded.trim().split('-').mapNotNull { it.trim().toIntOrNull() }

    /** Vrai si le motif contient au moins 4 points distincts de la grille 3x3. */
    fun isValidPattern(encoded: String): Boolean {
        val points = parse(encoded)
        return points.size >= MIN_POINTS && points.all { it in 0..8 } && points.distinct().size == points.size
    }

    /** Point intermédiaire entre deux points alignés, ou null. */
    fun intermediate(a: Int, b: Int): Int? {
        if (a !in 0..8 || b !in 0..8 || a == b) return null
        val ar = a / 3
        val ac = a % 3
        val br = b / 3
        val bc = b % 3
        return when {
            ar == br && kotlin.math.abs(ac - bc) == 2 -> ar * 3 + 1
            ac == bc && kotlin.math.abs(ar - br) == 2 -> 3 + ac
            kotlin.math.abs(ar - br) == 2 && kotlin.math.abs(ac - bc) == 2 -> 4
            else -> null
        }
    }

    /**
     * Complète le tracé comme Android : si le trait saute un point intermédiaire
     * non encore visité, ce point est ajouté automatiquement.
     */
    fun normalize(points: List<Int>): List<Int> {
        val out = ArrayList<Int>(points.size)
        for (raw in points) {
            if (raw !in 0..8) continue
            if (out.isNotEmpty()) {
                val mid = intermediate(out.last(), raw)
                if (mid != null && mid !in out) out.add(mid)
            }
            if (raw !in out) out.add(raw)
        }
        return out
    }

    /** Encode le motif après normalisation, ou chaîne vide si moins de 4 points. */
    fun encodeNormalized(points: List<Int>): String {
        val normalized = normalize(points)
        return if (normalized.size >= MIN_POINTS) encode(normalized) else ""
    }

    /** Calcule l'empreinte à stocker pour un motif valide. */
    fun hashPattern(encoded: String): String {
        require(isValidPattern(encoded)) { "Motif invalide" }
        val salt = ByteArray(SALT_BYTES).also { SecureRandom().nextBytes(it) }
        val hash = derive(encode(parse(encoded)), salt)
        return toHex(salt) + SEPARATOR + toHex(hash)
    }

    /** Vérifie un motif en temps constant contre l'empreinte stockée. */
    fun verifyPattern(encoded: String, stored: String): Boolean {
        if (!isValidPattern(encoded) || stored.isBlank()) return false
        val parts = stored.split(SEPARATOR)
        if (parts.size != 2) return false
        val salt = fromHex(parts[0]) ?: return false
        val expected = fromHex(parts[1]) ?: return false
        val actual = derive(encode(parse(encoded)), salt)
        if (actual.size != expected.size) return false
        var diff = 0
        for (i in actual.indices) diff = diff or (actual[i].toInt() xor expected[i].toInt())
        return diff == 0
    }

    private fun derive(pattern: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pattern.toCharArray(), salt, ITERATIONS, KEY_BITS)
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
