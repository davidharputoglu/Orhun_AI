package com.harputoglu.orhun.util

import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs
import kotlin.math.min

/**
 * Correspondance de noms : accents et lettres turques, distance d'édition,
 * squelette phonétique (consonnes), Soundex et correspondance partielle.
 * 100 % local, aucune dépendance externe.
 */
object PhoneticMatcher {

    private val COMBINING_MARKS = Regex("\\p{M}+")
    private val NON_ALNUM = Regex("[^a-z0-9]+")
    private val SPACES = Regex("\\s+")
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
        fold(input).replace(NON_ALNUM, " ").trim().replace(SPACES, " ")

    /** Clé utilisée pour mémoriser une correction de contact. */
    fun correctionKey(query: String): String = normalize(query)

    /**
     * Squelette phonétique simplifié : consonnes principales.
     * Ex. "Mohammed" et "Muhammad" -> "mmd", "Mehmet" -> "mmt".
     */
    fun skeleton(input: String): String =
        skeletonFromLetters(fold(input).replace(NON_ALNUM, ""))

    private fun skeletonNormalized(normalized: String): String =
        skeletonFromLetters(normalized.replace(NON_ALNUM, ""))

    private fun skeletonFromLetters(raw: String): String {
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
        if (abs(a.length - b.length) > 1) return false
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
    fun soundex(s: String): String = soundexFromFolded(fold(s))

    private fun soundexNormalized(normalized: String): String = soundexFromFolded(normalized)

    private fun soundexFromFolded(foldedInput: String): String {
        val folded = foldedInput.uppercase(Locale.ROOT).filter { it in 'A'..'Z' }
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
     * Double Metaphone simplifié (codes primaire et secondaire), adapté aux noms
     * européens et turciques après repliement des accents. Les deux codes sont égaux
     * sauf pour les consonnes à double lecture (c doux, g doux, ch).
     */
    fun doubleMetaphone(input: String): Pair<String, String> =
        doubleMetaphoneNormalized(normalize(input))

    private fun doubleMetaphoneNormalized(normalized: String): Pair<String, String> {
        if (normalized.isEmpty()) return "" to ""
        val words = normalized.split(' ').filter { it.isNotBlank() }
        if (words.isEmpty()) return "" to ""
        val pairs = words.map { dmWordNormalized(it) }
        return pairs.joinToString(" ") { it.first } to pairs.joinToString(" ") { it.second }
    }

    private fun dmWordNormalized(word: String): Pair<String, String> {
        val s = word.filter { it in 'a'..'z' }
        if (s.isEmpty()) return "" to ""
        val primary = StringBuilder()
        val secondary = StringBuilder()
        fun add(p: Char, sec: Char = p) {
            primary.append(p)
            secondary.append(sec)
        }
        var i = 0
        // Lettres muettes initiales (gn, kn, pn, wr, ps).
        if (s.length >= 2) {
            val head = s.substring(0, 2)
            if (head == "gn" || head == "kn" || head == "pn" || head == "wr" || head == "ps") i = 1
        }
        if (s.startsWith("x")) {
            add('S')
            i = 1
        }
        while (i < s.length) {
            val c = s[i]
            val next = s.getOrNull(i + 1)
            val next2 = s.getOrNull(i + 2)
            when (c) {
                'a', 'e', 'i', 'o', 'u', 'y' -> {
                    if (i == 0) add('A')
                    i++
                }
                'b' -> { add('P'); i++ }
                'p' -> if (next == 'h') { add('F'); i += 2 } else { add('P'); i++ }
                'f' -> { add('F'); i++ }
                'v' -> { add('F'); i++ }
                'w' -> { add('F'); i++ }
                'm' -> { add('M'); i++ }
                'n' -> { add('N'); i++ }
                'r' -> { add('R'); i++ }
                'l' -> { add('L'); i++ }
                't' -> when {
                    next == 'h' -> { add('0'); i += 2 }
                    next == 'c' && next2 == 'h' -> { add('X'); i += 3 }
                    else -> { add('T'); i++ }
                }
                'd' -> if (next == 'g') { add('J'); i += 2 } else { add('T'); i++ }
                'k' -> { add('K'); i++ }
                'q' -> { add('K'); i++ }
                'c' -> when {
                    next == 'h' -> { add('X', 'K'); i += 2 }
                    next == 'k' -> { add('K'); i += 2 }
                    next == 'e' || next == 'i' || next == 'y' -> { add('S', 'K'); i++ }
                    else -> { add('K'); i++ }
                }
                'g' -> when {
                    next == 'h' -> i += 2 // gh muet
                    next == 'n' -> i++ // gn : le n est traité au tour suivant
                    next == 'e' || next == 'i' || next == 'y' -> { add('J', 'K'); i++ }
                    else -> { add('K'); i++ }
                }
                's' -> when {
                    next == 'c' && next2 == 'h' -> { add('X'); i += 3 }
                    next == 'h' -> { add('X'); i += 2 }
                    next == 'i' && (next2 == 'o' || next2 == 'a') -> { add('X'); i++ }
                    else -> { add('S'); i++ }
                }
                'z' -> { add('S'); i++ }
                'j' -> { add('J'); i++ }
                'x' -> { add('K'); primary.append('S'); secondary.append('S'); i++ }
                'h' -> i++ // h aspiré ignoré dans les noms
                else -> i++
            }
        }
        fun collapse(code: StringBuilder): String {
            val out = StringBuilder()
            for (ch in code) if (out.isEmpty() || out[out.length - 1] != ch) out.append(ch)
            return out.toString()
        }
        return collapse(primary) to collapse(secondary)
    }

    /** Vrai si les codes Double Metaphone primaire/secondaire se croisent. */
    fun doubleMetaphoneMatch(a: String, b: String): Boolean {
        if (a.isBlank() || b.isBlank()) return false
        val ap = doubleMetaphone(a)
        val bp = doubleMetaphone(b)
        val p1 = ap.first
        val s1 = ap.second
        val p2 = bp.first
        val s2 = bp.second
        if (minOf(p1.length, p2.length) < 2) return false
        return p1 == p2 || p1 == s2 || s1 == p2 || (s1.isNotEmpty() && s1 == s2)
    }

    /** Données phonétiques précalculées une seule fois pour un texte. */
    data class Prepared(
        val normalized: String,
        val tokens: List<String>,
        val skeleton: String,
        val doubleMetaphone: Pair<String, String>,
        val tokenSkeletons: List<String>,
        val tokenDoubleMetaphones: List<Pair<String, String>>,
        val firstSoundex: String,
        val firstChar: Char?
    )

    fun prepare(input: String): Prepared {
        val normalized = normalize(input)
        if (normalized.isEmpty()) {
            return Prepared(
                normalized = "",
                tokens = emptyList(),
                skeleton = "",
                doubleMetaphone = "" to "",
                tokenSkeletons = emptyList(),
                tokenDoubleMetaphones = emptyList(),
                firstSoundex = "",
                firstChar = null
            )
        }
        val tokens = normalized.split(' ')
        return Prepared(
            normalized = normalized,
            tokens = tokens,
            skeleton = skeletonNormalized(normalized),
            doubleMetaphone = doubleMetaphoneNormalized(normalized),
            tokenSkeletons = tokens.map { skeletonNormalized(it) },
            tokenDoubleMetaphones = tokens.map { doubleMetaphoneNormalized(it) },
            firstSoundex = soundexNormalized(tokens.first()),
            firstChar = tokens.first().firstOrNull()
        )
    }

    private fun doubleMetaphonePreparedMatch(a: Pair<String, String>, b: Pair<String, String>): Boolean {
        val p1 = a.first
        val s1 = a.second
        val p2 = b.first
        val s2 = b.second
        if (minOf(p1.length, p2.length) < 2) return false
        return p1 == p2 || p1 == s2 || s1 == p2 || (s1.isNotEmpty() && s1 == s2)
    }

    /**
     * Score de correspondance : plus petit = meilleur, null = pas de correspondance.
     */
    fun matchScore(query: String, target: String): Int? =
        matchScorePrepared(prepare(query), prepare(target))

    fun matchScorePrepared(q: Prepared, t: Prepared): Int? {
        val qText = q.normalized
        val tText = t.normalized
        if (qText.isEmpty() || tText.isEmpty()) return null
        if (qText == tText) return 0
        if (tText.contains(qText)) return 1 + (tText.length - qText.length).coerceAtMost(9)

        var best: Int? = null

        // 1. Distance d'édition sur le texte complet
        val fullAllowed = maxOf(1, min(qText.length, tText.length) / 3)
        if (abs(qText.length - tText.length) <= fullAllowed) {
            val fullDistance = levenshteinDistance(qText, tText)
            if (fullDistance <= fullAllowed) {
                best = 10 + fullDistance
            }
        }

        // 2. Squelette phonétique du texte complet
        if (skeletonFuzzyMatch(q.skeleton, t.skeleton)) {
            val d = levenshteinDistance(q.skeleton, t.skeleton)
            best = min(best ?: Int.MAX_VALUE, if (d == 0) 5 else 15 + d)
        }

        // 2 bis. Double Metaphone du texte complet (formes inter-langues).
        if (doubleMetaphonePreparedMatch(q.doubleMetaphone, t.doubleMetaphone)) {
            best = min(best ?: Int.MAX_VALUE, 14)
        }

        // 3. Comparaison mot à mot
        for (qi in q.tokens.indices) {
            val qToken = q.tokens[qi]
            val qTokSkeleton = q.tokenSkeletons[qi]
            val qTokDoubleMetaphone = q.tokenDoubleMetaphones[qi]
            var tokenBest: Int? = null
            for (ti in t.tokens.indices) {
                val tToken = t.tokens[ti]
                if (qToken == tToken) {
                    tokenBest = min(tokenBest ?: Int.MAX_VALUE, 2)
                    continue
                }
                val tokenAllowed = maxOf(1, min(qToken.length, tToken.length) / 3)
                if (abs(qToken.length - tToken.length) <= tokenAllowed) {
                    val tokenDistance = levenshteinDistance(qToken, tToken)
                    if (tokenDistance <= tokenAllowed) {
                        tokenBest = min(tokenBest ?: Int.MAX_VALUE, 20 + tokenDistance)
                        continue
                    }
                }
                val tTokSkeleton = t.tokenSkeletons[ti]
                if (skeletonFuzzyMatch(qTokSkeleton, tTokSkeleton)) {
                    val d = levenshteinDistance(qTokSkeleton, tTokSkeleton)
                    tokenBest = min(tokenBest ?: Int.MAX_VALUE, if (d == 0) 6 else 25 + d)
                }
                val tTokDoubleMetaphone = t.tokenDoubleMetaphones[ti]
                if (doubleMetaphonePreparedMatch(qTokDoubleMetaphone, tTokDoubleMetaphone)) {
                    tokenBest = min(
                        tokenBest ?: Int.MAX_VALUE,
                        if (qTokDoubleMetaphone.first == tTokDoubleMetaphone.first) 8 else 15
                    )
                }
            }
            if (tokenBest == null) return null
            best = min(best ?: Int.MAX_VALUE, tokenBest)
        }

        // 4. Soundex identique sur le premier mot
        if (q.firstSoundex.isNotEmpty() && q.firstSoundex == t.firstSoundex &&
            q.firstChar != null && q.firstChar == t.firstChar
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

    /** Meilleur candidat sous [maxScore] (plus petit = meilleur), ou null. */
    fun bestMatch(query: String, candidates: List<String>, maxScore: Int = 15): String? {
        val prepared = prepare(query)
        return candidates.asSequence()
            .mapNotNull { candidate ->
                matchScorePrepared(prepared, prepare(candidate))?.let { candidate to it }
            }
            .filter { it.second <= maxScore }
            .minByOrNull { it.second }
            ?.first
    }
}
