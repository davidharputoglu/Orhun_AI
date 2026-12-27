package com.harputoglu.orhun.util

import com.harputoglu.orhun.data.local.prefs.UserPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExportSettingsTest {

    @Test
    fun sanitizeKeepsValidValuesAndDropsSecretsOrBadInput() {
        val raw = mapOf(
            "ai_name" to "Orhun",
            "ai_temperature" to "0.9",
            "ai_max_tokens" to "512",
            "ui_language" to "tr",
            "app_theme" to "dark",
            "internet_mode" to "always",
            "preferred_message_app" to "whatsapp",
            "preferred_call_app" to "telegram",
            "preferred_file_app" to "email",
            "robot_size" to "large",
            "robot_opacity" to "2.0",
            "voice_rate" to "1.2",
            "wake_word" to "Orhun",
            "scheduled_export_days" to "7",
            "one_hand_mode" to "true",
            "internet_consent" to "true",
            "style_learning" to "true",
            "location_consent" to "true",
            "sync_token" to "SECRET",
            "incognito" to "true",
            "preferred_call_app_bad" to "x",
            "unknown_key" to "value"
        )
        val clean = ExportSettings.sanitize(raw)
        assertEquals("Orhun", clean["ai_name"])
        assertEquals("0.9", clean["ai_temperature"])
        assertEquals("512", clean["ai_max_tokens"])
        assertEquals("tr", clean["ui_language"])
        assertEquals("dark", clean["app_theme"])
        assertEquals("always", clean["internet_mode"])
        assertEquals("whatsapp", clean["preferred_message_app"])
        assertEquals("telegram", clean["preferred_call_app"])
        assertEquals("email", clean["preferred_file_app"])
        assertEquals("large", clean["robot_size"])
        assertEquals("1.2", clean["voice_rate"])
        assertEquals("Orhun", clean["wake_word"])
        assertEquals("7", clean["scheduled_export_days"])
        assertEquals("true", clean["one_hand_mode"])
        // Valeurs hors bornes et secrets refusés.
        assertNull(clean["robot_opacity"])
        assertNull(clean["internet_consent"])
        assertNull(clean["style_learning"])
        assertNull(clean["location_consent"])
        assertNull(clean["sync_token"])
        assertNull(clean["incognito"])
        assertNull(clean["unknown_key"])
    }

    @Test
    fun sanitizeRejectsInvalidPersonalityThemeAndApps() {
        val clean = ExportSettings.sanitize(
            mapOf(
                "ai_personality" to "pirate",
                "app_theme" to "neon",
                "internet_mode" to "always",
                "preferred_message_app" to "pigeon",
                "preferred_call_app" to "sms",
                "preferred_file_app" to "phone",
                "font_choice" to "Bad Font!",
                "translate_lang" to "français!"
            )
        )
        assertFalse(clean.containsKey("ai_personality"))
        assertFalse(clean.containsKey("app_theme"))
        assertFalse(clean.containsKey("preferred_message_app"))
        assertFalse(clean.containsKey("preferred_call_app"))
        assertFalse(clean.containsKey("preferred_file_app"))
        assertFalse(clean.containsKey("font_choice"))
        assertFalse(clean.containsKey("translate_lang"))
        // internet_mode valide conservé.
        assertEquals("always", clean["internet_mode"])
    }

    @Test
    fun settingsJsonRoundTripsAndFiltersUnknownOnRead() {
        val map = mapOf(
            "ai_name" to "Orhun",
            "ui_language" to "fr",
            "voice_pitch" to "1.1",
            "one_hand_mode" to "false"
        )
        val json = ExportSettings.toJson(map)
        val decoded = ExportSettings.fromJson(json)
        assertEquals(map, decoded)
        // Ancien fichier ou fichier bricolé : les clés inconnues sont ignorées.
        val filtered = ExportSettings.fromJson(
            """{"ai_name":"Orhun","sync_token":"SECRET","ai_temperature":"9"}"""
        )
        assertNotNull(filtered)
        assertEquals("Orhun", filtered!!["ai_name"])
        assertFalse(filtered.containsKey("sync_token"))
        assertFalse(filtered.containsKey("ai_temperature"))
        assertNull(ExportSettings.fromJson("pas du json"))
        assertNull(ExportSettings.fromJson("[1,2,3]"))
    }

    @Test
    fun preferredAppsSelectionValidatesEachField() {
        val ok = ExportSettings.decodePreferredApps(
            """{"message_app":"signal","call_app":"whatsapp","file_app":"system"}"""
        )
        assertNotNull(ok)
        assertEquals("signal", ok!!.messageApp)
        assertEquals("whatsapp", ok.callApp)
        assertEquals("system", ok.fileApp)
        assertEquals(3, ok.count)

        val partial = ExportSettings.decodePreferredApps(
            """{"message_app":"pigeon","call_app":"telegram","file_app":"fax"}"""
        )
        assertNotNull(partial)
        assertNull(partial!!.messageApp)
        assertEquals("telegram", partial.callApp)
        assertNull(partial.fileApp)
        assertEquals(1, partial.count)

        assertNull(ExportSettings.decodePreferredApps("""{"message_app":"pigeon"}"""))
        assertNull(ExportSettings.decodePreferredApps("n'importe quoi"))
    }

    @Test
    fun contactCorrectionsRoundTripAndDropInvalidRows() {
        val source = listOf(
            ExportSettings.BackupCorrection("aimerais", "42", "Emre Cep", 1000L),
            ExportSettings.BackupCorrection("momo", "7", "Mohamed", 2000L)
        )
        val json = ExportSettings.encodeCorrections(source)
        val decoded = ExportSettings.decodeCorrections(json)
        assertEquals(2, decoded.size)
        assertEquals(source[0], decoded[0])
        assertEquals(source[1], decoded[1])

        val messy = """[{"queryKey":"","contactId":"1"},{"queryKey":"ok","contactId":""},
            {"queryKey":"ok","contactId":"3","contactName":"X","timestamp":-5}]"""
        val clean = ExportSettings.decodeCorrections(messy)
        assertEquals(1, clean.size)
        assertEquals("ok", clean[0].queryKey)
        assertEquals(0L, clean[0].timestamp)
        assertTrue(ExportSettings.decodeCorrections("bad json").isEmpty())
    }

    @Test
    fun activeVoiceNameIsReadSafely() {
        assertEquals("Ma voix", ExportSettings.decodeActiveVoiceName("""{"active":"Ma voix","profiles":[]}"""))
        assertNull(ExportSettings.decodeActiveVoiceName("""{"active":""}"""))
        assertNull(ExportSettings.decodeActiveVoiceName("bad"))
    }

    @Test
    fun sanitizeAcceptsEmptyWakeWordAndCustomFontName() {
        val clean = ExportSettings.sanitize(
            mapOf(
                "wake_word" to "",
                "custom_font_name" to "Ma police",
                "active_style_profile" to "pro_2",
                "ai_avatar" to "robot_default"
            )
        )
        assertEquals("", clean["wake_word"])
        assertEquals("Ma police", clean["custom_font_name"])
        assertEquals("pro_2", clean["active_style_profile"])
        assertEquals("robot_default", clean["ai_avatar"])
        assertEquals("tiny", ExportSettings.sanitize(mapOf("robot_size" to "tiny"))["robot_size"])
        assertEquals("runes", ExportSettings.sanitize(mapOf("ai_avatar" to "runes"))["ai_avatar"])
    }

    @Test
    fun robotCustomSizeIsValidatedAndFallsBackToPreset() {
        assertEquals("36", ExportSettings.sanitize(mapOf("robot_size_dp" to "36"))["robot_size_dp"])
        assertEquals("77", ExportSettings.sanitize(mapOf("robot_size_dp" to "77"))["robot_size_dp"])
        assertEquals("160", ExportSettings.sanitize(mapOf("robot_size_dp" to "160"))["robot_size_dp"])
        assertEquals("0", ExportSettings.sanitize(mapOf("robot_size_dp" to "0"))["robot_size_dp"])
        assertNull(ExportSettings.sanitize(mapOf("robot_size_dp" to "35"))["robot_size_dp"])
        assertNull(ExportSettings.sanitize(mapOf("robot_size_dp" to "161"))["robot_size_dp"])
        assertEquals(48, UserPreferences.effectiveRobotSizeDp(UserPreferences.ROBOT_TINY, 0))
        assertEquals(80, UserPreferences.effectiveRobotSizeDp(UserPreferences.ROBOT_SMALL, 0))
        assertEquals(120, UserPreferences.effectiveRobotSizeDp(UserPreferences.ROBOT_MEDIUM, 0))
        assertEquals(160, UserPreferences.effectiveRobotSizeDp(UserPreferences.ROBOT_LARGE, 0))
        assertEquals(77, UserPreferences.effectiveRobotSizeDp(UserPreferences.ROBOT_MEDIUM, 77))
        assertEquals(36, UserPreferences.effectiveRobotSizeDp(UserPreferences.ROBOT_SMALL, 36))
        assertEquals(160, UserPreferences.effectiveRobotSizeDp(UserPreferences.ROBOT_SMALL, 160))
        assertEquals(120, UserPreferences.effectiveRobotSizeDp(UserPreferences.ROBOT_MEDIUM, 10))
    }
}
