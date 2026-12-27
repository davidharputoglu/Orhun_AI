package com.harputoglu.orhun.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AccessibilityCodecsTest {

    @Test
    fun languagesCoverAllAppLanguages() {
        val expected = (LanguagePacks.BUILT_IN + LanguagePacks.DOWNLOADABLE).map { it.code }.toSet()
        val actual = EncodingLanguages.ALL.map { it.code }.toSet()
        assertEquals(42, EncodingLanguages.ALL.size)
        assertEquals(expected, actual)
        assertEquals(EncodingScript.LATIN, EncodingLanguages.script("fr"))
        assertEquals(EncodingScript.CYRILLIC, EncodingLanguages.script("ru"))
        assertEquals(EncodingScript.ARABIC, EncodingLanguages.script("ar"))
        assertEquals(EncodingScript.ARABIC, EncodingLanguages.script("ug"))
        assertEquals(EncodingScript.DEVANAGARI, EncodingLanguages.script("hi"))
        assertEquals(EncodingScript.HANGUL, EncodingLanguages.script("ko"))
        assertEquals(EncodingScript.JAPANESE, EncodingLanguages.script("ja"))
        assertEquals(EncodingScript.HAN, EncodingLanguages.script("zh"))
    }

    @Test
    fun frenchBrailleAndAccentsRoundTrip() {
        assertEquals("⠠⠃⠕⠝⠚⠕⠥⠗", BrailleCodec.encode("Bonjour", "fr"))
        assertEquals("Bonjour", BrailleCodec.decode("⠠⠃⠕⠝⠚⠕⠥⠗", "fr"))
        assertEquals("⠿⠷⠯", BrailleCodec.encode("éàç", "fr"))
        assertEquals("éàç", BrailleCodec.decode("⠿⠷⠯", "fr"))
    }

    @Test
    fun turkishBrailleRoundTripKeepsDottedAndDotlessI() {
        assertEquals("⠡⠣⠔⠪⠩⠳", BrailleCodec.encode("çğıöşü", "tr"))
        assertEquals("çğıöşü", BrailleCodec.decode("⠡⠣⠔⠪⠩⠳", "tr"))
        val word = "Iİıi"
        assertEquals(word, BrailleCodec.decode(BrailleCodec.encode(word, "tr"), "tr"))
    }

    @Test
    fun brailleNumbersAndCyrillicArabicRoundTrip() {
        assertEquals("⠼⠃⠚⠃⠋", BrailleCodec.encode("2026", "fr"))
        assertEquals("2026", BrailleCodec.decode("⠼⠃⠚⠃⠋", "fr"))
        assertEquals("⠏⠗⠊⠺⠑⠞", BrailleCodec.encode("Привет", "ru"))
        assertEquals("привет", BrailleCodec.decode("⠏⠗⠊⠺⠑⠞", "ru"))
        assertEquals("⠎⠧⠍", BrailleCodec.encode("سلام", "ar"))
        assertEquals("سلام", BrailleCodec.decode("⠎⠧⠍", "ar"))
    }

    @Test
    fun brailleHindiJapaneseKoreanRoundTrip() {
        assertEquals("⠅⠊", BrailleCodec.encode("कि", "hi"))
        assertEquals("कि", BrailleCodec.decode("⠅⠊", "hi"))
        assertEquals("⠪⠴⠇⠗⠥", BrailleCodec.encode("こんにちは", "ja"))
        assertEquals("こんにちは", BrailleCodec.decode("⠪⠴⠇⠗⠥", "ja"))
        assertEquals("⠈⠪⠉", BrailleCodec.encode("きょう", "ja"))
        assertEquals("きょう", BrailleCodec.decode("⠈⠪⠉", "ja"))
        assertEquals("⠚⠣⠒", BrailleCodec.encode("한", "ko"))
        assertEquals("한", BrailleCodec.decode("⠚⠣⠒", "ko"))
        assertEquals("⠚⠣⠒⠈⠪⠂", BrailleCodec.encode("한글", "ko"))
        assertEquals("한글", BrailleCodec.decode("⠚⠣⠒⠈⠪⠂", "ko"))
    }

    @Test
    fun brailleWorksForEveryLanguageWithoutThrowing() {
        for (lang in EncodingLanguages.ALL) {
            val sample = when (lang.script) {
                EncodingScript.JAPANESE -> "こんにちは"
                EncodingScript.HANGUL -> "한"
                EncodingScript.CYRILLIC -> "привет"
                EncodingScript.ARABIC -> "سلام"
                EncodingScript.DEVANAGARI -> "नमस्ते"
                EncodingScript.HAN -> "test"
                EncodingScript.LATIN -> "test"
            }
            val encoded = BrailleCodec.encode(sample, lang.code)
            assertTrue("braille vide pour ${lang.code}", encoded.isNotEmpty())
            assertTrue("pas du braille pour ${lang.code}", BrailleCodec.isBraille(encoded))
            val decoded = BrailleCodec.decode(encoded, lang.code)
            assertTrue("décodage vide pour ${lang.code}", decoded.isNotEmpty())
        }
        assertEquals("test", BrailleCodec.decode(BrailleCodec.encode("test", "zh"), "zh"))
    }

    @Test
    fun latinMorseAndAccentsRoundTrip() {
        assertEquals("... --- ...", MorseCodec.encode("SOS", "en"))
        assertEquals("sos", MorseCodec.decode("... --- ...", "en"))
        assertEquals("-... --- -. .--- --- ..- .-.", MorseCodec.encode("Bonjour", "fr"))
        assertEquals("bonjour", MorseCodec.decode("-... --- -. .--- --- ..- .-.", "fr"))
        assertEquals(
            "-.-.. --.-. .-..- ---. .--.. ..--",
            MorseCodec.encode("çğıöşü", "tr")
        )
        assertEquals(
            "çğıöşü",
            MorseCodec.decode("-.-.. --.-. .-..- ---. .--.. ..--", "tr")
        )
    }

    @Test
    fun nationalMorseTablesRoundTrip() {
        assertEquals(".--. .-. .. .-- . -", MorseCodec.encode("Привет", "ru"))
        assertEquals("привет", MorseCodec.decode(".--. .-. .. .-- . -", "ru"))
        assertEquals("... .-.. .- --", MorseCodec.encode("سلام", "ar"))
        assertEquals("سلام", MorseCodec.decode("... .-.. .- --", "ar"))
        assertEquals("---- .-.-. -.-. ..-. -...", MorseCodec.encode("こんにちは", "ja"))
        assertEquals("こんにちは", MorseCodec.decode("---- .-.-. -.-. ..-. -...", "ja"))
        assertEquals(".-.. .. ---- ..-", MorseCodec.encode("がこう", "ja"))
        assertEquals("がこう", MorseCodec.decode(".-.. .. ---- ..-", "ja"))
        assertEquals(".--- . ..-.", MorseCodec.encode("한", "ko"))
        assertEquals("ㅎㅏㄴ", MorseCodec.decode(".--- . ..-.", "ko"))
    }

    @Test
    fun hindiGoesThroughLatinTranscription() {
        assertEquals("namaste", TextRomanizer.devanagariToLatin("नमस्ते"))
        val morse = MorseCodec.encode("नमस्ते", "hi")
        assertEquals("-. .- -- .- ... - .", morse)
        assertEquals("namaste", MorseCodec.decode(morse, "hi"))
    }

    @Test
    fun morseWorksForEveryLanguageWithoutThrowing() {
        for (lang in EncodingLanguages.ALL) {
            val sample = when (lang.script) {
                EncodingScript.JAPANESE -> "こんにちは"
                EncodingScript.HANGUL -> "한"
                EncodingScript.CYRILLIC -> "привет"
                EncodingScript.ARABIC -> "سلام"
                EncodingScript.DEVANAGARI -> "नमस्ते"
                EncodingScript.HAN -> "test"
                EncodingScript.LATIN -> "test"
            }
            val encoded = MorseCodec.encode(sample, lang.code)
            assertTrue("morse vide pour ${lang.code}", encoded.isNotEmpty())
            assertTrue(MorseCodec.isMorse(encoded))
            val decoded = MorseCodec.decode(encoded, lang.code)
            assertTrue("décodage vide pour ${lang.code}", decoded.isNotEmpty())
        }
    }

    @Test
    fun signLanguageSpellsAllLanguages() {
        assertEquals("E T E", SignLanguageCodec.toText("Été", "fr"))
        assertEquals("I S I K", SignLanguageCodec.toText("Işık", "tr"))
        assertEquals("P R I V E T", SignLanguageCodec.toText("Привет", "ru"))
        for (lang in EncodingLanguages.ALL) {
            val spelled = SignLanguageCodec.toText("test", lang.code)
            assertFalse("épellation vide pour ${lang.code}", spelled.isBlank())
            assertTrue(spelled.split(' ').all { it.length == 1 })
        }
    }
}
