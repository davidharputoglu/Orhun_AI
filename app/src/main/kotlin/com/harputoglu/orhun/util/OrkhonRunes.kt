package com.harputoglu.orhun.util

/**
 * Transcription simplifiée du turc/latin moderne vers les runes vieux-turques
 * (alphabet d'Orkhon, bloc Unicode « Old Turkic » U+10C00–U+10C48).
 *
 * Ce n'est pas une transcription académique : chaque lettre est remplacée par une rune
 * unique (par exemple a/â, ı/i, o/u, ö/ü partagent une rune, comme dans l'écriture d'Orkhon).
 * Les lettres sans équivalent (h, j, v, w, x) et les chiffres restent inchangés.
 */
object OrkhonRunes {

    private const val FIRST = 0x10C00
    private const val LAST = 0x10C48

    private val LETTERS: Map<Char, Int> = mapOf(
        'a' to 0x10C00, 'â' to 0x10C00,
        'e' to 0x10C02,
        'ı' to 0x10C03, 'i' to 0x10C03,
        'o' to 0x10C06, 'u' to 0x10C06,
        'ö' to 0x10C07, 'ü' to 0x10C07,
        'b' to 0x10C09,
        'd' to 0x10C11,
        'g' to 0x10C0D, 'ğ' to 0x10C0D,
        'z' to 0x10C14,
        'y' to 0x10C16,
        'k' to 0x10C1A,
        'l' to 0x10C1E,
        'm' to 0x10C22,
        'n' to 0x10C23, 'ñ' to 0x10C2D,
        'p' to 0x10C2F,
        'c' to 0x10C32, 'ç' to 0x10C32,
        'q' to 0x10C34,
        'r' to 0x10C3A,
        's' to 0x10C3D, 'ş' to 0x10C3F,
        't' to 0x10C43
    )

    /** Table inverse : rune -> lettre latine par défaut (a, ı, o, ö, c, g pour les runes partagées). */
    private val RUNES_TO_LETTER: Map<Int, Char> = mapOf(
        0x10C00 to 'a', 0x10C02 to 'e', 0x10C03 to 'ı', 0x10C06 to 'o', 0x10C07 to 'ö',
        0x10C09 to 'b', 0x10C0D to 'g', 0x10C11 to 'd', 0x10C14 to 'z', 0x10C16 to 'y',
        0x10C1A to 'k', 0x10C1E to 'l', 0x10C22 to 'm', 0x10C23 to 'n', 0x10C2D to 'ñ',
        0x10C2F to 'p', 0x10C32 to 'c', 0x10C34 to 'q', 0x10C3A to 'r', 0x10C3D to 's',
        0x10C3F to 'ş', 0x10C43 to 't'
    )

    /** Rune Unicode pour un point de code (ex. rune(0x10C00) = 𐰀). */
    fun rune(codePoint: Int): String = String(Character.toChars(codePoint))

    /** Vrai pour une rune du bloc de base ou pour le premier caractère d'une rune (paire de substitution). */
    fun isOrkhon(c: Char): Boolean = c.code in FIRST..LAST || c.code in 0xD800..0xDBFF

    fun containsOrkhon(text: String): Boolean {
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            if (cp in FIRST..LAST) return true
            i += Character.charCount(cp)
        }
        return false
    }

    fun toOrkhon(text: String): String {
        val sb = StringBuilder()
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            val mapped = if (Character.isHighSurrogate(ch)) null else LETTERS[ch.lowercaseChar()]
            if (mapped != null) {
                sb.appendCodePoint(mapped)
                i++
            } else {
                val cp = text.codePointAt(i)
                sb.appendCodePoint(cp)
                i += Character.charCount(cp)
            }
        }
        return sb.toString()
    }

    /** Retranscrit des runes Orkhon en lettres latines (les autres caractères restent tels quels). */
    fun fromOrkhon(text: String): String {
        val sb = StringBuilder()
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            val letter = RUNES_TO_LETTER[cp]
            if (letter != null) sb.append(letter) else sb.appendCodePoint(cp)
            i += Character.charCount(cp)
        }
        return sb.toString()
    }

    /** Conversion automatique : runes -> latin si le texte contient des runes, sinon latin -> runes. */
    fun transcribe(text: String): String =
        if (containsOrkhon(text)) fromOrkhon(text) else toOrkhon(text)
}
