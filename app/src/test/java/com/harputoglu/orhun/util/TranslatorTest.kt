package com.harputoglu.orhun.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class TranslatorTest {

    @Test
    fun languageListCoversTurkicAndInternationalLanguages() {
        assertTrue(Translator.LANGUAGES.size >= 30)
        listOf("fr", "en", "tr", "az", "kk", "uz", "tk", "ky", "tt", "ba", "ug", "sah", "la", "ar", "ru")
            .forEach { code ->
                assertTrue("Code manquant : $code", Translator.LANGUAGES.containsKey(code))
            }
        assertEquals("Français", Translator.LANGUAGES["fr"])
        assertEquals("Azéri", Translator.LANGUAGES["az"])
    }

    @Test
    fun languageListContainsAllTurkicLanguagesAndClassicalLatin() {
        val turkic = listOf(
            "tr", "az", "tk", "uz", "kk", "ky", "ug", "tt", "ba", "cv", "sah", "gag", "kaa",
            "kum", "nog", "crh", "krc", "alt", "kjh", "tyv", "cjs", "dlg", "kmz", "afsh",
            "qxq", "slr", "ybe", "klj", "argh"
        )
        assertEquals(29, turkic.size)
        turkic.forEach { code ->
            assertTrue("Langue turcique manquante : $code", Translator.LANGUAGES.containsKey(code))
        }
        assertTrue(Translator.TURKIC_CODES.all { Translator.LANGUAGES.containsKey(it) })
        assertTrue(Translator.LANGUAGES.containsKey("la"))
        assertEquals(42, Translator.LANGUAGES.size)
        assertEquals("Latin", Translator.LANGUAGES["la"])
        assertEquals("Tchouvache", Translator.LANGUAGES["cv"])
    }

    @Test
    fun promptWorksForNewTurkicLanguages() {
        assertTrue(Translator.buildPrompt("Bonjour", "cv").contains("Tchouvache"))
        assertTrue(Translator.buildPrompt("Bonjour", "sah").contains("Yakoute"))
        assertTrue(Translator.buildPrompt("Bonjour", "kjh").contains("Khakas"))
    }

    @Test
    fun promptNamesTargetLanguage() {
        val prompt = Translator.buildPrompt("Bonjour le monde", "en")
        assertTrue(prompt.contains("Anglais"))
        assertTrue(prompt.contains("Bonjour le monde"))
        assertTrue(prompt.contains("uniquement"))
    }

    @Test
    fun promptWorksForTurkicLanguages() {
        val prompt = Translator.buildPrompt("Merhaba", "kk")
        assertTrue(prompt.contains("Kazakh"))
        assertTrue(prompt.contains("Merhaba"))
    }

    @Test
    fun promptAcceptsUppercaseCodes() {
        val prompt = Translator.buildPrompt("Hello", "TR")
        assertTrue(prompt.contains("Turc"))
    }

    @Test
    fun promptMentionsClassicalLatin() {
        val prompt = Translator.buildPrompt("La guerre des Gaules", "la")
        assertTrue(prompt.contains("Latin"))
        assertTrue(prompt.contains("latin classique"))
    }

    @Test
    fun unknownCodeIsKeptAsIs() {
        val prompt = Translator.buildPrompt("Test", "xx-yy")
        assertTrue(prompt.contains("xx-yy"))
    }

    @Test
    fun promptTrimsText() {
        val prompt = Translator.buildPrompt("   Salut   ", "en")
        assertTrue(prompt.contains("Salut"))
        assertFalse(prompt.contains("   Salut"))
    }

    @Test
    fun emptyTargetFallsBackToEnglish() {
        val prompt = Translator.buildPrompt("Test", "  ")
        assertTrue(prompt.contains("Anglais"))
    }

    @Test
    fun promptMentionsDetectedSourceLanguage() {
        val prompt = Translator.buildPrompt("Bonjour le monde", "en", "fr")
        assertTrue(prompt.contains("Le texte source est en Français"))
        assertTrue(prompt.contains("Anglais"))
    }

    @Test
    fun detectSourceReturnsAutoForBlankText() {
        assertEquals("auto", Translator.detectSource("   "))
    }

    @Test
    fun languageDetectorFindsCommonLanguages() {
        assertEquals("fr", LanguageDetector.detect("Bonjour, je suis très content de vous voir aujourd'hui."))
        assertEquals("en", LanguageDetector.detect("Hello, how are you today? I will send a message."))
        assertEquals("tr", LanguageDetector.detect("Merhaba, bugün nasılsın? Sana bir mesaj göndereceğim."))
        assertEquals("az", LanguageDetector.detect("Salam, bu gün necəsiniz? Sizə bir mesaj göndərəcəyəm."))
        assertEquals("de", LanguageDetector.detect("Guten Tag, wie geht es Ihnen? Danke für die Nachricht."))
        assertEquals("la", LanguageDetector.detect("Gallia est omnis divisa in partes tres. Salve, gratias."))
    }

    @Test
    fun languageDetectorFindsScriptsAndTurkicVariants() {
        assertEquals("ru", LanguageDetector.detect("Привет, как дела сегодня?"))
        assertEquals("cv", LanguageDetector.detect("Салам! Эпӗ чӑвашла калаҫатӑп."))
        assertEquals("sah", LanguageDetector.detect("Эҕэ, мин сахалыы саҥарабын."))
        assertEquals("kk", LanguageDetector.detect("Сәлеметсіз бе? Бұл қазақша мәтін, рахмет."))
        assertEquals("ug", LanguageDetector.detect("مەن ئۇيغۇرچە يازىمەن"))
        assertEquals("ar", LanguageDetector.detect("مرحبا كيف حالك اليوم"))
        assertEquals("ja", LanguageDetector.detect("こんにちは世界"))
        assertEquals("ko", LanguageDetector.detect("안녕하세요"))
        assertEquals("zh", LanguageDetector.detect("你好，今天怎么样？"))
        assertEquals("hi", LanguageDetector.detect("नमस्ते, आप कैसे हैं?"))
    }

    @Test
    fun languageDetectorRespectsAllowedCodes() {
        val detected = LanguageDetector.detect("Hello, how are you today?", setOf("fr", "tr"))
        assertTrue(detected == "fr" || detected == "tr")
    }

    @Test
    fun myMemoryResponseIsParsedAndEntitiesDecoded() {
        val json = """{"responseData":{"translatedText":"Bonjour &#39;monde&#39; &amp; salut"},"responseStatus":200}"""
        assertEquals("Bonjour 'monde' & salut", Translator.parseMyMemoryResponse(json))
        assertEquals("", Translator.parseMyMemoryResponse("""{"responseStatus":403,"responseData":{"translatedText":"X"}}"""))
        assertEquals("", Translator.parseMyMemoryResponse("pas du json"))
        assertEquals("zh-CN", Translator.onlineCode("zh"))
        assertEquals("tr", Translator.onlineCode("TR"))
    }

    @Test
    fun bundledLanguagePacksAreValidAndCoverInterfaceLanguages() {
        val dir = listOf(
            File("src/main/assets/language-packs"),
            File("app/src/main/assets/language-packs")
        ).firstOrNull { it.isDirectory }
        assertNotNull("Dossier assets/language-packs introuvable", dir)
        val files = dir!!.listFiles { f -> f.isFile && f.name.endsWith(".json") && f.name != "index.json" }
            ?.sortedBy { it.name } ?: emptyList()
        assertEquals(39, files.size)
        val index = File(dir, "index.json").readText()
        files.forEach { file ->
            val code = file.name.removeSuffix(".json")
            val pack = LanguagePackFormat.parse(file.readText(), code)
            assertNotNull("Pack invalide : $code", pack)
            assertTrue("Nom vide : $code", !pack!!.name.isBlank())
            assertTrue("Strings vides : $code", pack.strings.isNotEmpty())
            assertTrue("Index sans $code", index.contains("\"$code\""))
        }
        val expected = listOf(
            "gag", "kaa", "kum", "nog", "krc", "alt", "kjh", "cjs",
            "dlg", "kmz", "afsh", "qxq", "slr", "ybe", "klj", "argh"
        )
        expected.forEach { code ->
            assertTrue("Pack turcique manquant : $code", files.any { it.name == "$code.json" })
        }
        assertEquals(39, LanguagePacks.DOWNLOADABLE.size)
        assertEquals(42, 3 + LanguagePacks.DOWNLOADABLE.size)
        expected.forEach { code ->
            assertTrue("Langue absente du sélecteur : $code", LanguagePacks.DOWNLOADABLE.any { it.code == code })
            assertTrue("Langue absente du traducteur : $code", Translator.LANGUAGES.containsKey(code))
        }
    }
}
