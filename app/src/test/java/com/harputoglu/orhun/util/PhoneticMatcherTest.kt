package com.harputoglu.orhun.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneticMatcherTest {

    @Test
    fun fold_removesAccentsAndTurkishCharacters() {
        assertEquals("cagla", PhoneticMatcher.fold("Çağla"))
        assertEquals("mohammed", PhoneticMatcher.fold("Mohammed"))
        assertEquals("istanbul", PhoneticMatcher.fold("İstanbul"))
        assertEquals("isik", PhoneticMatcher.fold("Işık"))
    }

    @Test
    fun skeleton_keepsMainConsonants() {
        assertEquals("mmd", PhoneticMatcher.skeleton("Mohammed"))
        assertEquals("mmd", PhoneticMatcher.skeleton("Muhammad"))
        assertEquals("mmt", PhoneticMatcher.skeleton("Mehmet"))
        assertEquals("mrs", PhoneticMatcher.skeleton("aimerais"))
        assertEquals("mr", PhoneticMatcher.skeleton("Emre"))
    }

    @Test
    fun match_exactAndPartialNames() {
        assertTrue(PhoneticMatcher.isMatch("Emre Cep", "Emre Cep"))
        assertTrue(PhoneticMatcher.isMatch("Emre", "Emre Cep"))
        assertTrue(PhoneticMatcher.isMatch("Cep", "Emre Cep"))
    }

    @Test
    fun match_phoneticNearMisses() {
        // Exemple de la spécification : "aimerais" retrouve "Emre Cep"
        assertTrue(PhoneticMatcher.isMatch("aimerais", "Emre Cep"))
        assertTrue(PhoneticMatcher.isMatch("Mohammed", "Muhammad"))
        assertTrue(PhoneticMatcher.isMatch("Mohammed", "Mehmet"))
        assertTrue(PhoneticMatcher.isMatch("Mohamed", "Muhammad"))
        assertTrue(PhoneticMatcher.isMatch("Cagla", "Çağla"))
        assertTrue(PhoneticMatcher.isMatch("Chagla", "Çağla"))
        assertTrue(PhoneticMatcher.isMatch("Işık", "Isik"))
    }

    @Test
    fun match_applicationNameTypos() {
        assertTrue(PhoneticMatcher.isMatch("whatapps", "WhatsApp"))
        assertTrue(PhoneticMatcher.isMatch("watsap", "WhatsApp"))
        assertFalse(PhoneticMatcher.isMatch("zzzz", "WhatsApp"))
        assertEquals("whatsapp", PhoneticMatcher.bestMatch("whatapps", listOf("youtube", "whatsapp", "spotify")))
        assertEquals("whatsapp", PhoneticMatcher.bestMatch("whatsap", listOf("youtube", "whatsapp", "spotify")))
        assertNull(PhoneticMatcher.bestMatch("zzzz", listOf("whatsapp", "youtube")))
    }

    @Test
    fun match_ignoresUppercaseAndLowercaseLetters() {
        assertTrue(PhoneticMatcher.isMatch("mAmAn", "Maman"))
        assertTrue(PhoneticMatcher.isMatch("EmRe", "emre cep"))
        assertTrue(PhoneticMatcher.isMatch("mOHAMMED", "Mohammed"))
        assertEquals(0, PhoneticMatcher.matchScore("mAmAn", "MAMAN"))
        assertEquals(0, PhoneticMatcher.matchScore("aYmAn", "Ayman"))
    }

    @Test
    fun match_rejectsUnrelatedNames() {
        assertFalse(PhoneticMatcher.isMatch("zzzz", "Emre Cep"))
        assertFalse(PhoneticMatcher.isMatch("Alice", "Bob"))
        assertFalse(PhoneticMatcher.isMatch("Jean", "Banana"))
        assertFalse(PhoneticMatcher.isMatch("", "Emre"))
    }

    @Test
    fun soundex_isStable() {
        assertEquals("R163", PhoneticMatcher.soundex("Robert"))
        assertEquals("R163", PhoneticMatcher.soundex("Rupert"))
        assertEquals(PhoneticMatcher.soundex("Emre"), PhoneticMatcher.soundex("Emre"))
    }

    @Test
    fun doubleMetaphone_returnsPrimaryAndSecondaryCodes() {
        assertEquals("MT", PhoneticMatcher.doubleMetaphone("Mohammed").first)
        assertEquals("MT", PhoneticMatcher.doubleMetaphone("Muhammad").first)
        assertEquals("MT", PhoneticMatcher.doubleMetaphone("Mehmet").first)
        assertEquals("AMR", PhoneticMatcher.doubleMetaphone("Emre").first)
        assertEquals("P", PhoneticMatcher.doubleMetaphone("Bob").first)
        // « ch » et « c » doux ont deux lectures.
        assertEquals("XKL", PhoneticMatcher.doubleMetaphone("Chagla").first)
        assertEquals("KL", PhoneticMatcher.doubleMetaphone("Chagla").second)
        assertEquals("KL", PhoneticMatcher.doubleMetaphone("Çağla").first)
        assertEquals("KL", PhoneticMatcher.doubleMetaphone("Cagla").first)
    }

    @Test
    fun doubleMetaphone_namesAcrossLanguages() {
        assertTrue(PhoneticMatcher.isMatch("Mohammed", "Muhammad"))
        assertTrue(PhoneticMatcher.isMatch("Mehmet", "Muhammad"))
        assertTrue(PhoneticMatcher.isMatch("Chagla", "Çağla"))
        assertTrue(PhoneticMatcher.isMatch("Katherine", "Catherine"))
        assertTrue(PhoneticMatcher.isMatch("Philip", "Filip"))
        assertTrue(PhoneticMatcher.isMatch("Ayse", "Ayşe"))
        assertTrue(PhoneticMatcher.isMatch("Suleyman", "Süleyman"))
    }

    @Test
    fun doubleMetaphone_keepsUnrelatedNamesApart() {
        assertFalse(PhoneticMatcher.doubleMetaphoneMatch("Alice", "Bob"))
        assertFalse(PhoneticMatcher.doubleMetaphoneMatch("Jean", "Banana"))
        assertFalse(PhoneticMatcher.isMatch("Alice", "Bob"))
        assertFalse(PhoneticMatcher.isMatch("Jean", "Banana"))
    }

    @Test
    fun preparedScoringMatchesLegacyCalculationForNamesAndQueries() {
        val names = listOf(
            "Emre Cep",
            "Mohammed",
            "Muhammad",
            "Mehmet",
            "Çağla",
            "Chagla",
            "Ayşe Беков 0001",
            "Süleyman",
            "Katherine",
            "Işık",
            "Aïcha Davis 0003",
            "Ali Johnson 0090",
            "Серик Коваленко 0007",
            "Jean-Baptiste"
        )
        val queries = listOf(
            "", "   ", "aimerais", "Emre", "Cep", "Mohammed", "Mohamed",
            "Mehmet", "Cagla", "Chagla", "Ayse", "Ayşe", "Suleyman",
            "Katherine", "Catherine", "isik", "Işık", "Aicha", "Davis",
            "Ali", "Ali Johnson", "0090", "Серик", "Коваленко", "Jean",
            "Baptiste", "zzzz"
        )
        var matched = 0
        names.forEach { name ->
            val preparedName = PhoneticMatcher.prepare(name)
            queries.forEach { query ->
                val prepared = PhoneticMatcher.matchScorePrepared(
                    PhoneticMatcher.prepare(query),
                    preparedName
                )
                val legacy = legacyMatchScore(query, name)
                assertEquals(
                    "Score différent pour la requête \"$query\" et le nom \"$name\"",
                    legacy,
                    prepared
                )
                if (prepared != null) matched++
            }
        }
        assertTrue("Le jeu de test doit produire des correspondances", matched > 0)
    }

    private fun legacyMatchScore(query: String, target: String): Int? {
        val q = PhoneticMatcher.normalize(query)
        val t = PhoneticMatcher.normalize(target)
        if (q.isEmpty() || t.isEmpty()) return null
        if (q == t) return 0
        if (t.contains(q)) return 1 + (t.length - q.length).coerceAtMost(9)
        val qTokens = q.split(' ')
        val tTokens = t.split(' ')
        var best: Int? = null
        val fullDistance = PhoneticMatcher.levenshteinDistance(q, t)
        val fullAllowed = maxOf(1, minOf(q.length, t.length) / 3)
        if (fullDistance <= fullAllowed) best = 10 + fullDistance
        val qSkeleton = PhoneticMatcher.skeleton(q)
        val tSkeleton = PhoneticMatcher.skeleton(t)
        if (legacySkeletonFuzzyMatch(qSkeleton, tSkeleton)) {
            val d = PhoneticMatcher.levenshteinDistance(qSkeleton, tSkeleton)
            best = minOf(best ?: Int.MAX_VALUE, if (d == 0) 5 else 15 + d)
        }
        if (PhoneticMatcher.doubleMetaphoneMatch(q, t)) {
            best = minOf(best ?: Int.MAX_VALUE, 14)
        }
        for (qToken in qTokens) {
            val qTokSkeleton = PhoneticMatcher.skeleton(qToken)
            var tokenBest: Int? = null
            for (tToken in tTokens) {
                if (qToken == tToken) {
                    tokenBest = minOf(tokenBest ?: Int.MAX_VALUE, 2)
                    continue
                }
                val tokenDistance = PhoneticMatcher.levenshteinDistance(qToken, tToken)
                val tokenAllowed = maxOf(1, minOf(qToken.length, tToken.length) / 3)
                if (tokenDistance <= tokenAllowed) {
                    tokenBest = minOf(tokenBest ?: Int.MAX_VALUE, 20 + tokenDistance)
                    continue
                }
                val tTokSkeleton = PhoneticMatcher.skeleton(tToken)
                if (legacySkeletonFuzzyMatch(qTokSkeleton, tTokSkeleton)) {
                    val d = PhoneticMatcher.levenshteinDistance(qTokSkeleton, tTokSkeleton)
                    tokenBest = minOf(tokenBest ?: Int.MAX_VALUE, if (d == 0) 6 else 25 + d)
                }
                if (PhoneticMatcher.doubleMetaphoneMatch(qToken, tToken)) {
                    val qp = PhoneticMatcher.doubleMetaphone(qToken).first
                    val tp = PhoneticMatcher.doubleMetaphone(tToken).first
                    tokenBest = minOf(tokenBest ?: Int.MAX_VALUE, if (qp == tp) 8 else 15)
                }
            }
            if (tokenBest == null) return null
            best = minOf(best ?: Int.MAX_VALUE, tokenBest)
        }
        val qSoundex = PhoneticMatcher.soundex(qTokens.first())
        val tSoundex = PhoneticMatcher.soundex(tTokens.first())
        if (qSoundex.isNotEmpty() && qSoundex == tSoundex &&
            qTokens.first().first() == tTokens.first().first()
        ) {
            best = minOf(best ?: Int.MAX_VALUE, 30)
        }
        return best
    }

    private fun legacySkeletonFuzzyMatch(a: String, b: String): Boolean {
        if (a.isEmpty() || b.isEmpty()) return false
        if (kotlin.math.abs(a.length - b.length) > 1) return false
        val d = PhoneticMatcher.levenshteinDistance(a, b)
        if (d == 0) return true
        if (d != 1) return false
        val shorter = minOf(a.length, b.length)
        return shorter >= 3 || (shorter == 2 && a.first() == b.first())
    }
}
