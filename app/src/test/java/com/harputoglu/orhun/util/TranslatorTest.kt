package com.harputoglu.orhun.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory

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
    fun bundledLanguagePacksContainAllAccessibilityTexts() {
        val dir = listOf(
            File("src/main/assets/language-packs"),
            File("app/src/main/assets/language-packs")
        ).firstOrNull { it.isDirectory }
        assertNotNull("Dossier assets/language-packs introuvable", dir)
        val files = dir!!.listFiles { f -> f.isFile && f.name.endsWith(".json") && f.name != "index.json" }
            ?.sortedBy { it.name } ?: emptyList()
        assertEquals(39, files.size)
        val keys = listOf(
            "accessibility_language",
            "tools_braille_title",
            "tools_braille_hint",
            "tools_braille_mode_encode",
            "tools_braille_mode_decode",
            "tools_braille_note",
            "tools_braille_note_decode",
            "tools_morse_title",
            "tools_morse_hint",
            "tools_morse_mode_encode",
            "tools_morse_mode_decode",
            "tools_morse_note",
            "tools_morse_note_decode",
            "tools_sign_title",
            "tools_sign_hint",
            "tools_sign_note"
        )
        assertEquals(16, keys.size)
        val resDir = listOf(
            File("src/main/res"),
            File("app/src/main/res")
        ).firstOrNull { it.isDirectory }
        assertNotNull("Dossier res introuvable", resDir)
        val referenceFr = loadAccessibilityStrings(resDir!!, "values")
        val referenceEn = loadAccessibilityStrings(resDir, "values-en")
        keys.forEach { key ->
            assertNotNull("Clé française manquante : $key", referenceFr[key])
            assertNotNull("Clé anglaise manquante : $key", referenceEn[key])
        }
        val legitimateIdentical = mapOf(
            "tools_braille_title" to setOf("braille")
        )
        files.forEach { file ->
            val code = file.name.removeSuffix(".json")
            val pack = LanguagePackFormat.parse(file.readText(), code)
            assertNotNull("Pack invalide : $code", pack)
            keys.forEach { key ->
                val value = pack!!.strings[key]
                assertNotNull("Clé d'accessibilité manquante : $code.$key", value)
                assertTrue("Clé d'accessibilité vide : $code.$key", value!!.isNotBlank())
            }
            if (code != "fr" && code != "en") {
                keys.forEach { key ->
                    val value = pack!!.strings[key]!!
                    val normalized = value.trim().lowercase(Locale.ROOT)
                    val french = referenceFr[key]!!.trim().lowercase(Locale.ROOT)
                    val english = referenceEn[key]!!.trim().lowercase(Locale.ROOT)
                    val allowed = legitimateIdentical[key]?.contains(normalized) == true
                    assertFalse(
                        "Traduction identique au français ou à l'anglais : $code.$key = \"$value\"",
                        !allowed && (normalized == french || normalized == english)
                    )
                }
            }
        }
    }

    @Test
    fun bundledLanguagePacksContainAllRobotAndSimpleAutomationTexts() {
        val dir = listOf(
            File("src/main/assets/language-packs"),
            File("app/src/main/assets/language-packs")
        ).firstOrNull { it.isDirectory }
        assertNotNull("Dossier assets/language-packs introuvable", dir)
        val files = dir!!.listFiles { f -> f.isFile && f.name.endsWith(".json") && f.name != "index.json" }
            ?.sortedBy { it.name } ?: emptyList()
        assertEquals(39, files.size)
        val robotKeys = listOf(
            "action_close", "ai_cancelled", "ai_error_context", "ai_error_generic",
            "ai_not_installed", "ai_thinking", "avatar_runes", "overlay_channel_name",
            "overlay_input_hint", "overlay_menu_hide", "overlay_menu_image",
            "overlay_menu_settings", "overlay_menu_size", "overlay_notification_text",
            "overlay_notification_title", "overlay_send", "overlay_voice", "robot_desc",
            "robot_size_dp_value", "robot_size_large", "robot_size_medium",
            "robot_size_small", "robot_size_tiny", "settings_robot_opacity_value",
            "settings_robot_show", "settings_robot_size", "settings_robot_size_range",
            "settings_robot_size_value", "settings_robot_snap", "settings_section_robot",
            "voice_input_unavailable"
        )
        val simpleAutomationKeys = listOf(
            "auto_act_hint_message", "auto_act_message", "auto_advanced_toggle",
            "auto_cond_hint_weekly", "auto_cond_weekly",
            "auto_simple_act_message", "auto_simple_act_notify", "auto_simple_act_open_app",
            "auto_simple_action", "auto_simple_add", "auto_simple_added", "auto_simple_app",
            "auto_simple_app_empty", "auto_simple_app_loading", "auto_simple_day_fri",
            "auto_simple_day_mon", "auto_simple_day_sat", "auto_simple_day_sun",
            "auto_simple_day_thu", "auto_simple_day_tue", "auto_simple_day_wed",
            "auto_simple_days", "auto_simple_days_all", "auto_simple_days_hint",
            "auto_simple_days_weekdays", "auto_simple_days_weekend", "auto_simple_message_app",
            "auto_simple_message_hint", "auto_simple_message_note", "auto_simple_message_text",
            "auto_simple_message_to", "auto_simple_notification_name",
            "auto_simple_notifications_allow", "auto_simple_notifications_off",
            "auto_simple_notify_text", "auto_simple_required_app", "auto_simple_required_days",
            "auto_simple_required_message", "auto_simple_required_notify",
            "auto_simple_required_target", "auto_simple_required_time",
            "auto_simple_target_unsupported", "auto_simple_time_add", "auto_simple_time_custom",
            "auto_simple_time_invalid", "auto_simple_times", "auto_simple_title"
        )
        assertEquals(31, robotKeys.size)
        assertEquals(47, simpleAutomationKeys.size)
        val resDir = listOf(
            File("src/main/res"),
            File("app/src/main/res")
        ).firstOrNull { it.isDirectory }
        assertNotNull("Dossier res introuvable", resDir)
        val referenceFr = loadXmlStrings(resDir!!, "values")
        val referenceEn = loadXmlStrings(resDir, "values-en")
        (robotKeys + simpleAutomationKeys).forEach { key ->
            assertNotNull("Clé française manquante : $key", referenceFr[key])
            assertNotNull("Clé anglaise manquante : $key", referenceEn[key])
        }
        val abbreviatedDayKeys = setOf(
            "auto_simple_day_mon", "auto_simple_day_tue", "auto_simple_day_wed",
            "auto_simple_day_thu", "auto_simple_day_fri", "auto_simple_day_sat",
            "auto_simple_day_sun", "auto_simple_days_weekdays"
        )
        val legitimateIdentical = mapOf(
            "robot_desc" to setOf("robot"),
            "robot_size_dp_value" to setOf("%1\$d dp"),
            "auto_simple_message_app" to setOf("app"),
            "auto_simple_days_weekend" to setOf("weekend")
        )
        val groups = listOf(
            "robot flottant" to robotKeys,
            "automatisation simplifiée" to simpleAutomationKeys
        )
        files.forEach { file ->
            val code = file.name.removeSuffix(".json")
            val pack = LanguagePackFormat.parse(file.readText(), code)
            assertNotNull("Pack invalide : $code", pack)
            groups.forEach { (label, keys) ->
                keys.forEach { key ->
                    val value = pack!!.strings[key]
                    assertNotNull("Clé $label manquante : $code.$key", value)
                    assertTrue("Clé $label vide : $code.$key", !value.isNullOrBlank())
                    if (code != "fr" && code != "en") {
                        val normalized = value!!.trim().lowercase(Locale.ROOT)
                        val french = referenceFr[key]!!.trim().lowercase(Locale.ROOT)
                        val english = referenceEn[key]!!.trim().lowercase(Locale.ROOT)
                        val allowed = key in abbreviatedDayKeys ||
                            legitimateIdentical[key]?.contains(normalized) == true
                        assertFalse(
                            "Traduction $label identique au français ou à l'anglais : $code.$key = \"$value\"",
                            !allowed && (normalized == french || normalized == english)
                        )
                    }
                }
            }
        }
    }

    @Test
    fun bundledLanguagePacksContainAllToolTexts() {
        val dir = listOf(
            File("src/main/assets/language-packs"),
            File("app/src/main/assets/language-packs")
        ).firstOrNull { it.isDirectory }
        assertNotNull("Dossier assets/language-packs introuvable", dir)
        val files = dir!!.listFiles { f -> f.isFile && f.name.endsWith(".json") && f.name != "index.json" }
            ?.sortedBy { it.name } ?: emptyList()
        assertEquals(39, files.size)
        val toolKeys = listOf(
            "tools_allow_internet",
            "tools_blocked_incognito",
            "tools_blocked_offline",
            "tools_calc_button",
            "tools_calc_error",
            "tools_calc_examples",
            "tools_calc_hint",
            "tools_calc_title",
            "tools_copied",
            "tools_copy",
            "tools_files_button",
            "tools_files_empty",
            "tools_files_hint",
            "tools_files_open_error",
            "tools_files_title",
            "tools_form_analyze",
            "tools_form_answer_hint",
            "tools_form_fill",
            "tools_form_no_placeholders",
            "tools_form_result",
            "tools_form_sources",
            "tools_form_template",
            "tools_form_title",
            "tools_internet_ok",
            "tools_intro",
            "tools_need_consent",
            "tools_news_button",
            "tools_news_empty",
            "tools_news_error",
            "tools_news_title",
            "tools_notif_channel",
            "tools_notif_text",
            "tools_runes_copy",
            "tools_runes_hint",
            "tools_runes_note",
            "tools_runes_title",
            "tools_search_button",
            "tools_search_empty",
            "tools_search_error",
            "tools_search_hint",
            "tools_search_title",
            "tools_title",
            "tools_tr_clear_all",
            "tools_tr_close",
            "tools_tr_delete",
            "tools_tr_favorite",
            "tools_tr_history",
            "tools_tr_history_empty",
            "tools_tr_history_title",
            "tools_tr_voice",
            "tools_tr_voice_prompt",
            "tools_tr_voice_unavailable",
            "tools_translate_button",
            "tools_translate_hint",
            "tools_translate_need_model",
            "tools_translate_result",
            "tools_translate_target",
            "tools_translate_title",
            "tools_weather_button",
            "tools_weather_city",
            "tools_weather_error",
            "tools_weather_loading",
            "tools_weather_result",
            "tools_weather_title"
        )
        assertEquals(64, toolKeys.size)
        files.forEach { file ->
            val code = file.name.removeSuffix(".json")
            val pack = LanguagePackFormat.parse(file.readText(), code)
            assertNotNull("Pack invalide : $code", pack)
            toolKeys.forEach { key ->
                val value = pack!!.strings[key]
                assertNotNull("Clé outil manquante : $code.$key", value)
                assertTrue("Clé outil vide : $code.$key", value!!.isNotBlank())
            }
        }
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

    private fun loadXmlStrings(resDir: File, folder: String): Map<String, String> {
        val dir = File(resDir, folder)
        assertTrue("Dossier de ressources introuvable : ${dir.path}", dir.isDirectory)
        val strings = mutableMapOf<String, String>()
        dir.listFiles { f -> f.isFile && f.name.endsWith(".xml") }
            ?.sortedBy { it.name }
            ?.forEach { file ->
                val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
                val nodes = document.getElementsByTagName("string")
                for (index in 0 until nodes.length) {
                    val element = nodes.item(index) as Element
                    val name = element.getAttribute("name")
                    if (name.isNotEmpty()) strings[name] = element.textContent
                }
            }
        return strings
    }

    private fun loadAccessibilityStrings(resDir: File, folder: String): Map<String, String> {
        val file = File(resDir, "$folder/strings_accessibility.xml")
        assertTrue("Ressource introuvable : ${file.path}", file.isFile)
        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val nodes = document.getElementsByTagName("string")
        return (0 until nodes.length).associate { index ->
            val element = nodes.item(index) as Element
            element.getAttribute("name") to element.textContent
        }
    }
}
