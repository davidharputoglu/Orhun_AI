package com.harputoglu.orhun.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
}
