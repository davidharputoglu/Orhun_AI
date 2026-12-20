package com.harputoglu.orhun.util

import java.text.Normalizer
import java.util.Locale
import kotlin.math.min

/**
 * Correspondance de noms : accents et lettres turques, distance d'édition,
 * squelette phonétique (consonnes), Soundex et correspondance partielle.
 * 100 % local, aucune dépendance externe.
 */
object PhoneticMatcher {

    private val COMBINING_MARKS = Regex("\\p{M}+")
    private val NON_ALNUM = Regex("[^a-z0-9]+")
    private val VOWELS = "aeiouy"

    /** Ramène le texte en minuscules ASCII sans accents ni lettres spéciales. */
    fun fold(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input.lowercase(Locale.ROOT)) {
            when (ch) {
                'ı' -> sb.append('i')
                'ş' -> sb.append('s')
                'ğ' -> sb.append('g')
                'ç' -> sb.append('c')
                'ü' -> sb.append('u')
                'ö' -> sb.append('o')
                'ñ' -> sb.append('n')
                'ß' -> sb.append("ss")
                'ә' -> sb.append('a')
                'ғ' -> sb.append('g')
                'қ' -> sb.append('k')
                'ң' -> sb.append('n')
                'ө' -> sb.append('o')
                'ұ' -> sb.append('u')
                'ү' -> sb.append('u')
                'һ' -> sb.append('h')
                'і' -> sb.append('i')
                else -> sb.append(ch)
            }
        }
        return Normalizer.normalize(sb.toString(), Normalizer.Form.NFD)
            .replace(COMBINING_MARKS, "")
            .lowercase(Locale.ROOT)
    }

    /** Minuscules, sans accents, ponctuation remplacée par des espaces. */
    fun normalize(input: String): String =
        fold(input).replace(NON_ALNUM, " ").trim().replace(Regex("\\s+"), " ")

    /** Clé utilisée pour mémoriser une correction de contact. */
    fun correctionKey(query: String): String = normalize(query)

    /**
     * Squelette phonétique simplifié : consonnes principales.
     * Ex. "Mohammed" et "Muhammad" -> "mmd", "Mehmet" -> "mmt".
     */
    fun skeleton(input: String): String {
        val raw = fold(input).replace(NON_ALNUM, "")
        // Réduit les lettres doublées à la source (ex. "mm" -> "m") avant de retirer les voyelles
        val s = StringBuilder()
        for (c in raw) {
            if (s.isEmpty() || s[s.length - 1] != c) s.append(c)
        }
        val sb = StringBuilder()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            val next = if (i + 1 < s.length) s[i + 1] else '\u0000'
            when {
                c == 'p' && next == 'h' -> { sb.append('f'); i += 2 }
                c == 'q' && next == 'u' -> { sb.append('k'); i += 2 }
                c == 'c' && next == 'k' -> { sb.append('k'); i += 2 }
                c == 'c' && next == 'h' -> { sb.append('s'); i += 2 }
                c == 'c' -> {
                    val soft = next == 'e' || next == 'i' || next == 'y'
                    sb.append(if (soft) 's' else 'k')
                    i += 1
                }
                c == 'w' -> { sb.append('v'); i += 1 }
                c == 'x' -> { sb.append('k'); sb.append('s'); i += 1 }
                c in VOWELS || c == 'h' -> i += 1
                c in 'a'..'z' || c in '0'..'9' -> { sb.append(c); i += 1 }
                else -> i += 1
            }
        }
        return sb.toString()
    }

    /**
     * Compare deux squelettes phonétiques avec tolérance d'une lettre.
     * Pour les squelettes très courts (2 lettres), la première consonne doit être identique.
     */
    private fun skeletonFuzzyMatch(a: String, b: String): Boolean {
        if (a.isEmpty() || b.isEmpty()) return false
        val d = levenshteinDistance(a, b)
        if (d == 0) return true
        if (d != 1) return false
        val shorter = min(a.length, b.length)
        return shorter >= 3 || (shorter == 2 && a.first() == b.first())
    }

    /** Distance d'édition (Levenshtein). */
    fun levenshteinDistance(s1: String, s2: String): Int {
        val dp = Array(s1.length + 1) { IntArray(s2.length + 1) }
        for (i in 0..s1.length) dp[i][0] = i
        for (j in 0..s2.length) dp[0][j] = j

        for (i in 1..s1.length) {
            for (j in 1..s2.length) {
                val cost = if (s1[i - 1] == s2[j - 1]) 0 else 1
                dp[i][j] = min(min(dp[i - 1][j] + 1, dp[i][j - 1] + 1), dp[i - 1][j - 1] + cost)
            }
        }
        return dp[s1.length][s2.length]
    }

    /** Soundex simplifié (conservé pour compatibilité). */
    fun soundex(s: String): String {
        val folded = fold(s).uppercase(Locale.ROOT).replace(Regex("[^A-Z]"), "")
        if (folded.isEmpty()) return ""
        val firstLetter = folded[0]
        val tail = folded.substring(1)
        var res = firstLetter.toString()
        val codes = mapOf(
            'b' to '1', 'f' to '1', 'p' to '1', 'v' to '1',
            'c' to '2', 'g' to '2', 'j' to '2', 'k' to '2', 'q' to '2', 's' to '2', 'x' to '2', 'z' to '2',
            'd' to '3', 't' to '3',
            'l' to '4',
            'm' to '5', 'n' to '5',
            'r' to '6'
        )
        var lastCode = codes[firstLetter.lowercaseChar()] ?: '0'
        for (char in tail) {
            val code = codes[char.lowercaseChar()] ?: '0'
            if (code != '0' && code != lastCode) {
                res += code
            }
            lastCode = code
            if (res.length == 4) break
        }
        return res.padEnd(4, '0')
    }

    /**
     * Score de correspondance : plus petit = meilleur, null = pas de correspondance.
     */
    fun matchScore(query: String, target: String): Int? {
        val q = normalize(query)
        val t = normalize(target)
        if (q.isEmpty() || t.isEmpty()) return null
        if (q == t) return 0
        if (t.contains(q)) return 1 + (t.length - q.length).coerceAtMost(9)

        val qTokens = q.split(' ')
        val tTokens = t.split(' ')
        var best: Int? = null

        // 1. Distance d'édition sur le texte complet
        val fullDistance = levenshteinDistance(q, t)
        val fullAllowed = maxOf(1, min(q.length, t.length) / 3)
        if (fullDistance <= fullAllowed) {
            best = 10 + fullDistance
        }

        // 2. Squelette phonétique du texte complet
        val qSkeleton = skeleton(q)
        val tSkeleton = skeleton(t)
        if (skeletonFuzzyMatch(qSkeleton, tSkeleton)) {
            val d = levenshteinDistance(qSkeleton, tSkeleton)
            best = min(best ?: Int.MAX_VALUE, if (d == 0) 5 else 15 + d)
        }

        // 3. Comparaison mot à mot
        for (qToken in qTokens) {
            val qTokSkeleton = skeleton(qToken)
            var tokenBest: Int? = null
            for (tToken in tTokens) {
                if (qToken == tToken) {
                    tokenBest = min(tokenBest ?: Int.MAX_VALUE, 2)
                    continue
                }
                val tokenDistance = levenshteinDistance(qToken, tToken)
                val tokenAllowed = maxOf(1, min(qToken.length, tToken.length) / 3)
                if (tokenDistance <= tokenAllowed) {
                    tokenBest = min(tokenBest ?: Int.MAX_VALUE, 20 + tokenDistance)
                    continue
                }
                val tTokSkeleton = skeleton(tToken)
                if (skeletonFuzzyMatch(qTokSkeleton, tTokSkeleton)) {
                    val d = levenshteinDistance(qTokSkeleton, tTokSkeleton)
                    tokenBest = min(tokenBest ?: Int.MAX_VALUE, if (d == 0) 6 else 25 + d)
                }
            }
            if (tokenBest == null) return null
            best = min(best ?: Int.MAX_VALUE, tokenBest)
        }

        // 4. Soundex identique sur le premier mot
        val qSoundex = soundex(qTokens.first())
        val tSoundex = soundex(tTokens.first())
        if (qSoundex.isNotEmpty() && qSoundex == tSoundex &&
            qTokens.first().first() == tTokens.first().first()
        ) {
            best = min(best ?: Int.MAX_VALUE, 30)
        }

        return best
    }

    /** Vérifie si deux noms correspondent. */
    fun isMatch(query: String, target: String, threshold: Int = 2): Boolean {
        val score = matchScore(query, target) ?: return false
        return score <= 30 + threshold
    }
}
