package com.harputoglu.orhun.util

import java.util.Locale

/**
 * Braille Unicode (cellules de 6 ou 8 points) pour les 42 langues de l'application.
 * Transcription lettre par lettre, simplifiée comme les runes d'Orkhon :
 * les langues non latines utilisent les tables braille de leur écriture.
 */
object BrailleCodec {

    private fun b(vararg dots: Int): Int {
        var bits = 0
        for (d in dots) bits = bits or when (d) {
            1 -> 1; 2 -> 2; 3 -> 4; 4 -> 8; 5 -> 16; 6 -> 32; 7 -> 64; 8 -> 128; else -> 0
        }
        return bits
    }

    private fun brailleChar(bits: Int): Char = (0x2800 + bits).toChar()

    private const val CAP = 0x20 // point 6 : majuscule (convention internationale)
    private const val NUM = 0x3C // points 3-4-5-6 : préfixe numérique

    private val DIGIT_CELLS: Map<Char, Int> = mapOf(
        '1' to b(1), '2' to b(1, 2), '3' to b(1, 4), '4' to b(1, 4, 5), '5' to b(1, 5),
        '6' to b(1, 2, 4), '7' to b(1, 2, 4, 5), '8' to b(1, 2, 5), '9' to b(2, 4), '0' to b(2, 4, 5)
    )
    private val DIGIT_BY_CELL: Map<Int, Char> = DIGIT_CELLS.entries.associate { it.value to it.key }

    private fun digitValue(ch: Char): Int? = when (ch) {
        in '0'..'9' -> ch - '0'
        in '٠'..'٩' -> ch - '٠'
        in '۰'..'۹' -> ch - '۰'
        in '०'..'९' -> ch - '०'
        else -> null
    }

    private fun digitCell(ch: Char): Int? {
        val v = digitValue(ch) ?: return null
        val ascii = ('0' + v)
        return DIGIT_CELLS[ascii]
    }

    private val PUNCT: Map<Char, Int> = linkedMapOf(
        ',' to b(2), ';' to b(2, 3), ':' to b(2, 5), '.' to b(2, 5, 6), '?' to b(2, 6),
        '!' to b(2, 3, 5), '\'' to b(3), '’' to b(3), '"' to b(2, 3, 5, 6), '«' to b(2, 3, 5, 6),
        '»' to b(2, 3, 5, 6), '-' to b(3, 6), '–' to b(3, 6), '—' to b(3, 6),
        '/' to b(3, 4), '(' to b(2, 3, 6), ')' to b(3, 5, 6)
    )

    private fun punctFor(letters: Map<Char, Int>): Map<Char, Int> {
        val used = letters.values.toSet()
        return PUNCT.filterValues { it !in used }
    }

    private fun punctReverse(punct: Map<Char, Int>, used: Set<Int>): Map<Int, Char> {
        val out = linkedMapOf<Int, Char>()
        for ((ch, cell) in punct) {
            if (cell !in used && cell !in out) out[cell] = ch
        }
        return out
    }

    // =====================================================================
    // Latin
    // =====================================================================

    private val LATIN_BASE: Map<Char, Int> = mapOf(
        'a' to b(1), 'b' to b(1, 2), 'c' to b(1, 4), 'd' to b(1, 4, 5), 'e' to b(1, 5),
        'f' to b(1, 2, 4), 'g' to b(1, 2, 4, 5), 'h' to b(1, 2, 5), 'i' to b(2, 4), 'j' to b(2, 4, 5),
        'k' to b(1, 3), 'l' to b(1, 2, 3), 'm' to b(1, 3, 4), 'n' to b(1, 3, 4, 5), 'o' to b(1, 3, 5),
        'p' to b(1, 2, 3, 4), 'q' to b(1, 2, 3, 4, 5), 'r' to b(1, 2, 3, 5), 's' to b(2, 3, 4),
        't' to b(2, 3, 4, 5), 'u' to b(1, 3, 6), 'v' to b(1, 2, 3, 6), 'w' to b(2, 4, 5, 6),
        'x' to b(1, 3, 4, 6), 'y' to b(1, 3, 4, 5, 6), 'z' to b(1, 3, 5, 6)
    )

    private val TURKISH_EXTRAS: Map<Char, Int> = mapOf(
        'ç' to b(1, 6), 'ğ' to b(1, 2, 6), 'ı' to b(3, 5),
        'ö' to b(2, 4, 6), 'ş' to b(1, 4, 6), 'ü' to b(1, 2, 5, 6)
    )

    private val FRENCH_EXTRAS: Map<Char, Int> = mapOf(
        'à' to b(1, 2, 3, 5, 6), 'â' to b(1, 6), 'æ' to b(3, 4, 5), 'ç' to b(1, 2, 3, 4, 6),
        'é' to b(1, 2, 3, 4, 5, 6), 'è' to b(2, 3, 4, 6), 'ê' to b(1, 2, 6), 'ë' to b(1, 2, 4, 6),
        'î' to b(1, 4, 6), 'ï' to b(1, 2, 4, 5, 6), 'ô' to b(1, 4, 5, 6), 'œ' to b(2, 4, 6),
        'ù' to b(2, 3, 4, 5, 6), 'û' to b(1, 5, 6), 'ü' to b(1, 2, 5, 6)
    )

    private val GERMAN_EXTRAS: Map<Char, Int> = mapOf(
        'ä' to b(3, 4, 5), 'ö' to b(2, 4, 6), 'ü' to b(1, 2, 5, 6), 'ß' to b(2, 3, 4, 6)
    )

    private val SPANISH_EXTRAS: Map<Char, Int> = mapOf(
        'ñ' to b(1, 2, 4, 5, 6), 'ü' to b(1, 2, 5, 6)
    )

    private val PORTUGUESE_EXTRAS: Map<Char, Int> = mapOf(
        'ç' to b(1, 2, 3, 4, 6), 'ü' to b(1, 2, 5, 6)
    )

    private fun latinTable(code: String): Map<Char, Int> = LATIN_BASE + when (code) {
        "fr" -> FRENCH_EXTRAS
        "tr" -> TURKISH_EXTRAS
        "de" -> GERMAN_EXTRAS
        "es" -> SPANISH_EXTRAS
        "pt" -> PORTUGUESE_EXTRAS
        "az" -> TURKISH_EXTRAS + mapOf('ə' to b(3, 4, 5))
        "crh" -> TURKISH_EXTRAS + mapOf('ñ' to b(1, 2, 4, 5, 6))
        "gag" -> TURKISH_EXTRAS + mapOf('ä' to b(3, 4, 5))
        "tk" -> TURKISH_EXTRAS + mapOf(
            'ä' to b(3, 4, 5), 'ž' to b(2, 3, 4, 6), 'ň' to b(4, 6),
            'ý' to b(3, 4, 6)
        )
        else -> TURKISH_EXTRAS + mapOf('ə' to b(3, 4, 5))
    }

    private fun mappedLatinChar(ch: Char, code: String): Char = when {
        (code == "tr" || code == "az") && ch == 'I' -> 'ı'
        (code == "tr" || code == "az") && ch == 'İ' -> 'i'
        else -> ch.lowercaseChar()
    }

    private fun upperFor(ch: Char, code: String): Char = when {
        (code == "tr" || code == "az") && ch == 'i' -> 'İ'
        (code == "tr" || code == "az") && ch == 'ı' -> 'I'
        else -> ch.uppercaseChar()
    }

    private fun encodeLatin(text: String, code: String): String {
        val letters = latinTable(code)
        val punct = punctFor(letters)
        val sb = StringBuilder()
        var inNumber = false

        fun add(bits: Int) { sb.append(brailleChar(bits)) }

        for (ch in text) {
            if (ch == '\n') {
                sb.append('\n'); inNumber = false; continue
            }
            if (ch == ' ') {
                add(0); inNumber = false; continue
            }
            val dCell = digitCell(ch)
            if (dCell != null) {
                if (!inNumber) add(NUM)
                add(dCell)
                inNumber = true
                continue
            }
            inNumber = false
            val pCell = punct[ch]
            if (pCell != null) {
                add(pCell); continue
            }
            val mapped = mappedLatinChar(ch, code)
            val lCell = letters[mapped]
            if (lCell != null) {
                if (ch.isUpperCase()) add(CAP)
                add(lCell)
                continue
            }
            val fallback = TextRomanizer.stripDiacritics(ch.toString()).lowercase(Locale.ROOT)
            var emitted = false
            for (f in fallback) {
                val c = letters[f] ?: continue
                if (!emitted && ch.isUpperCase()) add(CAP)
                add(c)
                emitted = true
            }
            if (!emitted) sb.append(ch)
        }
        return sb.toString()
    }

    private fun decodeLatin(text: String, code: String): String {
        val letters = latinTable(code)
        val reverseLetters = letters.entries.associate { (k, v) -> v to k }
        val used = letters.values.toSet()
        val reversePunct = punctReverse(punctFor(letters), used)
        val sb = StringBuilder()
        var numeric = false
        var cap = false

        for (raw in text) {
            if (raw == '\n') {
                sb.append('\n'); numeric = false; cap = false; continue
            }
            if (raw.code !in 0x2800..0x28FF) {
                sb.append(raw); numeric = false; cap = false; continue
            }
            val bits = raw.code - 0x2800
            if (bits == NUM) {
                numeric = true; cap = false; continue
            }
            if (bits == CAP) {
                cap = true; numeric = false; continue
            }
            if (bits == 0) {
                sb.append(' '); numeric = false; cap = false; continue
            }
            if (numeric) {
                val digit = DIGIT_BY_CELL[bits]
                if (digit != null) {
                    sb.append(digit); continue
                }
                numeric = false
            }
            val letter = reverseLetters[bits]
            if (letter != null) {
                sb.append(if (cap) upperFor(letter, code) else letter)
                cap = false
                continue
            }
            val punct = reversePunct[bits]
            if (punct != null) {
                sb.append(punct); cap = false; continue
            }
            sb.append(raw); cap = false
        }
        return sb.toString()
    }

    // =====================================================================
    // Cyrillique
    // =====================================================================

    private val CYRILLIC_BASE: Map<Char, Int> = mapOf(
        'а' to b(1), 'б' to b(1, 2), 'в' to b(2, 4, 5, 6), 'г' to b(1, 2, 4, 5),
        'д' to b(1, 4, 5), 'е' to b(1, 5), 'ё' to b(1, 6), 'ж' to b(2, 4, 5),
        'з' to b(1, 3, 5, 6), 'и' to b(2, 4), 'й' to b(1, 2, 3, 4, 6), 'к' to b(1, 3),
        'л' to b(1, 2, 3), 'м' to b(1, 3, 4), 'н' to b(1, 3, 4, 5), 'о' to b(1, 3, 5),
        'п' to b(1, 2, 3, 4), 'р' to b(1, 2, 3, 5), 'с' to b(2, 3, 4), 'т' to b(2, 3, 4, 5),
        'у' to b(1, 3, 6), 'ф' to b(1, 2, 4), 'х' to b(1, 2, 5), 'ц' to b(1, 4),
        'ч' to b(1, 2, 3, 4, 5), 'ш' to b(1, 5, 6), 'щ' to b(1, 3, 4, 6),
        'ъ' to b(1, 2, 3, 5, 6), 'ы' to b(2, 3, 4, 6), 'ь' to b(2, 3, 4, 5, 6),
        'э' to b(2, 4, 6), 'ю' to b(1, 2, 5, 6), 'я' to b(1, 2, 4, 6)
    )

    // Lettres supplémentaires des langues turciques : points 7 et 8 pour rester distinctes.
    private val CYRILLIC_EXTRAS_ALL: Map<Char, Int> = mapOf(
        'ә' to b(1, 7), 'ғ' to b(1, 2, 4, 5, 7), 'қ' to b(1, 3, 7), 'ң' to b(1, 3, 4, 5, 7),
        'ө' to b(1, 3, 5, 7), 'ұ' to b(1, 3, 6, 7), 'ү' to b(1, 3, 6, 8), 'һ' to b(1, 2, 5, 7),
        'і' to b(2, 4, 7), 'җ' to b(2, 4, 5, 7), 'ҫ' to b(2, 3, 4, 7), 'ҙ' to b(1, 3, 5, 6, 7),
        'ҡ' to b(1, 3, 7, 8), 'ӑ' to b(1, 8), 'ӗ' to b(1, 5, 7), 'ӳ' to b(1, 3, 6, 7, 8),
        'ҕ' to b(1, 2, 4, 5, 7, 8), 'ҥ' to b(1, 3, 4, 5, 8), 'ӧ' to b(1, 3, 5, 8),
        'ӱ' to b(1, 3, 6, 7, 8), 'ј' to b(2, 4, 8), 'ҷ' to b(1, 2, 3, 4, 5, 7)
    )

    private fun cyrillicExtraChars(code: String): Set<Char> = when (code) {
        "kk" -> setOf('ә', 'ғ', 'қ', 'ң', 'ө', 'ұ', 'ү', 'һ', 'і')
        "ky" -> setOf('ң', 'ө', 'ү')
        "tt" -> setOf('ә', 'ө', 'ү', 'җ', 'ң', 'һ')
        "ba" -> setOf('ә', 'ө', 'ү', 'ҫ', 'ҙ', 'ң', 'һ', 'ғ', 'ҡ')
        "cv" -> setOf('ӑ', 'ӗ', 'ҫ', 'ӳ')
        "sah" -> setOf('ҕ', 'ҥ', 'ө', 'ү', 'һ')
        "tyv" -> setOf('ө', 'ү', 'ң')
        "alt" -> setOf('ӧ', 'ӱ', 'ҥ', 'ј')
        "kjh" -> setOf('ғ', 'ӧ', 'ӱ', 'ң', 'і', 'ҷ')
        "cjs" -> setOf('ӧ', 'ӱ', 'ң', 'қ', 'ғ')
        "dlg" -> setOf('һ', 'ҥ', 'ө', 'ү')
        else -> emptySet()
    }

    private fun cyrillicTable(code: String): Map<Char, Int> {
        val extras = CYRILLIC_EXTRAS_ALL.filterKeys { it in cyrillicExtraChars(code) }
        // Langue non listée : on accepte aussi les lettres turciques courantes.
        val baseExtras = if (code !in setOf("kk", "ky", "tt", "ba", "cv", "sah", "tyv", "alt", "kjh", "cjs", "dlg")) {
            CYRILLIC_EXTRAS_ALL.filterKeys {
                it in setOf('ә', 'ғ', 'қ', 'ң', 'ө', 'ұ', 'ү', 'һ', 'і')
            }
        } else emptyMap()
        return CYRILLIC_BASE + baseExtras + extras
    }

    private fun encodeCyrillic(text: String, code: String): String {
        val letters = cyrillicTable(code)
        val punct = punctFor(letters)
        val sb = StringBuilder()
        var inNumber = false
        fun add(bits: Int) { sb.append(brailleChar(bits)) }

        for (ch in text) {
            if (ch == '\n') { sb.append('\n'); inNumber = false; continue }
            if (ch == ' ') { add(0); inNumber = false; continue }
            val dCell = digitCell(ch)
            if (dCell != null) {
                if (!inNumber) add(NUM)
                add(dCell); inNumber = true; continue
            }
            inNumber = false
            val pCell = punct[ch]
            if (pCell != null) { add(pCell); continue }
            val lower = ch.lowercaseChar()
            val lCell = letters[lower]
            if (lCell != null) { add(lCell); continue }
            val roman = TextRomanizer.cyrillicToLatin(ch.toString())
            val mapped = roman.lowercase(Locale.ROOT)
            if (mapped.isNotEmpty() && mapped.all { it in LATIN_BASE }) {
                for (m in mapped) add(LATIN_BASE.getValue(m))
            } else {
                sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun decodeCyrillic(text: String, code: String): String {
        val letters = cyrillicTable(code)
        val reverseLetters = letters.entries.associate { (k, v) -> v to k }
        val baseValues = CYRILLIC_BASE.values.toSet()
        val used = letters.values.toSet()
        val reversePunct = punctReverse(punctFor(letters), used)
        val sb = StringBuilder()
        var numeric = false

        for (raw in text) {
            if (raw == '\n') { sb.append('\n'); numeric = false; continue }
            if (raw.code !in 0x2800..0x28FF) { sb.append(raw); numeric = false; continue }
            val bits = raw.code - 0x2800
            if (bits == NUM) { numeric = true; continue }
            if (bits == 0) { sb.append(' '); numeric = false; continue }
            if (numeric) {
                val digit = DIGIT_BY_CELL[bits]
                if (digit != null) { sb.append(digit); continue }
                numeric = false
            }
            val letter = reverseLetters[bits] ?: reverseLetters[bits and 0x3F]?.takeIf { (bits and 0x3F) in baseValues }
            if (letter != null) { sb.append(letter); continue }
            val punct = reversePunct[bits]
            if (punct != null) { sb.append(punct); continue }
            sb.append(raw)
        }
        return sb.toString()
    }

    // =====================================================================
    // Arabe (et ouïghour)
    // =====================================================================

    private val ARABIC_BASE: Map<Char, Int> = mapOf(
        'ا' to b(1), 'ب' to b(1, 2), 'ت' to b(2, 3, 4, 5), 'ث' to b(1, 4, 5, 6),
        'ج' to b(2, 4, 5), 'ح' to b(1, 5, 6), 'خ' to b(1, 3, 4, 6), 'د' to b(1, 4, 5),
        'ذ' to b(2, 3, 4, 6), 'ر' to b(1, 2, 3, 5), 'ز' to b(1, 3, 5, 6), 'س' to b(2, 3, 4),
        'ش' to b(1, 4, 6), 'ص' to b(1, 2, 3, 4, 6), 'ض' to b(1, 2, 4, 6), 'ط' to b(2, 3, 4, 5, 6),
        'ظ' to b(1, 2, 3, 4, 5, 6), 'ع' to b(1, 2, 3, 5, 6), 'غ' to b(1, 2, 6), 'ف' to b(1, 2, 4),
        'ق' to b(1, 2, 3, 4, 5), 'ك' to b(1, 3), 'ل' to b(1, 2, 3), 'م' to b(1, 3, 4),
        'ن' to b(1, 3, 4, 5), 'ه' to b(1, 2, 5), 'و' to b(2, 4, 5, 6), 'ي' to b(2, 4),
        'ى' to b(1, 3, 5), 'ة' to b(1, 6), 'ء' to b(3), 'أ' to b(3, 4), 'إ' to b(4, 6),
        'آ' to b(3, 4, 5), 'ؤ' to b(1, 2, 5, 6), 'ئ' to b(1, 3, 4, 5, 6)
    )

    private val ARABIC_EXTRAS_UG: Map<Char, Int> = mapOf(
        'پ' to b(1, 2, 7), 'چ' to b(2, 4, 5, 7), 'ژ' to b(1, 3, 5, 6, 7),
        'گ' to b(1, 3, 7), 'ڭ' to b(1, 3, 4, 5, 7), 'ۋ' to b(1, 2, 4, 5, 6),
        'ې' to b(2, 4, 7), 'ە' to b(1, 2, 5, 7), 'ھ' to b(1, 2, 5, 8),
        'ۇ' to b(2, 4, 5, 6, 7), 'ۆ' to b(2, 4, 5, 6, 8), 'ۈ' to b(2, 4, 5, 6, 7, 8)
    )

    private const val ARABIC_LAM_ALEF = 0x27 // points 1-2-3-6

    private val ARABIC_PUNCT: Map<Char, Int> = mapOf(
        '،' to b(2), '؛' to b(2, 3), '؟' to b(2, 6)
    )

    private val ARABIC_HARAKAT = setOf(
        '\u064B', '\u064C', '\u064D', '\u064E', '\u064F', '\u0650', '\u0651', '\u0652',
        '\u0653', '\u0654', '\u0655', '\u0656', '\u0657', '\u0658', '\u0670', '\u0640'
    )

    private fun arabicTable(code: String): Map<Char, Int> =
        ARABIC_BASE + if (code == "ug") ARABIC_EXTRAS_UG else emptyMap()

    private fun encodeArabic(text: String, code: String): String {
        val letters = arabicTable(code)
        val punct = punctFor(letters) + ARABIC_PUNCT.filterValues { it !in letters.values }
        val sb = StringBuilder()
        var inNumber = false
        fun add(bits: Int) { sb.append(brailleChar(bits)) }

        var i = 0
        while (i < text.length) {
            val ch = text[i]
            if (ch == '\n') { sb.append('\n'); inNumber = false; i++; continue }
            if (ch == ' ') { add(0); inNumber = false; i++; continue }
            val dCell = digitCell(ch)
            if (dCell != null) {
                if (!inNumber) add(NUM)
                add(dCell); inNumber = true; i++; continue
            }
            inNumber = false
            val pCell = punct[ch]
            if (pCell != null) { add(pCell); i++; continue }
            if (ch in ARABIC_HARAKAT) { i++; continue }
            if (ch == 'ل' && i + 1 < text.length && text[i + 1] == 'ا') {
                add(ARABIC_LAM_ALEF); i += 2; continue
            }
            val lCell = letters[ch]
            if (lCell != null) { add(lCell); i++; continue }
            sb.append(ch)
            i++
        }
        return sb.toString()
    }

    private fun decodeArabic(text: String, code: String): String {
        val letters = arabicTable(code)
        val reverseLetters = letters.entries.associate { (k, v) -> v to k }
        val used = letters.values.toSet()
        val reversePunct = punctReverse(punctFor(letters) + ARABIC_PUNCT.filterValues { it !in used }, used)
        val sb = StringBuilder()
        var numeric = false

        for (raw in text) {
            if (raw == '\n') { sb.append('\n'); numeric = false; continue }
            if (raw.code !in 0x2800..0x28FF) { sb.append(raw); numeric = false; continue }
            val bits = raw.code - 0x2800
            if (bits == NUM) { numeric = true; continue }
            if (bits == 0) { sb.append(' '); numeric = false; continue }
            if (numeric) {
                val digit = DIGIT_BY_CELL[bits]
                if (digit != null) { sb.append(digit); continue }
                numeric = false
            }
            if (bits == ARABIC_LAM_ALEF) { sb.append("لا"); continue }
            val letter = reverseLetters[bits]
            if (letter != null) { sb.append(letter); continue }
            val punct = reversePunct[bits]
            if (punct != null) { sb.append(punct); continue }
            sb.append(raw)
        }
        return sb.toString()
    }

    // =====================================================================
    // Devanagari (hindi)
    // =====================================================================

    private val DEVA_INDEPENDENT: Map<Char, Int> = mapOf(
        'अ' to b(1), 'आ' to b(3, 4, 5), 'इ' to b(2, 4), 'ई' to b(3, 5), 'उ' to b(1, 3, 6),
        'ऊ' to b(1, 2, 5, 6), 'ऋ' to b(1, 2, 3, 5), 'ए' to b(1, 5), 'ऐ' to b(3, 4),
        'ओ' to b(1, 3, 5), 'औ' to b(2, 4, 6)
    )

    private val DEVA_CONSONANTS: Map<Char, Int> = mapOf(
        'क' to b(1, 3), 'ख' to b(4, 6), 'ग' to b(1, 2, 4, 5), 'घ' to b(1, 2, 6), 'ङ' to b(3, 4, 6),
        'च' to b(1, 4), 'छ' to b(1, 6), 'ज' to b(2, 4, 5), 'झ' to b(3, 5, 6), 'ञ' to b(2, 5),
        'ट' to b(2, 3, 4, 5, 6), 'ठ' to b(2, 4, 5, 6), 'ड' to b(1, 2, 4, 6), 'ढ' to b(1, 2, 3, 4, 5, 6),
        'ण' to b(3, 4, 5, 6), 'त' to b(2, 3, 4, 5), 'थ' to b(1, 4, 5, 6), 'द' to b(1, 4, 5),
        'ध' to b(2, 3, 4, 6), 'न' to b(1, 3, 4, 5), 'प' to b(1, 2, 3, 4), 'फ' to b(2, 3, 5),
        'ब' to b(1, 2), 'भ' to b(4, 5), 'म' to b(1, 3, 4), 'य' to b(1, 3, 4, 5, 6),
        'र' to b(1, 2, 3, 5), 'ल' to b(1, 2, 3), 'ळ' to b(4, 5, 6), 'व' to b(1, 2, 3, 6),
        'श' to b(1, 4, 6), 'ष' to b(1, 2, 3, 4, 6), 'स' to b(2, 3, 4), 'ह' to b(1, 2, 5)
    )

    private val DEVA_SIGNS: Map<Char, Int> = mapOf(
        'ा' to b(3, 4, 5), 'ि' to b(2, 4), 'ी' to b(3, 5), 'ु' to b(1, 3, 6), 'ू' to b(1, 2, 5, 6),
        'ृ' to b(1, 2, 3, 5), 'े' to b(1, 5), 'ै' to b(3, 4), 'ो' to b(1, 3, 5), 'ौ' to b(2, 4, 6),
        'ं' to b(5, 6), 'ँ' to b(3), 'ः' to b(6), '्' to b(4)
    )

    private val DEVA_SIGN_ONLY = setOf('ं', 'ँ', 'ः', '्')
    private val DEVA_ENCODE: Map<Char, Int> = DEVA_INDEPENDENT + DEVA_CONSONANTS + DEVA_SIGNS
    private val DEVA_NUM = b(1, 3, 5, 6) // évite le conflit entre ण et le signe numérique standard

    private fun encodeDevanagari(text: String): String {
        val letters = DEVA_ENCODE
        val used = letters.values.toSet()
        val punct = punctFor(letters)
        val sb = StringBuilder()
        var inNumber = false
        fun add(bits: Int) { sb.append(brailleChar(bits)) }

        for (ch in text) {
            if (ch == '\n') { sb.append('\n'); inNumber = false; continue }
            if (ch == ' ') { add(0); inNumber = false; continue }
            val dCell = digitCell(ch)
            if (dCell != null) {
                if (!inNumber) add(DEVA_NUM)
                add(dCell); inNumber = true; continue
            }
            inNumber = false
            if (ch in DEVA_ENCODE) { add(DEVA_ENCODE.getValue(ch)); continue }
            val pCell = punct[ch]
            if (pCell != null) { add(pCell); continue }
            if (ch == 'ॐ') {
                add(DEVA_INDEPENDENT.getValue('ओ'))
                add(b(5, 6))
                continue
            }
            if (ch == '़' || ch == 'ऽ') continue
            if (Character.getType(ch) == Character.NON_SPACING_MARK.toInt()) continue
            sb.append(ch)
        }
        return sb.toString()
    }

    private fun decodeDevanagari(text: String): String {
        val reverseConsonants = DEVA_CONSONANTS.entries.associate { it.value to it.key }
        val reverseVowels = DEVA_INDEPENDENT.entries.associate { it.value to it.key }
        val reverseSignsOnly = DEVA_SIGNS.filterKeys { it in DEVA_SIGN_ONLY }.entries.associate { it.value to it.key }
        val reverseMatras = DEVA_SIGNS.filterKeys { it !in DEVA_SIGN_ONLY }.entries.associate { it.value to it.key }
        val used = DEVA_ENCODE.values.toSet()
        val reversePunct = punctReverse(punctFor(DEVA_ENCODE), used)
        val sb = StringBuilder()
        var numeric = false
        var matraContext = false

        for (raw in text) {
            if (raw == '\n') { sb.append('\n'); numeric = false; matraContext = false; continue }
            if (raw.code !in 0x2800..0x28FF) { sb.append(raw); numeric = false; matraContext = false; continue }
            val bits = raw.code - 0x2800
            if (bits == DEVA_NUM) { numeric = true; matraContext = false; continue }
            if (bits == 0) { sb.append(' '); numeric = false; matraContext = false; continue }
            if (numeric) {
                val digit = DIGIT_BY_CELL[bits]
                if (digit != null) { sb.append(digit); continue }
                numeric = false
            }
            val consonant = reverseConsonants[bits]
            if (consonant != null) {
                sb.append(consonant); matraContext = true; continue
            }
            val signOnly = reverseSignsOnly[bits]
            if (signOnly != null) {
                sb.append(signOnly)
                matraContext = signOnly == '्'
                continue
            }
            val matra = if (matraContext) reverseMatras[bits] else null
            if (matra != null) {
                sb.append(matra); matraContext = false; continue
            }
            val vowel = reverseVowels[bits]
            if (vowel != null) {
                sb.append(vowel); matraContext = false; continue
            }
            val punct = reversePunct[bits]
            if (punct != null) {
                sb.append(punct); matraContext = false; continue
            }
            sb.append(raw); matraContext = false
        }
        return sb.toString()
    }

    // =====================================================================
    // Japonais (tenji)
    // =====================================================================

    private val HIRAGANA_CELLS: Map<Char, Int> = mapOf(
        'あ' to b(1), 'い' to b(1, 2), 'う' to b(1, 4), 'え' to b(1, 2, 4), 'お' to b(2, 4),
        'か' to b(1, 6), 'き' to b(1, 2, 6), 'く' to b(1, 4, 6), 'け' to b(1, 2, 4, 6), 'こ' to b(2, 4, 6),
        'さ' to b(1, 5, 6), 'し' to b(1, 2, 5, 6), 'す' to b(1, 4, 5, 6), 'せ' to b(1, 2, 4, 5, 6), 'そ' to b(2, 4, 5, 6),
        'た' to b(1, 3, 5), 'ち' to b(1, 2, 3, 5), 'つ' to b(1, 3, 4, 5), 'て' to b(1, 2, 3, 4, 5), 'と' to b(2, 3, 4, 5),
        'な' to b(1, 3), 'に' to b(1, 2, 3), 'ぬ' to b(1, 3, 4), 'ね' to b(1, 2, 3, 4), 'の' to b(2, 3, 4),
        'は' to b(1, 3, 6), 'ひ' to b(1, 2, 3, 6), 'ふ' to b(1, 3, 4, 6), 'へ' to b(1, 2, 3, 4, 6), 'ほ' to b(2, 3, 4, 6),
        'ま' to b(1, 3, 5, 6), 'み' to b(1, 2, 3, 5, 6), 'む' to b(1, 3, 4, 5, 6), 'め' to b(1, 2, 3, 4, 5, 6), 'も' to b(2, 3, 4, 5, 6),
        'や' to b(3, 4), 'ゆ' to b(3, 4, 6), 'よ' to b(3, 4, 5),
        'ら' to b(1, 5), 'り' to b(1, 2, 5), 'る' to b(1, 4, 5), 'れ' to b(1, 2, 4, 5), 'ろ' to b(2, 4, 5),
        'わ' to b(3), 'を' to b(3, 5), 'ん' to b(3, 5, 6), 'っ' to b(2), 'ー' to b(2, 5)
    )

    private val SMALL_KANA: Map<Char, Char> = mapOf(
        'ぁ' to 'あ', 'ぃ' to 'い', 'ぅ' to 'う', 'ぇ' to 'え', 'ぉ' to 'お',
        'ゃ' to 'や', 'ゅ' to 'ゆ', 'ょ' to 'よ'
    )

    private val VOICED_BASE: Map<Char, Char> = mapOf(
        'が' to 'か', 'ぎ' to 'き', 'ぐ' to 'く', 'げ' to 'け', 'ご' to 'こ',
        'ざ' to 'さ', 'じ' to 'し', 'ず' to 'す', 'ぜ' to 'せ', 'ぞ' to 'そ',
        'だ' to 'た', 'ぢ' to 'ち', 'づ' to 'つ', 'で' to 'て', 'ど' to 'と',
        'ば' to 'は', 'び' to 'ひ', 'ぶ' to 'ふ', 'べ' to 'へ', 'ぼ' to 'ほ',
        'ぱ' to 'は', 'ぴ' to 'ひ', 'ぷ' to 'ふ', 'ぺ' to 'へ', 'ぽ' to 'ほ'
    )
    private val HANDAKUTEN_KANA = setOf('ぱ', 'ぴ', 'ぷ', 'ぺ', 'ぽ')

    private val YOON_PREV: Map<Char, Pair<Char, Int>> = mapOf(
        'き' to ('か' to b(4)), 'ぎ' to ('か' to b(4, 5)),
        'し' to ('さ' to b(4)), 'じ' to ('さ' to b(4, 5)),
        'ち' to ('た' to b(4)), 'ぢ' to ('た' to b(4, 5)),
        'に' to ('な' to b(4)),
        'ひ' to ('は' to b(4)), 'び' to ('は' to b(4, 5)), 'ぴ' to ('は' to b(4, 6)),
        'み' to ('ま' to b(4)),
        'り' to ('ら' to b(4))
    )

    private val YOON_ROWS: Map<Char, Triple<Char, Char, Char>> = mapOf(
        'か' to Triple('か', 'く', 'こ'), 'さ' to Triple('さ', 'す', 'そ'),
        'た' to Triple('た', 'つ', 'と'), 'な' to Triple('な', 'ぬ', 'の'),
        'は' to Triple('は', 'ふ', 'ほ'), 'ま' to Triple('ま', 'む', 'も'),
        'ら' to Triple('ら', 'る', 'ろ')
    )

    private val YOON_DECODE: Map<Char, Triple<String?, String?, String?>> = mapOf(
        'か' to Triple("きゃ", "ぎゃ", null), 'く' to Triple("きゅ", "ぎゅ", null), 'こ' to Triple("きょ", "ぎょ", null),
        'さ' to Triple("しゃ", "じゃ", null), 'す' to Triple("しゅ", "じゅ", null), 'そ' to Triple("しょ", "じょ", null),
        'た' to Triple("ちゃ", "ぢゃ", null), 'つ' to Triple("ちゅ", "ぢゅ", null), 'と' to Triple("ちょ", "ぢょ", null),
        'な' to Triple("にゃ", null, null), 'ぬ' to Triple("にゅ", null, null), 'の' to Triple("にょ", null, null),
        'は' to Triple("ひゃ", "びゃ", "ぴゃ"), 'ふ' to Triple("ひゅ", "びゅ", "ぴゅ"), 'ほ' to Triple("ひょ", "びょ", "ぴょ"),
        'ま' to Triple("みゃ", null, null), 'む' to Triple("みゅ", null, null), 'も' to Triple("みょ", null, null),
        'ら' to Triple("りゃ", null, null), 'る' to Triple("りゅ", null, null), 'ろ' to Triple("りょ", null, null)
    )

    private val JAPANESE_PUNCT: Map<Char, Int> = mapOf(
        '。' to b(2, 5, 6), '、' to b(2, 3, 6), '?' to b(2, 6), '!' to b(2, 3, 5),
        '"' to b(2, 3, 5, 6), '-' to b(3, 6), '「' to b(2, 3, 5, 6), '」' to b(2, 3, 5, 6)
    )

    private val JAPANESE_USED: Set<Int> = HIRAGANA_CELLS.values.toSet() +
        setOf(b(4), b(5), b(6), b(4, 5), b(4, 6))

    private fun encodeJapanese(text: String): String {
        val hira = TextRomanizer.katakanaToHiragana(text)
        val punct = JAPANESE_PUNCT.filterValues { it !in JAPANESE_USED }
        val sb = StringBuilder()
        var inNumber = false
        fun add(bits: Int) { sb.append(brailleChar(bits)) }

        var i = 0
        while (i < hira.length) {
            val ch = hira[i]
            if (ch == '\n') { sb.append('\n'); inNumber = false; i++; continue }
            if (ch == ' ' || ch == '\u3000') { add(0); inNumber = false; i++; continue }
            val dCell = digitCell(ch)
            if (dCell != null) {
                if (!inNumber) add(NUM)
                add(dCell); inNumber = true; i++; continue
            }
            inNumber = false
            // Contraction : petite kana ゃ, ゅ, ょ après une kana de la bonne série.
            val next = hira.getOrNull(i + 1)
            val yoonPrev = YOON_PREV[ch]
            if (next != null && next in setOf('ゃ', 'ゅ', 'ょ') && yoonPrev != null) {
                val row = YOON_ROWS.getValue(yoonPrev.first)
                val rowKana = when (next) {
                    'ゃ' -> row.first
                    'ゅ' -> row.second
                    else -> row.third
                }
                add(yoonPrev.second)
                add(HIRAGANA_CELLS.getValue(rowKana))
                i += 2
                continue
            }
            val voicedBase = VOICED_BASE[ch]
            if (voicedBase != null) {
                add(if (ch in HANDAKUTEN_KANA) b(6) else b(5))
                add(HIRAGANA_CELLS.getValue(voicedBase))
                i++
                continue
            }
            val small = SMALL_KANA[ch]
            if (small != null) {
                add(HIRAGANA_CELLS.getValue(small)); i++; continue
            }
            val kCell = HIRAGANA_CELLS[ch]
            if (kCell != null) { add(kCell); i++; continue }
            val pCell = punct[ch]
            if (pCell != null) { add(pCell); i++; continue }
            val pGeneric = PUNCT[ch]?.takeIf { it !in JAPANESE_USED }
            if (pGeneric != null) { add(pGeneric); i++; continue }
            // Kanji et autres signes restent tels quels (pas de lecture kana hors ligne).
            sb.append(ch)
            i++
        }
        return sb.toString()
    }

    private fun decodeJapanese(text: String): String {
        val reverseKana = HIRAGANA_CELLS.entries.associate { it.value to it.key }
        val reversePunct = (JAPANESE_PUNCT + PUNCT.filterValues { it !in JAPANESE_USED })
            .filterValues { it !in reverseKana && it !in JAPANESE_USED }
            .entries.associate { it.value to it.key }
        val reverseVoice = VOICED_BASE.entries.associate { (voiced, base) -> base to voiced }
        val reverseHandaku = mapOf('は' to 'ぱ', 'ひ' to 'ぴ', 'ふ' to 'ぷ', 'へ' to 'ぺ', 'ほ' to 'ぽ')
        val sb = StringBuilder()
        var numeric = false
        var yoon = false
        var voice = 0 // 0 = aucun, 1 = dakuten, 2 = handakuten

        for (raw in text) {
            if (raw == '\n') { sb.append('\n'); numeric = false; yoon = false; voice = 0; continue }
            if (raw.code !in 0x2800..0x28FF) { sb.append(raw); numeric = false; yoon = false; voice = 0; continue }
            val bits = raw.code - 0x2800
            if (bits == NUM) { numeric = true; yoon = false; voice = 0; continue }
            if (bits == b(4)) { yoon = true; continue }
            if (bits == b(5)) { voice = 1; continue }
            if (bits == b(6)) { voice = 2; continue }
            if (bits == b(4, 5)) { yoon = true; voice = 1; continue }
            if (bits == b(4, 6)) { yoon = true; voice = 2; continue }
            if (bits == 0) { sb.append(' '); numeric = false; yoon = false; voice = 0; continue }
            if (numeric) {
                val digit = DIGIT_BY_CELL[bits]
                if (digit != null) { sb.append(digit); continue }
                numeric = false
            }
            val kana = reverseKana[bits]
            if (kana != null) {
                var out: String = kana.toString()
                if (yoon) {
                    val triple = YOON_DECODE[kana]
                    val contracted = when (voice) {
                        1 -> triple?.second
                        2 -> triple?.third
                        else -> triple?.first
                    }
                    out = contracted ?: kana.toString()
                } else if (voice == 1) {
                    out = (reverseVoice[kana] ?: kana).toString()
                } else if (voice == 2) {
                    out = (reverseHandaku[kana] ?: kana).toString()
                }
                sb.append(out)
                yoon = false
                voice = 0
                continue
            }
            val punct = reversePunct[bits]
            if (punct != null) {
                sb.append(punct); yoon = false; voice = 0; continue
            }
            sb.append(raw); yoon = false; voice = 0
        }
        return sb.toString()
    }

    // =====================================================================
    // Coréen (hangeul jeomja)
    // =====================================================================

    private val KOREAN_INITIALS: Map<Char, Int> = mapOf(
        'ㄱ' to b(4), 'ㄴ' to b(1, 4), 'ㄷ' to b(2, 4), 'ㄹ' to b(5), 'ㅁ' to b(1, 5),
        'ㅂ' to b(4, 5), 'ㅅ' to b(6), 'ㅇ' to b(1, 2, 4, 5), 'ㅈ' to b(4, 6), 'ㅊ' to b(5, 6),
        'ㅋ' to b(1, 2, 4), 'ㅌ' to b(1, 2, 5), 'ㅍ' to b(1, 4, 5), 'ㅎ' to b(2, 4, 5)
    )
    private val KOREAN_TENSE: Map<Char, Pair<Char, Char>> = mapOf(
        'ㄲ' to ('ㄱ' to 'ㄲ'), 'ㄸ' to ('ㄷ' to 'ㄸ'), 'ㅃ' to ('ㅂ' to 'ㅃ'),
        'ㅆ' to ('ㅅ' to 'ㅆ'), 'ㅉ' to ('ㅈ' to 'ㅉ')
    )
    private val KOREAN_VOWELS: Map<Char, List<Int>> = mapOf(
        'ㅏ' to listOf(b(1, 2, 6)), 'ㅑ' to listOf(b(3, 4, 5)), 'ㅓ' to listOf(b(2, 3, 4)),
        'ㅕ' to listOf(b(1, 5, 6)), 'ㅗ' to listOf(b(1, 3, 6)), 'ㅛ' to listOf(b(3, 4, 6)),
        'ㅜ' to listOf(b(1, 3, 4)), 'ㅠ' to listOf(b(1, 4, 6)), 'ㅡ' to listOf(b(2, 4, 6)),
        'ㅣ' to listOf(b(1, 3, 5)), 'ㅐ' to listOf(b(1, 2, 3, 5)), 'ㅔ' to listOf(b(1, 3, 4, 5)),
        'ㅖ' to listOf(b(3, 4)), 'ㅚ' to listOf(b(1, 3, 4, 5, 6)), 'ㅢ' to listOf(b(2, 4, 5, 6)),
        'ㅒ' to listOf(b(3, 4, 5), b(1, 2, 3, 5)), 'ㅘ' to listOf(b(1, 2, 3, 6)),
        'ㅙ' to listOf(b(1, 2, 3, 6), b(1, 2, 3, 5)), 'ㅝ' to listOf(b(1, 2, 3, 4)),
        'ㅞ' to listOf(b(1, 2, 3, 4), b(1, 2, 3, 5)), 'ㅟ' to listOf(b(1, 3, 4), b(1, 2, 3, 5))
    )
    private val KOREAN_FINALS: Map<Char, List<Int>> = mapOf(
        'ㄱ' to listOf(b(1)), 'ㄴ' to listOf(b(2, 5)), 'ㄷ' to listOf(b(3, 5)), 'ㄹ' to listOf(b(2)),
        'ㅁ' to listOf(b(2, 6)), 'ㅂ' to listOf(b(1, 2)), 'ㅅ' to listOf(b(3)), 'ㅇ' to listOf(b(2, 3, 5, 6)),
        'ㅈ' to listOf(b(1, 3)), 'ㅊ' to listOf(b(2, 3)), 'ㅋ' to listOf(b(2, 3, 5)),
        'ㅌ' to listOf(b(2, 3, 6)), 'ㅍ' to listOf(b(2, 5, 6)), 'ㅎ' to listOf(b(3, 5, 6)),
        'ㄲ' to listOf(b(1), b(1)), 'ㄳ' to listOf(b(1), b(3)), 'ㄵ' to listOf(b(2, 5), b(1, 3)),
        'ㄶ' to listOf(b(2, 5), b(3, 5, 6)), 'ㄺ' to listOf(b(2), b(1)), 'ㄻ' to listOf(b(2), b(2, 6)),
        'ㄼ' to listOf(b(2), b(1, 2)), 'ㄽ' to listOf(b(2), b(3)), 'ㄾ' to listOf(b(2), b(2, 3, 6)),
        'ㄿ' to listOf(b(2), b(2, 5, 6)), 'ㅀ' to listOf(b(2), b(3, 5, 6)), 'ㅄ' to listOf(b(1, 2), b(3)),
        'ㅆ' to listOf(b(3), b(3))
    )

    private val KOREAN_VOWEL_BY_SEQ: Map<List<Int>, Char> = KOREAN_VOWELS.entries.associate { it.value to it.key }
    private val KOREAN_FINAL_BY_SEQ: Map<List<Int>, Char> = KOREAN_FINALS.entries.associate { it.value to it.key }
    private val KOREAN_INITIAL_BY_CELL: Map<Int, Char> = KOREAN_INITIALS.entries.associate { it.value to it.key }

    private val KOREAN_PUNCT: Map<Char, Int> = run {
        val used = (KOREAN_INITIALS.values + KOREAN_VOWELS.values.flatten() + KOREAN_FINALS.values.flatten()).toSet() +
            setOf(b(6), NUM)
        PUNCT.filterValues { it !in used }
    }

    private fun encodeKorean(text: String): String {
        val sb = StringBuilder()
        var inNumber = false
        fun add(bits: Int) { sb.append(brailleChar(bits)) }
        fun addInitial(c: Char) {
            val tense = KOREAN_TENSE[c]
            if (tense != null) {
                add(b(6))
                add(KOREAN_INITIALS.getValue(tense.first))
            } else {
                val cell = KOREAN_INITIALS[c]
                if (cell != null) add(cell)
            }
        }
        fun addVowel(v: Char) {
            KOREAN_VOWELS[v]?.forEach { add(it) }
        }
        fun addFinal(f: Char) {
            KOREAN_FINALS[f]?.forEach { add(it) }
        }

        for (ch in text) {
            if (ch == '\n') { sb.append('\n'); inNumber = false; continue }
            if (ch == ' ') { add(0); inNumber = false; continue }
            val dCell = digitCell(ch)
            if (dCell != null) {
                if (!inNumber) add(NUM)
                add(dCell); inNumber = true; continue
            }
            inNumber = false
            val syl = KoreanJamo.decompose(ch)
            if (syl != null) {
                if (syl.initial != 'ㅇ') addInitial(syl.initial)
                addVowel(syl.medial)
                syl.final?.let { addFinal(it) }
                continue
            }
            if (ch in KOREAN_INITIALS || ch in KOREAN_TENSE) { addInitial(ch); continue }
            if (ch in KOREAN_VOWELS) { addVowel(ch); continue }
            if (ch in KOREAN_FINALS) { addFinal(ch); continue }
            val pCell = KOREAN_PUNCT[ch]
            if (pCell != null) { add(pCell); continue }
            sb.append(ch)
        }
        return sb.toString()
    }

    private fun nextCellBits(text: String, from: Int): Int? {
        if (from >= text.length) return null
        val c = text[from]
        if (c.code !in 0x2800..0x28FF) return null
        return c.code - 0x2800
    }

    private fun decodeKorean(text: String): String {
        val reversePunct = punctReverse(KOREAN_PUNCT, KOREAN_PUNCT.values.toSet())
        val sb = StringBuilder()
        var numeric = false
        var i = 0

        fun matchSeq(map: Map<List<Int>, Char>, index: Int): Pair<Char, Int>? {
            val a = nextCellBits(text, index) ?: return null
            val b2 = nextCellBits(text, index + 1)
            if (b2 != null) {
                val c2 = map[listOf(a, b2)]
                if (c2 != null) return c2 to 2
            }
            val c1 = map[listOf(a)]
            if (c1 != null) return c1 to 1
            return null
        }

        while (i < text.length) {
            val raw = text[i]
            if (raw == '\n') { sb.append('\n'); numeric = false; i++; continue }
            if (raw.code !in 0x2800..0x28FF) { sb.append(raw); numeric = false; i++; continue }
            val bits = raw.code - 0x2800
            if (bits == NUM) { numeric = true; i++; continue }
            if (bits == 0) { sb.append(' '); numeric = false; i++; continue }
            if (numeric) {
                val digit = DIGIT_BY_CELL[bits]
                if (digit != null) { sb.append(digit); i++; continue }
                numeric = false
            }
            val punct = reversePunct[bits]
            if (punct != null) { sb.append(punct); i++; continue }

            // Début de syllabe : consonne initiale (ou ㅇ muet), puis voyelle, puis finale.
            var initial: Char = 'ㅇ'
            var consumed = 0
            if (bits == b(6)) {
                val nb = nextCellBits(text, i + 1)
                val nextInitial = nb?.let { KOREAN_INITIAL_BY_CELL[it] }
                if (nextInitial != null) {
                    val double = when (nextInitial) {
                        'ㄱ' -> 'ㄲ'; 'ㄷ' -> 'ㄸ'; 'ㅂ' -> 'ㅃ'; 'ㅅ' -> 'ㅆ'; 'ㅈ' -> 'ㅉ'; else -> null
                    }
                    if (double != null) {
                        initial = double
                        consumed = 2
                    }
                }
                if (consumed == 0) {
                    initial = 'ㅅ'
                    consumed = 1
                }
            } else {
                val ini = KOREAN_INITIAL_BY_CELL[bits]
                if (ini != null) {
                    initial = ini
                    consumed = 1
                }
            }

            val vowelMatch = matchSeq(KOREAN_VOWEL_BY_SEQ, i + consumed)
            if (vowelMatch != null) {
                val (vowel, vLen) = vowelMatch
                val afterVowel = i + consumed + vLen
                val finalMatch = matchSeq(KOREAN_FINAL_BY_SEQ, afterVowel)
                val final = finalMatch?.first
                val fLen = finalMatch?.second ?: 0
                val composed = KoreanJamo.compose(initial, vowel, final)
                if (composed != null) {
                    sb.append(composed)
                } else {
                    if (initial != 'ㅇ') sb.append(initial)
                    sb.append(vowel)
                    if (final != null) sb.append(final)
                }
                i = afterVowel + fLen
                continue
            }
            if (consumed > 0) {
                sb.append(initial)
                i += consumed
                continue
            }
            sb.append(raw)
            i++
        }
        return sb.toString()
    }

    // =====================================================================
    // API publique
    // =====================================================================

    fun encode(text: String, languageCode: String): String =
        when (EncodingLanguages.script(languageCode)) {
            EncodingScript.LATIN -> encodeLatin(text, languageCode)
            EncodingScript.CYRILLIC -> encodeCyrillic(text, languageCode)
            EncodingScript.ARABIC -> encodeArabic(text, languageCode)
            EncodingScript.DEVANAGARI -> encodeDevanagari(text)
            EncodingScript.JAPANESE -> encodeJapanese(text)
            EncodingScript.HANGUL -> encodeKorean(text)
            EncodingScript.HAN -> encodeLatin(TextRomanizer.hanToLatin(text), "zh")
        }

    fun decode(text: String, languageCode: String): String =
        when (EncodingLanguages.script(languageCode)) {
            EncodingScript.LATIN -> decodeLatin(text, languageCode)
            EncodingScript.CYRILLIC -> decodeCyrillic(text, languageCode)
            EncodingScript.ARABIC -> decodeArabic(text, languageCode)
            EncodingScript.DEVANAGARI -> decodeDevanagari(text)
            EncodingScript.JAPANESE -> decodeJapanese(text)
            EncodingScript.HANGUL -> decodeKorean(text)
            EncodingScript.HAN -> decodeLatin(text, "zh")
        }

    fun isBraille(text: String): Boolean {
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            if (cp in 0x2801..0x28FF) return true
            i += Character.charCount(cp)
        }
        return false
    }

    fun transcribe(text: String, languageCode: String): String =
        if (isBraille(text)) decode(text, languageCode) else encode(text, languageCode)
}
