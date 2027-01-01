package com.harputoglu.orhun.ui.tv

/** Joint mot Unicode : empêche un retour à la ligne entre deux caractères. */
internal const val JA_WORD_JOINER: Char = '\u2060'

private enum class JaCharKind { SPACE, KANJI, HIRAGANA, KATAKANA, PROLONGED, PUNCT_CLOSE, PUNCT_OPEN, OTHER }

private val JA_CLOSE_PUNCT = setOf(
    0x3001, // 、
    0x3002, // 。
    0xFF0C, // ，
    0xFF0E, // ．
    0x30FB, // ・
    0xFF1A, // ：
    0xFF1B, // ；
    0xFF1F, // ？
    0xFF01, // ！
    0x2026, // …
    0x2025, // ‥
    0xFF09, // ）
    0xFF3D, // ］
    0xFF5D, // ｝
    0x300D, // 」
    0x300F, // 』
    0x3011, // 】
    0x3009, // 〉
    0x300B, // 》
    0x3015  // 〕
)

private val JA_OPEN_PUNCT = setOf(
    0xFF08, // （
    0xFF3B, // ［
    0xFF5B, // ｛
    0x300C, // 「
    0x300E, // 『
    0x3010, // 【
    0x3008, // 〈
    0x300A, // 《
    0x3014  // 〔
)

private fun jaKindOf(cp: Int): JaCharKind = when {
    cp == 0x20 || cp == 0x09 || cp == 0x0A || cp == 0x0D || cp == 0x3000 -> JaCharKind.SPACE
    cp in 0x4E00..0x9FFF || cp in 0x3400..0x4DBF || cp == 0x3005 || cp == 0x3007 -> JaCharKind.KANJI
    cp in 0x3040..0x309F -> JaCharKind.HIRAGANA
    cp == 0x30FC || cp == 0xFF70 -> JaCharKind.PROLONGED
    cp in JA_CLOSE_PUNCT -> JaCharKind.PUNCT_CLOSE
    cp in JA_OPEN_PUNCT -> JaCharKind.PUNCT_OPEN
    cp in 0x30A0..0x30FF || cp in 0xFF66..0xFF9F -> JaCharKind.KATAKANA
    else -> JaCharKind.OTHER
}

private fun isJapaneseKind(kind: JaCharKind): Boolean =
    kind == JaCharKind.KANJI ||
        kind == JaCharKind.HIRAGANA ||
        kind == JaCharKind.KATAKANA ||
        kind == JaCharKind.PROLONGED

private fun containsJapanese(text: String): Boolean {
    var i = 0
    while (i < text.length) {
        val cp = text.codePointAt(i)
        if (isJapaneseKind(jaKindOf(cp))) return true
        i += Character.charCount(cp)
    }
    return false
}

/**
 * Ajoute des joints de mots pour les retours à la ligne japonais des cartes TV
 * (écran d'accueil et recommandations du lanceur).
 *
 * Les suites de kanji, de katakana (avec le « ー ») et de hiragana restent
 * entières. La ponctuation japonaise fermante reste avec le mot précédent et
 * la ponctuation ouvrante avec le mot suivant. Un hiragana qui suit un kanji
 * (okurigana ou particule, ex. 文書を作成) reste attaché au mot. Un texte sans
 * caractère japonais est renvoyé tel quel.
 */
internal fun protectJapaneseWords(text: String): String {
    if (text.isEmpty() || !containsJapanese(text)) return text
    val out = StringBuilder(text.length + text.length / 2)
    var prevKind: JaCharKind? = null
    var hiraganaAfterKanji = false
    var i = 0
    while (i < text.length) {
        val cp = text.codePointAt(i)
        val kind = jaKindOf(cp)
        val prev = prevKind
        if (prev != null) {
            val join = when {
                prev == JaCharKind.SPACE || kind == JaCharKind.SPACE -> false
                kind == JaCharKind.PUNCT_CLOSE -> true
                prev == JaCharKind.PUNCT_OPEN -> true
                kind == JaCharKind.PROLONGED -> true
                prev == JaCharKind.PROLONGED && kind == JaCharKind.KATAKANA -> true
                prev == JaCharKind.KATAKANA && kind == JaCharKind.KATAKANA -> true
                prev == JaCharKind.KANJI && kind == JaCharKind.KANJI -> true
                prev == JaCharKind.HIRAGANA && kind == JaCharKind.HIRAGANA -> true
                prev == JaCharKind.KANJI && kind == JaCharKind.HIRAGANA -> true
                prev == JaCharKind.HIRAGANA && kind == JaCharKind.KANJI && hiraganaAfterKanji -> true
                else -> false
            }
            if (join) out.append(JA_WORD_JOINER)
        }
        out.appendCodePoint(cp)
        hiraganaAfterKanji = when (kind) {
            JaCharKind.HIRAGANA -> hiraganaAfterKanji || prev == JaCharKind.KANJI
            else -> false
        }
        prevKind = kind
        i += Character.charCount(cp)
    }
    return out.toString()
}
