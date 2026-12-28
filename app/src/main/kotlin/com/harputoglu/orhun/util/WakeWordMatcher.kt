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
        val norm = normalize(text)
        if (variants.isEmpty() || norm.isEmpty()) return ""
        val words = norm.split(' ').filter { it.isNotEmpty() }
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
        return words.subList(bestEnd + 1, words.size).joinToString(" ")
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
