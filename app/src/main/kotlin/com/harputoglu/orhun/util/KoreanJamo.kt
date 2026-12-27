package com.harputoglu.orhun.util

/** Décomposition et composition simples des syllabes Hangul (coréen). */
internal object KoreanJamo {
    val INITIALS = listOf(
        'ㄱ', 'ㄲ', 'ㄴ', 'ㄷ', 'ㄸ', 'ㄹ', 'ㅁ', 'ㅂ', 'ㅃ', 'ㅅ',
        'ㅆ', 'ㅇ', 'ㅈ', 'ㅉ', 'ㅊ', 'ㅋ', 'ㅌ', 'ㅍ', 'ㅎ'
    )
    val MEDIALS = listOf(
        'ㅏ', 'ㅐ', 'ㅑ', 'ㅒ', 'ㅓ', 'ㅔ', 'ㅕ', 'ㅖ', 'ㅗ', 'ㅘ',
        'ㅙ', 'ㅚ', 'ㅛ', 'ㅜ', 'ㅝ', 'ㅞ', 'ㅟ', 'ㅠ', 'ㅡ', 'ㅢ', 'ㅣ'
    )
    val FINALS = listOf(
        ' ', 'ㄱ', 'ㄲ', 'ㄳ', 'ㄴ', 'ㄵ', 'ㄶ', 'ㄷ', 'ㄹ', 'ㄺ',
        'ㄻ', 'ㄼ', 'ㄽ', 'ㄾ', 'ㄿ', 'ㅀ', 'ㅁ', 'ㅂ', 'ㅄ', 'ㅅ',
        'ㅆ', 'ㅇ', 'ㅈ', 'ㅊ', 'ㅋ', 'ㅌ', 'ㅍ', 'ㅎ'
    )

    data class Syllable(val initial: Char, val medial: Char, val final: Char?)

    fun decompose(ch: Char): Syllable? {
        val code = ch.code
        if (code !in 0xAC00..0xD7A3) return null
        val s = code - 0xAC00
        val initial = INITIALS[s / 588]
        val medial = MEDIALS[(s % 588) / 28]
        val finalIdx = s % 28
        return Syllable(initial, medial, if (finalIdx == 0) null else FINALS[finalIdx])
    }

    fun compose(initial: Char, medial: Char, final: Char?): Char? {
        val i = INITIALS.indexOf(initial).takeIf { it >= 0 } ?: return null
        val m = MEDIALS.indexOf(medial).takeIf { it >= 0 } ?: return null
        val f = if (final == null) 0 else FINALS.indexOf(final).takeIf { it > 0 } ?: return null
        return (0xAC00 + i * 588 + m * 28 + f).toChar()
    }

    private val DOUBLE_CONSONANTS = mapOf(
        'ㄲ' to "ㄱㄱ", 'ㄸ' to "ㄷㄷ", 'ㅃ' to "ㅂㅂ", 'ㅆ' to "ㅅㅅ", 'ㅉ' to "ㅈㅈ"
    )

    private val COMPOUND_VOWELS = mapOf(
        'ㅒ' to "ㅑㅐ", 'ㅘ' to "ㅗㅏ", 'ㅙ' to "ㅗㅐ", 'ㅚ' to "ㅗㅣ",
        'ㅝ' to "ㅜㅓ", 'ㅞ' to "ㅜㅔ", 'ㅟ' to "ㅜㅣ", 'ㅢ' to "ㅡㅣ"
    )

    private val COMPOUND_FINALS = mapOf(
        'ㄲ' to "ㄱㄱ", 'ㄳ' to "ㄱㅅ", 'ㄵ' to "ㄴㅈ", 'ㄶ' to "ㄴㅎ",
        'ㄺ' to "ㄹㄱ", 'ㄻ' to "ㄹㅁ", 'ㄼ' to "ㄹㅂ", 'ㄽ' to "ㄹㅅ",
        'ㄾ' to "ㄹㅌ", 'ㄿ' to "ㄹㅍ", 'ㅀ' to "ㄹㅎ", 'ㅄ' to "ㅂㅅ", 'ㅆ' to "ㅅㅅ"
    )

    /** Jamo de base pour le morse coréen (SKATS) : consonnes doublées et voyelles composées développées. */
    fun skatsJamo(text: String): List<Char> {
        val out = mutableListOf<Char>()
        for (ch in text) {
            val syl = decompose(ch)
            if (syl != null) {
                out += expandConsonant(syl.initial)
                out += expandVowel(syl.medial)
                syl.final?.let { out += expandFinal(it) }
            } else if (ch in INITIALS || ch in MEDIALS || ch in FINALS) {
                out += when {
                    ch in MEDIALS -> expandVowel(ch)
                    ch in INITIALS -> expandConsonant(ch)
                    else -> expandFinal(ch)
                }
            }
        }
        return out
    }

    private fun expandConsonant(c: Char): List<Char> =
        DOUBLE_CONSONANTS[c]?.map { it } ?: listOf(c)

    private fun expandVowel(v: Char): List<Char> =
        COMPOUND_VOWELS[v]?.map { it } ?: listOf(v)

    private fun expandFinal(f: Char): List<Char> =
        COMPOUND_FINALS[f]?.map { it } ?: listOf(f)
}
