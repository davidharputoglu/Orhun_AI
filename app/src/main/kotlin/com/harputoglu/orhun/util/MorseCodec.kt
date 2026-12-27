package com.harputoglu.orhun.util

import java.util.Locale

/**
 * Code Morse pour les 42 langues de l'application.
 * Morse international pour le latin (avec extensions accentuées), morse russe pour
 * le cyrillique, morse arabe, wabun pour le japonais, SKATS pour le coréen.
 * Le hindi et le chinois passent par une translittération latine simplifiée.
 */
object MorseCodec {

    private val LATIN: Map<Char, String> = mapOf(
        'a' to ".-", 'b' to "-...", 'c' to "-.-.", 'd' to "-..", 'e' to ".",
        'f' to "..-.", 'g' to "--.", 'h' to "....", 'i' to "..", 'j' to ".---",
        'k' to "-.-", 'l' to ".-..", 'm' to "--", 'n' to "-.", 'o' to "---",
        'p' to ".--.", 'q' to "--.-", 'r' to ".-.", 's' to "...", 't' to "-",
        'u' to "..-", 'v' to "...-", 'w' to ".--", 'x' to "-..-", 'y' to "-.--",
        'z' to "--.."
    )

    private val DIGITS: Map<Char, String> = mapOf(
        '1' to ".----", '2' to "..---", '3' to "...--", '4' to "....-", '5' to ".....",
        '6' to "-....", '7' to "--...", '8' to "---..", '9' to "----.", '0' to "-----"
    )

    private val PUNCT: Map<Char, String> = mapOf(
        '.' to ".-.-.-", ',' to "--..--", '?' to "..--..", '\'' to ".----.", '!' to "-.-.--",
        '/' to "-..-.", '(' to "-.--.", ')' to "-.--.-", '&' to ".-...", ':' to "---...",
        ';' to "-.-.-.", '=' to "-...-", '+' to ".-.-.", '-' to "-....-", '_' to "..--.-",
        '"' to ".-..-.", '$' to "...-..-", '@' to ".--.-.", '’' to ".----.", '–' to "-....-",
        '—' to "-....-", '«' to ".-..-.", '»' to ".-..-."
    )

    // Extensions accentuées du morse international (usage national).
    private val LATIN_EXTRA: Map<Char, String> = mapOf(
        'é' to "..-..", 'è' to ".-..-", 'à' to ".--.-", 'ç' to "-.-..", 'ñ' to "--.--",
        'ü' to "..--", 'ö' to "---.", 'ä' to ".-.-", 'ğ' to "--.-.", 'ı' to ".-..-",
        'ş' to ".--..", 'ß' to "...--..", 'ə' to ".-.-", 'î' to "..-..", 'ô' to "---.",
        'â' to ".--.-", 'ê' to "..-..", 'û' to "..--", 'ù' to "..--", 'á' to ".--.-",
        'í' to "..", 'ó' to "---", 'ú' to "..-", 'ã' to ".-", 'õ' to "---", 'ý' to "-.--"
    )

    private fun latinDecodeExtras(code: String): Map<Char, String> = when (code) {
        "fr" -> mapOf('é' to "..-..", 'è' to ".-..-", 'à' to ".--.-", 'ç' to "-.-..", 'î' to "..-..")
        "tr" -> mapOf('ç' to "-.-..", 'ğ' to "--.-.", 'ı' to ".-..-", 'ö' to "---.", 'ş' to ".--..", 'ü' to "..--")
        "az" -> mapOf('ç' to "-.-..", 'ğ' to "--.-.", 'ı' to ".-..-", 'ö' to "---.", 'ş' to ".--..", 'ü' to "..--", 'ə' to ".-.-")
        "de" -> mapOf('ä' to ".-.-", 'ö' to "---.", 'ü' to "..--", 'ß' to "...--..")
        "es" -> mapOf('ñ' to "--.--", 'ü' to "..--")
        "pt" -> mapOf('ç' to "-.-..", 'ã' to ".-", 'õ' to "---")
        else -> mapOf('é' to "..-..", 'ç' to "-.-..", 'ñ' to "--.--", 'ü' to "..--", 'ä' to ".-.-", 'ö' to "---.", 'à' to ".--.-")
    }

    private fun digitValue(ch: Char): Int? = when (ch) {
        in '0'..'9' -> ch - '0'
        in '٠'..'٩' -> ch - '٠'
        in '۰'..'۹' -> ch - '۰'
        in '०'..'९' -> ch - '०'
        else -> null
    }

    private fun digitMorse(ch: Char): String? {
        val v = digitValue(ch) ?: return null
        return DIGITS[('0' + v)]
    }

    private fun encodeLines(text: String, charTokens: (Char) -> List<String>): String {
        val lines = text.split('\n')
        return lines.joinToString("\n") { line ->
            val words = line.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            words.mapNotNull { word ->
                val tokens = mutableListOf<String>()
                for (ch in word) tokens += charTokens(ch)
                tokens.joinToString(" ").takeIf { it.isNotEmpty() }
            }.joinToString(" / ")
        }
    }

    private fun decodeLines(text: String, tokenChar: (String) -> String?): String {
        val lines = text.split('\n')
        return lines.joinToString("\n") { line ->
            val words = line.trim().split(Regex("\\s*/\\s*")).filter { it.isNotBlank() }
            words.joinToString(" ") { word ->
                word.trim().split(Regex("\\s+")).mapNotNull { token ->
                    if (token.isEmpty()) null else tokenChar(token)
                }.joinToString("")
            }
        }
    }

    // --- Latin --------------------------------------------------------------

    private fun mappedLatinChar(ch: Char, code: String): Char = when {
        (code == "tr" || code == "az") && ch == 'I' -> 'ı'
        (code == "tr" || code == "az") && ch == 'İ' -> 'i'
        else -> ch.lowercaseChar()
    }

    private fun latinCharTokens(code: String): (Char) -> List<String> = { ch ->
        val out = mutableListOf<String>()
        when {
            digitMorse(ch) != null -> out += digitMorse(ch)!!
            else -> {
                val lower = mappedLatinChar(ch, code)
                val base = LATIN[lower]
                when {
                    base != null -> out += base
                    LATIN_EXTRA[lower] != null -> out += LATIN_EXTRA.getValue(lower)
                    PUNCT[ch] != null -> out += PUNCT.getValue(ch)
                    else -> {
                        val stripped = TextRomanizer.stripDiacritics(ch.toString()).lowercase(Locale.ROOT)
                        for (c in stripped) {
                            LATIN[c]?.let { out += it } ?: PUNCT[c]?.let { out += it } ?: run {
                                digitMorse(c)?.let { out += it }
                            }
                        }
                    }
                }
            }
        }
        out
    }

    private fun encodeLatinMorse(text: String, code: String): String =
        encodeLines(text, latinCharTokens(code))

    private fun decodeLatinMorse(text: String, code: String = "fr"): String {
        val table = HashMap<String, String>()
        for ((ch, m) in LATIN) table[m] = ch.toString()
        for ((ch, m) in DIGITS) table.putIfAbsent(m, ch.toString())
        for ((ch, m) in PUNCT) table[m] = ch.toString()
        for ((ch, m) in latinDecodeExtras(code)) table.putIfAbsent(m, ch.toString())
        return decodeLines(text) { table[it] }
    }

    // --- Cyrillique (morse russe) -------------------------------------------

    private val CYRILLIC: Map<Char, String> = mapOf(
        'а' to ".-", 'б' to "-...", 'в' to ".--", 'г' to "--.", 'д' to "-..",
        'е' to ".", 'ё' to ".", 'ж' to "...-", 'з' to "--..", 'и' to "..",
        'й' to ".---", 'к' to "-.-", 'л' to ".-..", 'м' to "--", 'н' to "-.",
        'о' to "---", 'п' to ".--.", 'р' to ".-.", 'с' to "...", 'т' to "-",
        'у' to "..-", 'ф' to "..-.", 'х' to "....", 'ц' to "-.-.", 'ч' to "---.",
        'ш' to "----", 'щ' to "--.-", 'ъ' to "--.--", 'ы' to "-.--", 'ь' to "-..-",
        'э' to "..-..", 'ю' to "..--", 'я' to ".-.-"
    )

    private val CYRILLIC_EXTRA: Map<Char, String> = mapOf(
        'ә' to ".-.-..", 'ғ' to "--.-.", 'қ' to "-.-.-", 'ң' to "-.--.", 'ө' to "---.-",
        'ұ' to "..--.", 'ү' to "..-.-", 'һ' to "....-..", 'і' to "..-..-.",
        'җ' to "...--..", 'ҫ' to "..---..", 'ҙ' to "--..-..", 'ҡ' to "-.-.-.-",
        'ӑ' to ".-.-..", 'ӗ' to ".-..-..", 'ӳ' to "..-.-..", 'ҕ' to "--.-...",
        'ҥ' to "-.--...", 'ӧ' to "---.-..", 'ӱ' to "..--...", 'ј' to ".---..",
        'ҷ' to "---.-.-"
    )

    private fun encodeCyrillicMorse(text: String): String = encodeLines(text) { ch ->
        val out = mutableListOf<String>()
        when {
            digitMorse(ch) != null -> out += digitMorse(ch)!!
            else -> {
                val lower = ch.lowercaseChar()
                val m = CYRILLIC[lower] ?: CYRILLIC_EXTRA[lower] ?: PUNCT[ch]
                when {
                    m != null -> out += m
                    else -> {
                        val roman = TextRomanizer.cyrillicToLatin(ch.toString()).lowercase(Locale.ROOT)
                        for (c in roman) LATIN[c]?.let { out += it }
                    }
                }
            }
        }
        out
    }

    private fun decodeCyrillicMorse(text: String): String {
        val table = HashMap<String, String>()
        for ((ch, m) in CYRILLIC) table.putIfAbsent(m, ch.toString())
        for ((ch, m) in CYRILLIC_EXTRA) table.putIfAbsent(m, ch.toString())
        for ((ch, m) in DIGITS) table.putIfAbsent(m, ch.toString())
        for ((ch, m) in PUNCT) table.putIfAbsent(m, ch.toString())
        return decodeLines(text) { table[it] }
    }

    // --- Arabe (et ouïghour) ------------------------------------------------

    private val ARABIC: Map<Char, String> = mapOf(
        'ا' to ".-", 'ب' to "-...", 'ت' to "-", 'ث' to "-.-.", 'ج' to ".---",
        'ح' to "....", 'خ' to "---", 'د' to "-..", 'ذ' to "--..", 'ر' to ".-.",
        'ز' to "---.", 'س' to "...", 'ش' to "----", 'ص' to "-..-", 'ض' to "...-",
        'ط' to "..-", 'ظ' to "-.--", 'ع' to ".-.-", 'غ' to "--.", 'ف' to "..-.",
        'ق' to "--.-", 'ك' to "-.-", 'ل' to ".-..", 'م' to "--", 'ن' to "-.",
        'ه' to "..-..", 'و' to ".--", 'ي' to "..", 'ء' to ".", 'ى' to "..-",
        'ة' to ".-.-", 'أ' to ".-", 'إ' to "..", 'آ' to ".-", 'ؤ' to ".--", 'ئ' to ".."
    )

    private val ARABIC_EXTRA_UG: Map<Char, String> = mapOf(
        'پ' to ".--....", 'چ' to "----...", 'ژ' to "--..-...", 'گ' to "--.-...",
        'ڭ' to "-.--...", 'ۋ' to ".--.-...", 'ې' to "..-....", 'ە' to "..-..-...",
        'ھ' to "..-...-", 'ۇ' to "..--.-...", 'ۆ' to "..---...", 'ۈ' to "..--...."
    )

    private val ARABIC_PUNCT: Map<Char, String> = mapOf(
        '،' to "--..--", '؛' to "-.-.-.", '؟' to "..--.."
    )

    private val ARABIC_HARAKAT = setOf(
        '\u064B', '\u064C', '\u064D', '\u064E', '\u064F', '\u0650', '\u0651', '\u0652',
        '\u0653', '\u0654', '\u0655', '\u0656', '\u0657', '\u0658', '\u0670', '\u0640'
    )

    private fun encodeArabicMorse(text: String, code: String): String = encodeLines(text) { ch ->
        val out = mutableListOf<String>()
        when {
            digitMorse(ch) != null -> out += digitMorse(ch)!!
            ch in ARABIC_HARAKAT -> Unit
            else -> {
                val m = ARABIC[ch] ?: (if (code == "ug") ARABIC_EXTRA_UG[ch] else null) ?: PUNCT[ch] ?: ARABIC_PUNCT[ch]
                when {
                    m != null -> out += m
                    ch == 'ل' -> out += ARABIC.getValue('ل')
                    else -> {
                        val roman = TextRomanizer.arabicToLatin(ch.toString()).lowercase(Locale.ROOT)
                        for (c in roman) LATIN[c]?.let { out += it }
                    }
                }
            }
        }
        out
    }

    private fun decodeArabicMorse(text: String, code: String): String {
        val table = HashMap<String, String>()
        for ((ch, m) in ARABIC) table.putIfAbsent(m, ch.toString())
        if (code == "ug") for ((ch, m) in ARABIC_EXTRA_UG) table.putIfAbsent(m, ch.toString())
        for ((ch, m) in DIGITS) table.putIfAbsent(m, ch.toString())
        for ((ch, m) in PUNCT) table.putIfAbsent(m, ch.toString())
        for ((ch, m) in ARABIC_PUNCT) table.putIfAbsent(m, ch.toString())
        return decodeLines(text) { table[it] }
    }

    // --- Japonais (wabun) ---------------------------------------------------

    private val WABUN: Map<Char, String> = mapOf(
        'あ' to "--.--", 'い' to ".-", 'う' to "..-", 'え' to "-.---", 'お' to ".-...",
        'か' to ".-..", 'き' to "-.-..", 'く' to "...-", 'け' to "-.--", 'こ' to "----",
        'さ' to "-.-.-", 'し' to "--.-.", 'す' to "---.-", 'せ' to ".---.", 'そ' to "---.",
        'た' to "-.", 'ち' to "..-.", 'つ' to ".--.", 'て' to ".-.--", 'と' to "..-..",
        'な' to ".-.", 'に' to "-.-.", 'ぬ' to "....", 'ね' to "--.-", 'の' to "..--",
        'は' to "-...", 'ひ' to "--..-", 'ふ' to "--..", 'へ' to ".", 'ほ' to "-..",
        'ま' to "-..-", 'み' to "..-.-", 'む' to "-", 'め' to "-...-", 'も' to "-..-.",
        'や' to ".--", 'ゆ' to "-..--", 'よ' to "--",
        'ら' to "...", 'り' to "--.", 'る' to "-.--.", 'れ' to "---", 'ろ' to ".-.-",
        'わ' to "-.-", 'を' to ".---", 'ん' to ".-.-.", 'ー' to ".--.-"
    )

    private val WABUN_VOICED: Map<Char, Char> = mapOf(
        'が' to 'か', 'ぎ' to 'き', 'ぐ' to 'く', 'げ' to 'け', 'ご' to 'こ',
        'ざ' to 'さ', 'じ' to 'し', 'ず' to 'す', 'ぜ' to 'せ', 'ぞ' to 'そ',
        'だ' to 'た', 'ぢ' to 'ち', 'づ' to 'つ', 'で' to 'て', 'ど' to 'と',
        'ば' to 'は', 'び' to 'ひ', 'ぶ' to 'ふ', 'べ' to 'へ', 'ぼ' to 'ほ'
    )
    private val WABUN_HANDAKU: Map<Char, Char> = mapOf(
        'ぱ' to 'は', 'ぴ' to 'ひ', 'ぷ' to 'ふ', 'ぺ' to 'へ', 'ぽ' to 'ほ'
    )
    private val WABUN_SMALL: Map<Char, Char> = mapOf(
        'ぁ' to 'あ', 'ぃ' to 'い', 'ぅ' to 'う', 'ぇ' to 'え', 'ぉ' to 'お',
        'ゃ' to 'や', 'ゅ' to 'ゆ', 'ょ' to 'よ', 'っ' to 'つ'
    )

    private val WABUN_DECODE_VOICED: Map<Char, Char> = WABUN_VOICED.entries.associate { (v, b) -> b to v }
    private val WABUN_DECODE_HANDAKU: Map<Char, Char> = WABUN_HANDAKU.entries.associate { (v, b) -> b to v }
    private val WABUN_REVERSE: Map<String, Char> = WABUN.entries.associate { it.value to it.key }

    private fun encodeJapaneseMorse(text: String): String {
        val hira = TextRomanizer.katakanaToHiragana(text)
        return encodeLines(hira) { ch ->
            val out = mutableListOf<String>()
            when {
                digitMorse(ch) != null -> out += digitMorse(ch)!!
                ch == '、' -> out += ".-.-.-"
                ch == '。' -> out += ".-.-.."
                ch in WABUN_VOICED -> {
                    out += WABUN.getValue(WABUN_VOICED.getValue(ch))
                    out += ".."
                }
                ch in WABUN_HANDAKU -> {
                    out += WABUN.getValue(WABUN_HANDAKU.getValue(ch))
                    out += "..--."
                }
                ch in WABUN -> out += WABUN.getValue(ch)
                ch in WABUN_SMALL -> out += WABUN.getValue(WABUN_SMALL.getValue(ch))
                PUNCT[ch] != null -> out += PUNCT.getValue(ch)
                ch.code in 0x4E00..0x9FFF || ch.code in 0x3400..0x4DBF -> {
                    val roman = TextRomanizer.hanToLatin(ch.toString()).lowercase(Locale.ROOT)
                    for (c in roman) LATIN[c]?.let { out += it }
                }
                else -> {
                    val roman = TextRomanizer.stripDiacritics(ch.toString()).lowercase(Locale.ROOT)
                    for (c in roman) LATIN[c]?.let { out += it }
                }
            }
            out
        }
    }

    private fun decodeJapaneseMorse(text: String): String {
        val punct = HashMap<String, String>()
        for ((ch, m) in PUNCT) punct[m] = ch.toString()
        punct[".-.-.-"] = "、"
        punct[".-.-.."] = "。"
        val sb = StringBuilder()
        val lines = text.split('\n')
        lines.forEachIndexed { lineIdx, line ->
            if (lineIdx > 0) sb.append('\n')
            val words = line.trim().split(Regex("\\s*/\\s*")).filter { it.isNotBlank() }
            words.forEachIndexed { wi, word ->
                if (wi > 0) sb.append(' ')
                val tokens = word.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
                for (token in tokens) {
                    val digit = DIGITS.entries.firstOrNull { it.value == token }?.key
                    when {
                        digit != null -> sb.append(digit)
                        token == ".." -> {
                            val last = sb.lastOrNull()
                            val voiced = last?.let { WABUN_DECODE_VOICED[it] }
                            if (voiced != null) {
                                sb.setLength(sb.length - 1)
                                sb.append(voiced)
                            } else {
                                sb.append('゛')
                            }
                        }
                        token == "..--." -> {
                            val last = sb.lastOrNull()
                            val handaku = last?.let { WABUN_DECODE_HANDAKU[it] }
                            if (handaku != null) {
                                sb.setLength(sb.length - 1)
                                sb.append(handaku)
                            } else {
                                sb.append('゜')
                            }
                        }
                        WABUN_REVERSE[token] != null -> sb.append(WABUN_REVERSE.getValue(token))
                        punct[token] != null -> sb.append(punct.getValue(token))
                        else -> sb.append('?')
                    }
                }
            }
        }
        return sb.toString()
    }

    // --- Coréen (SKATS) -----------------------------------------------------

    private val SKATS: Map<Char, String> = mapOf(
        'ㄱ' to ".-..", 'ㄴ' to "..-.", 'ㄷ' to "-...", 'ㄹ' to "...-", 'ㅁ' to "--",
        'ㅂ' to ".--", 'ㅅ' to "--.", 'ㅇ' to "-.-", 'ㅈ' to ".--.", 'ㅊ' to "-.-.",
        'ㅋ' to "-..-", 'ㅌ' to "--..", 'ㅍ' to "---", 'ㅎ' to ".---",
        'ㅏ' to ".", 'ㅑ' to "..", 'ㅓ' to "-", 'ㅕ' to "...", 'ㅗ' to ".-", 'ㅛ' to "-.",
        'ㅜ' to "....", 'ㅠ' to ".-.", 'ㅡ' to "-..", 'ㅣ' to "..-", 'ㅐ' to "--.-",
        'ㅔ' to "-.--"
    )
    private val SKATS_REVERSE: Map<String, Char> = SKATS.entries.associate { it.value to it.key }

    private fun encodeKoreanMorse(text: String): String = encodeLines(text) { ch ->
        val out = mutableListOf<String>()
        when {
            digitMorse(ch) != null -> out += digitMorse(ch)!!
            ch in SKATS -> out += SKATS.getValue(ch)
            ch in KoreanJamo.INITIALS || ch in KoreanJamo.MEDIALS || ch in KoreanJamo.FINALS && ch != ' ' -> {
                for (j in KoreanJamo.skatsJamo(ch.toString())) {
                    SKATS[j]?.let { out += it }
                }
            }
            KoreanJamo.decompose(ch) != null -> {
                for (j in KoreanJamo.skatsJamo(ch.toString())) {
                    SKATS[j]?.let { out += it }
                }
            }
            PUNCT[ch] != null -> out += PUNCT.getValue(ch)
            else -> {
                val roman = TextRomanizer.toLatin(ch.toString(), "ko").lowercase(Locale.ROOT)
                for (c in roman) LATIN[c]?.let { out += it }
            }
        }
        out
    }

    private fun decodeKoreanMorse(text: String): String {
        val table = HashMap<String, String>()
        for ((jamo, m) in SKATS) table[m] = jamo.toString()
        for ((ch, m) in DIGITS) table.putIfAbsent(m, ch.toString())
        for ((ch, m) in PUNCT) table.putIfAbsent(m, ch.toString())
        return decodeLines(text) { table[it] }
    }

    // --- API publique -------------------------------------------------------

    fun encode(text: String, languageCode: String): String =
        when (EncodingLanguages.script(languageCode)) {
            EncodingScript.LATIN -> encodeLatinMorse(text, languageCode)
            EncodingScript.CYRILLIC -> encodeCyrillicMorse(text)
            EncodingScript.ARABIC -> encodeArabicMorse(text, languageCode)
            EncodingScript.DEVANAGARI -> encodeLatinMorse(TextRomanizer.devanagariToLatin(text), "hi")
            EncodingScript.JAPANESE -> encodeJapaneseMorse(text)
            EncodingScript.HANGUL -> encodeKoreanMorse(text)
            EncodingScript.HAN -> encodeLatinMorse(TextRomanizer.hanToLatin(text), "zh")
        }

    fun decode(text: String, languageCode: String): String =
        when (EncodingLanguages.script(languageCode)) {
            EncodingScript.LATIN -> decodeLatinMorse(text, languageCode)
            EncodingScript.CYRILLIC -> decodeCyrillicMorse(text)
            EncodingScript.ARABIC -> decodeArabicMorse(text, languageCode)
            EncodingScript.DEVANAGARI -> decodeLatinMorse(text, "hi")
            EncodingScript.JAPANESE -> decodeJapaneseMorse(text)
            EncodingScript.HANGUL -> decodeKoreanMorse(text)
            EncodingScript.HAN -> decodeLatinMorse(text, "zh")
        }

    fun isMorse(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return false
        return trimmed.all { it == '.' || it == '-' || it == ' ' || it == '/' || it == '\n' || it == '\r' || it == '\t' } &&
            (trimmed.contains('.') || trimmed.contains('-'))
    }

    fun transcribe(text: String, languageCode: String): String =
        if (isMorse(text)) decode(text, languageCode) else encode(text, languageCode)
}
