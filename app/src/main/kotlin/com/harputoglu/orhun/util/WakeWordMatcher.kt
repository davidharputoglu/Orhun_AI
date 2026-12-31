package com.harputoglu.orhun.util

import java.text.Normalizer
import java.util.Locale

/**
 * Reconnaissance du mot d'activation dans un texte reconnu hors ligne (Vosk).
 * Fonctions pures : normalisation, variantes séparées par des virgules, tolérance aux fautes.
 */
object WakeWordMatcher {

    /** Minuscules, sans accents, sans ponctuation, espaces réduits. */
    fun normalize(text: String): String {
        val lower = text.lowercase(Locale.ROOT).replace('ı', 'i')
        val plain = Normalizer.normalize(lower, Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .replace('ß', 's')
        return plain.replace(Regex("[^a-z0-9]+"), " ").trim()
    }

    fun phraseVariants(raw: String): List<String> =
        raw.split(',', ';', '\n').map { normalize(it) }.filter { it.isNotEmpty() }.distinct()

    /**
     * Vrai si [text] contient une des variantes de [wakeWords].
     * - correspondance exacte d'un mot ou de la phrase ;
     * - mot à distance de Levenshtein ≤ 1 d'une variante d'au moins 4 caractères
     *   (résultats partiels ou petite erreur de reconnaissance) ;
     * - texte partiel : au moins la variante moins un caractère.
     */
    fun matches(text: String, wakeWords: String, sensitivity: Float = 0.5f): Boolean {
        val variants = phraseVariants(wakeWords)
        if (variants.isEmpty()) return false
        val norm = normalize(text)
        if (norm.isEmpty()) return false
        val level = sensitivity.coerceIn(0f, 1f)
        val maxDistance = when {
            level < 0.35f -> 0
            level <= 0.7f -> 1
            else -> 2
        }
        val padded = " $norm "
        val words = norm.split(' ').filter { it.isNotEmpty() }
        for (v in variants) {
            if (padded.contains(" $v ")) return true
            if (v.length >= 4) {
                if (maxDistance > 0) {
                    val minWord = if (maxDistance >= 2) maxOf(3, v.length - 3) else 3
                    val maxWord = v.length + maxDistance + 1
                    val minVariant = if (maxDistance >= 2) 5 else 4
                    if (v.length >= minVariant) {
                        for (w in words) {
                            if (w.length >= minWord && w.length <= maxWord && levenshtein(w, v) <= maxDistance) return true
                        }
                    }
                }
                // Un nom absent du lexique Vosk est souvent coupé en plusieurs mots
                // (« or un » ou « or hun » pour « orhun »). On compare aussi les
                // suites de 2 à 4 mots reconnus recollés, avec la même tolérance.
                val compactVariant = v.replace(" ", "")
                for (start in words.indices) {
                    val joined = StringBuilder()
                    val maxEnd = minOf(words.size - 1, start + 3)
                    for (end in start..maxEnd) {
                        joined.append(words[end])
                        if (end == start) continue
                        val candidate = joined.toString()
                        if (candidate.length < 4) continue
                        if (candidate == compactVariant) return true
                        if (maxDistance > 0 &&
                            kotlin.math.abs(candidate.length - compactVariant.length) <= maxDistance + 1 &&
                            levenshtein(candidate, compactVariant) <= maxDistance
                        ) return true
                    }
                }
                // texte partiel : la variante sans son dernier caractère forme un mot reconnu
                val shortened = v.dropLast(1)
                if (shortened.length >= 3 && padded.contains(" $shortened ")) return true
            }
        }
        return false
    }

    /**
     * Retourne les mots reconnus après le mot d'activation, ou "" si la phrase
     * ne contient que le mot d'activation. Sert à ne pas perdre la commande
     * prononcée dans la même phrase (« Orhun, ouvre WhatsApp »).
     */
    fun commandAfterWake(text: String, wakeWords: String, sensitivity: Float = 0.5f): String {
        val variants = phraseVariants(wakeWords)
        val tokens = rawTokens(text)
        if (variants.isEmpty() || tokens.isEmpty()) return ""
        val words = tokens.map { it.norm }
        val level = sensitivity.coerceIn(0f, 1f)
        val maxDistance = when {
            level < 0.35f -> 0
            level <= 0.7f -> 1
            else -> 2
        }
        var bestEnd = -1
        fun keepEnd(end: Int) {
            if (bestEnd < 0 || end < bestEnd) bestEnd = end
        }
        for (v in variants) {
            val variantWords = v.split(' ').filter { it.isNotEmpty() }
            // Phrase d'activation en plusieurs mots : correspondance exacte de la suite.
            if (variantWords.size > 1) {
                for (start in words.indices) {
                    val end = start + variantWords.size - 1
                    if (end < words.size && words.subList(start, end + 1) == variantWords) {
                        keepEnd(end)
                    }
                }
            }
            if (v.length < 4) continue
            val compactVariant = v.replace(" ", "")
            // Mot unique : exact, proche, ou texte partiel (variante sans son dernier caractère).
            if (variantWords.size == 1) {
                val target = variantWords[0]
                for (i in words.indices) {
                    val w = words[i]
                    val exact = w == target
                    val shortened = target.dropLast(1).let { it.length >= 3 && w == it }
                    val minWord = if (maxDistance >= 2) maxOf(3, target.length - 3) else 3
                    val maxWord = target.length + maxDistance + 1
                    val minVariant = if (maxDistance >= 2) 5 else 4
                    val close = maxDistance > 0 && target.length >= minVariant &&
                        w.length in minWord..maxWord && levenshtein(w, target) <= maxDistance
                    if (exact || shortened || close) keepEnd(i)
                }
            }
            // Nom coupé en plusieurs mots (« or hun » pour « orhun »).
            for (start in words.indices) {
                val joined = StringBuilder()
                val maxEnd = minOf(words.size - 1, start + 3)
                for (end in start..maxEnd) {
                    joined.append(words[end])
                    if (end == start) continue
                    val candidate = joined.toString()
                    if (candidate.length < 4) continue
                    if (candidate == compactVariant) keepEnd(end)
                    else if (maxDistance > 0 &&
                        kotlin.math.abs(candidate.length - compactVariant.length) <= maxDistance + 1 &&
                        levenshtein(candidate, compactVariant) <= maxDistance
                    ) keepEnd(end)
                }
            }
        }
        if (bestEnd < 0 || bestEnd >= words.lastIndex) return ""
        // On renvoie le texte reconnu d'origine après le mot d'activation :
        // accents, majuscules et ponctuation interne sont conservés.
        return text.substring(tokens[bestEnd].end).trim { !it.isLetterOrDigit() }
    }

    /**
     * Vrai si [text] ne contient que le nom d'appel, avec ponctuation et espaces
     * éventuels (« Orhun, », « Orhun ! ») : aucune demande ne suit le nom.
     * Même tolérance que [stripLeadingCallName] (nom coupé ou petite faute).
     */
    fun isOnlyCallName(
        text: String,
        aiName: String,
        wakeWord: String,
        appellations: String = "",
        sensitivity: Float = 0.5f
    ): Boolean {
        val trimmed = text.trim()
        val variants = phraseVariants(listOf(aiName, wakeWord, appellations).joinToString(","))
        val tokens = rawTokens(trimmed)
        if (variants.isEmpty() || tokens.isEmpty()) return false
        val end = leadingCallNameEnd(tokens, variants, sensitivity) ?: return false
        return end >= tokens.lastIndex
    }

    /**
     * Retire le nom utilisé pour appeler l'assistant au début de [text]
     * (« Orhun, ouvre Gallery » → « ouvre Gallery »). Même tolérance que
     * [commandAfterWake] : nom coupé en plusieurs mots ou petite erreur de dictée.
     * Retourne [text] tel quel si aucun nom n'est au début ou s'il ne reste rien après.
     */
    fun stripLeadingCallName(
        text: String,
        aiName: String,
        wakeWord: String,
        appellations: String = "",
        sensitivity: Float = 0.5f
    ): String {
        val variants = phraseVariants(listOf(aiName, wakeWord, appellations).joinToString(","))
        val tokens = rawTokens(text)
        if (variants.isEmpty() || tokens.isEmpty()) return text
        val end = leadingCallNameEnd(tokens, variants, sensitivity) ?: return text
        return stripAfter(tokens, end, text) ?: text
    }

    /**
     * Retire un ou plusieurs noms d'appel au début de [text]
     * (« Orhun, Orhun, ouvre Gallery » → « ouvre Gallery »). Retourne une chaîne
     * vide si le texte ne contient que des noms d'appel (« Orhun, » ou
     * « Orhun, Orhun, ») : aucune demande ne reste. Même tolérance que
     * [stripLeadingCallName].
     */
    fun stripLeadingCallNames(
        text: String,
        aiName: String,
        wakeWord: String,
        appellations: String = "",
        sensitivity: Float = 0.5f
    ): String {
        var current = text.trim()
        while (current.isNotEmpty()) {
            if (isOnlyCallName(current, aiName, wakeWord, appellations, sensitivity)) return ""
            val next = stripLeadingCallName(
                current, aiName, wakeWord, appellations, sensitivity
            ).trim()
            if (next == current) return current
            current = next
        }
        return ""
    }

    /** Index du dernier mot du nom d'appel trouvé au début de [tokens], ou null. */
    private fun leadingCallNameEnd(
        tokens: List<RawToken>,
        variants: List<String>,
        sensitivity: Float
    ): Int? {
        val words = tokens.map { it.norm }
        val level = sensitivity.coerceIn(0f, 1f)
        val maxDistance = when {
            level < 0.35f -> 0
            level <= 0.7f -> 1
            else -> 2
        }
        for (v in variants) {
            val variantWords = v.split(' ').filter { it.isNotEmpty() }
            // Phrase d'appel en plusieurs mots (« hey orhun ») : début exact.
            if (variantWords.size > 1 &&
                words.size >= variantWords.size &&
                words.subList(0, variantWords.size) == variantWords
            ) {
                return variantWords.size - 1
            }
            if (v.length < 4) {
                if (words[0] == v) return 0
                continue
            }
            val compactVariant = v.replace(" ", "")
            // Mot unique : exact, proche ou partiel, avec les mêmes seuils que commandAfterWake.
            if (variantWords.size == 1) {
                val target = variantWords[0]
                val w = words[0]
                val exact = w == target
                val shortened = target.dropLast(1).let { it.length >= 3 && w == it }
                val minWord = if (maxDistance >= 2) maxOf(3, target.length - 3) else 3
                val maxWord = target.length + maxDistance + 1
                val minVariant = if (maxDistance >= 2) 5 else 4
                val close = maxDistance > 0 && target.length >= minVariant &&
                    w.length in minWord..maxWord && levenshtein(w, target) <= maxDistance
                if (exact || shortened || close) return 0
            }
            // Nom coupé en plusieurs mots (« or hun » pour « orhun »), comme à l'oral.
            val joined = StringBuilder()
            val maxEnd = minOf(words.size - 1, 3)
            for (end in 1..maxEnd) {
                joined.setLength(0)
                for (i in 0..end) joined.append(words[i])
                val candidate = joined.toString()
                if (candidate.length < 4) continue
                val exact = candidate == compactVariant
                val close = maxDistance > 0 &&
                    kotlin.math.abs(candidate.length - compactVariant.length) <= maxDistance + 1 &&
                    levenshtein(candidate, compactVariant) <= maxDistance
                if (exact || close) return end
            }
        }
        return null
    }

    /** Texte qui suit le mot [endIndex], ou null s'il ne reste rien après le nom. */
    private fun stripAfter(tokens: List<RawToken>, endIndex: Int, text: String): String? {
        if (endIndex >= tokens.lastIndex) return null
        val rest = text.substring(tokens[endIndex].end).trim { !it.isLetterOrDigit() }
        return rest.ifBlank { null }
    }

    /** Mot reconnu avec sa position de fin dans le texte brut et sa forme normalisée. */
    private data class RawToken(val norm: String, val end: Int)

    private fun foldUnit(unit: String): String {
        val lower = unit.lowercase(Locale.ROOT).replace('ı', 'i')
        return Normalizer.normalize(lower, Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .replace('ß', 's')
    }

    /**
     * Découpe le texte brut en mots avec les mêmes frontières que [normalize],
     * pour retrouver la position réelle de chaque mot reconnu.
     */
    private fun rawTokens(text: String): List<RawToken> {
        val tokens = mutableListOf<RawToken>()
        var index = 0
        var tokenStart = -1
        var tokenEnd = -1
        val norm = StringBuilder()
        fun flush() {
            if (tokenStart >= 0 && norm.isNotEmpty()) {
                tokens.add(RawToken(norm.toString(), tokenEnd))
            }
            tokenStart = -1
            tokenEnd = -1
            norm.setLength(0)
        }
        while (index < text.length) {
            val codePoint = text.codePointAt(index)
            val length = Character.charCount(codePoint)
            val folded = foldUnit(String(Character.toChars(codePoint)))
            val ascii = buildString {
                folded.forEach { c -> if (c in 'a'..'z' || c in '0'..'9') append(c) }
            }
            if (ascii.isNotEmpty()) {
                if (tokenStart < 0) tokenStart = index
                norm.append(ascii)
                tokenEnd = index + length
            } else if (isCombiningMark(codePoint) && tokenStart >= 0) {
                tokenEnd = index + length
            } else {
                flush()
            }
            index += length
        }
        flush()
        return tokens
    }

    private fun isCombiningMark(codePoint: Int): Boolean {
        val type = Character.getType(codePoint)
        return type == Character.NON_SPACING_MARK.toInt() ||
            type == Character.COMBINING_SPACING_MARK.toInt() ||
            type == Character.ENCLOSING_MARK.toInt()
    }

    /**
     * Garde la commande la plus complète quand les partiels Vosk se révisent :
     * les derniers mots déjà entendus après le mot d'activation ne disparaissent pas.
     */
    fun preferCommand(current: String, candidate: String): String {
        val old = current.trim()
        val fresh = candidate.trim()
        if (fresh.isEmpty()) return old
        if (old.isEmpty()) return fresh
        return if (fresh.length >= old.length) fresh else old
    }

    /** Distance d'édition de Levenshtein (insensible à la casse). */
    fun levenshtein(a: String, b: String): Int {
        val s = a.lowercase(Locale.ROOT)
        val t = b.lowercase(Locale.ROOT)
        if (s == t) return 0
        if (s.isEmpty()) return t.length
        if (t.isEmpty()) return s.length
        var prev = IntArray(t.length + 1) { it }
        var cur = IntArray(t.length + 1)
        for (i in 1..s.length) {
            cur[0] = i
            for (j in 1..t.length) {
                val cost = if (s[i - 1] == t[j - 1]) 0 else 1
                cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + cost)
            }
            val tmp = prev
            prev = cur
            cur = tmp
        }
        return prev[t.length]
    }
}
