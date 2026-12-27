package com.harputoglu.orhun.util

import java.text.Normalizer
import java.util.Locale

/**
 * Translittération simplifiée vers les lettres latines, sans réseau.
 * Sert de repli pour le braille, le morse et l'épellation en langue des signes.
 * Les lectures des sinogrammes (pinyin) utilise ICU quand il est disponible.
 */
object TextRomanizer {

    fun stripDiacritics(text: String): String {
        val nfd = Normalizer.normalize(text, Normalizer.Form.NFD)
        val sb = StringBuilder()
        for (ch in nfd) {
            if (Character.getType(ch) == Character.NON_SPACING_MARK.toInt()) continue
            sb.append(
                when (ch) {
                    'ß' -> "ss"
                    'ẞ' -> "SS"
                    'œ' -> "oe"
                    'Œ' -> "OE"
                    'æ' -> "ae"
                    'Æ' -> "AE"
                    'ø', 'Ø' -> "o"
                    'đ', 'Đ' -> "d"
                    'ł', 'Ł' -> "l"
                    'ı' -> "i"
                    'İ' -> "I"
                    'ə', 'Ə' -> "e"
                    'ŋ', 'Ŋ' -> "ng"
                    'þ', 'Þ' -> "th"
                    'ð', 'Ð' -> "d"
                    else -> ch
                }
            )
        }
        return sb.toString()
    }

    private fun isCombining(ch: Char): Boolean =
        Character.getType(ch) == Character.NON_SPACING_MARK.toInt()

    // --- Cyrillique ---------------------------------------------------------
    private val CYRILLIC = mapOf(
        'а' to "a", 'б' to "b", 'в' to "v", 'г' to "g", 'д' to "d", 'е' to "e",
        'ё' to "yo", 'ж' to "zh", 'з' to "z", 'и' to "i", 'й' to "y", 'к' to "k",
        'л' to "l", 'м' to "m", 'н' to "n", 'о' to "o", 'п' to "p", 'р' to "r",
        'с' to "s", 'т' to "t", 'у' to "u", 'ф' to "f", 'х' to "kh", 'ц' to "ts",
        'ч' to "ch", 'ш' to "sh", 'щ' to "shch", 'ъ' to "", 'ы' to "y", 'ь' to "",
        'э' to "e", 'ю' to "yu", 'я' to "ya",
        // Lettres des langues turciques
        'ә' to "a", 'ғ' to "gh", 'қ' to "q", 'ң' to "ng", 'ө' to "o", 'ұ' to "u",
        'ү' to "u", 'һ' to "h", 'і' to "i", 'җ' to "j", 'ҫ' to "s", 'ҙ' to "z",
        'ҡ' to "q", 'ӑ' to "a", 'ӗ' to "e", 'ӳ' to "u", 'ҕ' to "gh", 'ҥ' to "ng",
        'ӧ' to "o", 'ӱ' to "u", 'ј' to "y", 'ҷ' to "ch"
    )

    fun cyrillicToLatin(text: String): String = buildString {
        for (ch in text) {
            val lower = ch.lowercaseChar()
            val mapped = CYRILLIC[lower]
            if (mapped != null) {
                append(if (ch.isUpperCase()) mapped.replaceFirstChar { it.uppercaseChar() } else mapped)
            } else {
                append(ch)
            }
        }
    }

    // --- Arabe --------------------------------------------------------------
    private val ARABIC = mapOf(
        'ا' to "a", 'آ' to "a", 'أ' to "a", 'إ' to "i", 'ؤ' to "u", 'ئ' to "i",
        'ء' to "", 'ب' to "b", 'ت' to "t", 'ث' to "th", 'ج' to "j", 'ح' to "h",
        'خ' to "kh", 'د' to "d", 'ذ' to "dh", 'ر' to "r", 'ز' to "z", 'س' to "s",
        'ش' to "sh", 'ص' to "s", 'ض' to "d", 'ط' to "t", 'ظ' to "z", 'ع' to "a",
        'غ' to "gh", 'ف' to "f", 'ق' to "q", 'ك' to "k", 'ل' to "l", 'م' to "m",
        'ن' to "n", 'ه' to "h", 'و' to "w", 'ي' to "y", 'ى' to "a", 'ة' to "a",
        'پ' to "p", 'چ' to "ch", 'ژ' to "zh", 'گ' to "g", 'ڭ' to "ng", 'ۋ' to "v",
        'ې' to "e", 'ە' to "a", 'ھ' to "h", 'ۇ' to "u", 'ۆ' to "o", 'ۈ' to "u"
    )

    fun arabicToLatin(text: String): String = buildString {
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            if (ch == 'ل' && i + 1 < text.length && text[i + 1] in "اأإآ") {
                append("la")
                i += 2
                continue
            }
            val mapped = ARABIC[ch]
            when {
                mapped != null -> append(mapped)
                isCombining(ch) -> Unit
                ch.code in 0x0600..0x06FF && ch.isLetter() -> Unit
                else -> append(ch)
            }
            i++
        }
    }

    // --- Devanagari ---------------------------------------------------------
    private val DEVANAGARI_VOWELS = mapOf(
        'अ' to "a", 'आ' to "a", 'इ' to "i", 'ई' to "i", 'उ' to "u", 'ऊ' to "u",
        'ऋ' to "ri", 'ए' to "e", 'ऐ' to "ai", 'ओ' to "o", 'औ' to "au",
        'ॲ' to "a", 'ऑ' to "o", 'ऍ' to "e", 'ऎ' to "e", 'ऒ' to "o"
    )
    private val DEVANAGARI_CONSONANTS = mapOf(
        'क' to "k", 'ख' to "kh", 'ग' to "g", 'घ' to "gh", 'ङ' to "ng",
        'च' to "ch", 'छ' to "chh", 'ज' to "j", 'झ' to "jh", 'ञ' to "ny",
        'ट' to "t", 'ठ' to "th", 'ड' to "d", 'ढ' to "dh", 'ण' to "n",
        'त' to "t", 'थ' to "th", 'द' to "d", 'ध' to "dh", 'न' to "n",
        'प' to "p", 'फ' to "ph", 'ब' to "b", 'भ' to "bh", 'म' to "m",
        'य' to "y", 'र' to "r", 'ल' to "l", 'ळ' to "l", 'व' to "v",
        'श' to "sh", 'ष' to "sh", 'स' to "s", 'ह' to "h"
    )
    private val DEVANAGARI_MATRAS = mapOf(
        'ा' to "a", 'ि' to "i", 'ी' to "i", 'ु' to "u", 'ू' to "u", 'ृ' to "ri",
        'े' to "e", 'ै' to "ai", 'ो' to "o", 'ौ' to "au", 'ॅ' to "e", 'ॉ' to "o"
    )
    private val DEVANAGARI_MATRA_CHARS = DEVANAGARI_MATRAS.keys

    fun devanagariToLatin(text: String): String = buildString {
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            when {
                ch in DEVANAGARI_VOWELS -> append(DEVANAGARI_VOWELS[ch])
                ch in DEVANAGARI_CONSONANTS -> {
                    append(DEVANAGARI_CONSONANTS[ch])
                    val next = text.getOrNull(i + 1)
                    val hasVowelAfter = next != null && (
                        next in DEVANAGARI_MATRA_CHARS || next == '्' || next == '़' || next == 'ँ' ||
                            next == 'ं' || next == 'ः'
                        )
                    if (!hasVowelAfter && next != '़') append("a")
                    if (next == '़') {
                        // nukta : la lettre de base suffit dans cette transcription simplifiée.
                        i++
                    }
                }
                ch in DEVANAGARI_MATRAS -> append(DEVANAGARI_MATRAS[ch])
                ch == '्' -> Unit
                ch == 'ं' || ch == 'ँ' -> append("n")
                ch == 'ः' -> append("h")
                ch == '।' -> append(".")
                ch == '॥' -> append("..")
                ch in '०'..'९' -> append(('0' + (ch - '०')))
                isCombining(ch) -> Unit
                ch.code in 0x0900..0x097F && ch.isLetter() -> Unit
                else -> append(ch)
            }
            i++
        }
    }

    // --- Hangul -------------------------------------------------------------
    private fun hangulToLatin(text: String): String = buildString {
        for (ch in text) {
            val code = ch.code
            if (code in 0xAC00..0xD7A3) {
                val s = code - 0xAC00
                val initial = s / 588
                val medial = (s % 588) / 28
                val finalIdx = s % 28
                append(listOf("g", "kk", "n", "d", "tt", "r", "m", "b", "pp", "s", "ss", "", "j", "jj", "ch", "k", "t", "p", "h")[initial])
                append(listOf("a", "ae", "ya", "yae", "eo", "e", "yeo", "ye", "o", "wa", "wae", "oe", "yo", "u", "wo", "we", "wi", "yu", "eu", "ui", "i")[medial])
                if (finalIdx != 0) append(listOf("", "k", "k", "k", "n", "n", "n", "t", "l", "k", "m", "p", "l", "l", "p", "l", "m", "p", "p", "t", "t", "ng", "t", "t", "k", "t", "p", "t")[finalIdx])
            } else {
                append(ch)
            }
        }
    }

    // --- Japonais -----------------------------------------------------------
    private val KANA = mapOf(
        'あ' to "a", 'い' to "i", 'う' to "u", 'え' to "e", 'お' to "o",
        'か' to "ka", 'き' to "ki", 'く' to "ku", 'け' to "ke", 'こ' to "ko",
        'さ' to "sa", 'し' to "shi", 'す' to "su", 'せ' to "se", 'そ' to "so",
        'た' to "ta", 'ち' to "chi", 'つ' to "tsu", 'て' to "te", 'と' to "to",
        'な' to "na", 'に' to "ni", 'ぬ' to "nu", 'ね' to "ne", 'の' to "no",
        'は' to "ha", 'ひ' to "hi", 'ふ' to "fu", 'へ' to "he", 'ほ' to "ho",
        'ま' to "ma", 'み' to "mi", 'む' to "mu", 'め' to "me", 'も' to "mo",
        'や' to "ya", 'ゆ' to "yu", 'よ' to "yo",
        'ら' to "ra", 'り' to "ri", 'る' to "ru", 'れ' to "re", 'ろ' to "ro",
        'わ' to "wa", 'を' to "o", 'ん' to "n",
        'が' to "ga", 'ぎ' to "gi", 'ぐ' to "gu", 'げ' to "ge", 'ご' to "go",
        'ざ' to "za", 'じ' to "ji", 'ず' to "zu", 'ぜ' to "ze", 'ぞ' to "zo",
        'だ' to "da", 'ぢ' to "ji", 'づ' to "zu", 'で' to "de", 'ど' to "do",
        'ば' to "ba", 'び' to "bi", 'ぶ' to "bu", 'べ' to "be", 'ぼ' to "bo",
        'ぱ' to "pa", 'ぴ' to "pi", 'ぷ' to "pu", 'ぺ' to "pe", 'ぽ' to "po",
        'ぁ' to "a", 'ぃ' to "i", 'ぅ' to "u", 'ぇ' to "e", 'ぉ' to "o",
        'ゃ' to "ya", 'ゅ' to "yu", 'ょ' to "yo", 'っ' to "", 'ー' to "-"
    )

    fun katakanaToHiragana(text: String): String = buildString {
        for (ch in text) {
            val c = ch.code
            when {
                c in 0x30A1..0x30F6 -> append((c - 0x60).toChar())
                ch == 'ヴ' -> append("う")
                ch == 'ヵ' -> append("か")
                ch == 'ヶ' -> append("け")
                else -> append(ch)
            }
        }
    }

    fun kanaToLatin(text: String): String = buildString {
        for (ch in text) {
            val mapped = KANA[ch]
            when {
                mapped != null -> append(mapped)
                ch == '、' -> append(",")
                ch == '。' -> append(".")
                ch == '「' || ch == '」' -> append("\"")
                ch.isWhitespace() -> append(ch)
                ch.code in 0x3040..0x30FF -> Unit
                else -> append(ch)
            }
        }
    }

    /** Sinogrammes -> pinyin simplifié avec ICU (repli : caractère inchangé). */
    fun hanToLatin(text: String): String = runCatching {
        val translit = android.icu.text.Transliterator.getInstance("Han-Latin; Latin-ASCII")
        translit.transliterate(text)
    }.getOrElse { text }

    /** Chars japonais non kana (kanji) -> lecture de repli. */
    fun japaneseToLatin(text: String): String {
        val hira = katakanaToHiragana(text)
        val sb = StringBuilder()
        var hanRun = StringBuilder()
        fun flushHan() {
            if (hanRun.isNotEmpty()) {
                sb.append(hanToLatin(hanRun.toString()))
                hanRun = StringBuilder()
            }
        }
        for (ch in hira) {
            if (ch.code in 0x4E00..0x9FFF || ch.code in 0x3400..0x4DBF) {
                hanRun.append(ch)
            } else {
                flushHan()
                sb.append(kanaToLatin(ch.toString()))
            }
        }
        flushHan()
        return sb.toString()
    }

    fun toLatin(text: String, languageCode: String): String =
        when (EncodingLanguages.script(languageCode)) {
            EncodingScript.LATIN -> text
            EncodingScript.CYRILLIC -> cyrillicToLatin(text)
            EncodingScript.ARABIC -> arabicToLatin(text)
            EncodingScript.DEVANAGARI -> devanagariToLatin(text)
            EncodingScript.HANGUL -> hangulToLatin(text)
            EncodingScript.JAPANESE -> japaneseToLatin(text)
            EncodingScript.HAN -> hanToLatin(text)
        }

    /** Lettres latines A-Z (sans accents ni chiffres) pour l'épellation. */
    fun latinLetters(text: String, languageCode: String): List<Char> {
        val roman = stripDiacritics(toLatin(text, languageCode)).uppercase(Locale.ROOT)
        return roman.filter { it in 'A'..'Z' || it in '0'..'9' }.toList()
    }
}
