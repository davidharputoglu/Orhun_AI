package com.harputoglu.orhun.util

import android.content.Context
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/**
 * Réglages et petites métadonnées ajoutés à la sauvegarde ZIP complète.
 *
 * Fonctions pures de validation / sérialisation (testables en JVM) et lecture/écriture
 * des préférences. Les secrets (jeton de synchronisation, PIN, motifs, consentements
 * internet/localisation/apprentissage) ne sont jamais exportés ni restaurés.
 */
object ExportSettings {

    const val FILE_SETTINGS = "settings.json"
    const val FILE_PREFERRED_APPS = "preferred_apps.json"
    const val FILE_CORRECTIONS = "contact_corrections.json"
    const val FILE_VOICE_PROFILES = "voice_profiles.json"

    const val MAX_CORRECTIONS = 5000
    const val MAX_VOICE_PROFILES = 100

    data class BackupCorrection(
        val queryKey: String,
        val contactId: String,
        val contactName: String,
        val timestamp: Long
    )

    data class PreferredAppsSelection(
        val messageApp: String? = null,
        val callApp: String? = null,
        val fileApp: String? = null
    ) {
        val count: Int
            get() = listOfNotNull(messageApp, callApp, fileApp).size
    }

    val BOOLEAN_KEYS = setOf(
        "confirm_before_action", "speak_replies", "robot_snap_edge",
        "wake_whisper_mode", "wake_haptic", "action_log_enabled",
        "notify_internet", "notify_app_control", "one_hand_mode", "notif_translate"
    )

    val VALID_PERSONALITIES = UserPreferences.PERSONALITIES.toSet() + "custom"
    private val VALID_THEMES = setOf(
        UserPreferences.THEME_SYSTEM, UserPreferences.THEME_LIGHT, UserPreferences.THEME_DARK
    )
    private val VALID_INTERNET = setOf(
        UserPreferences.INTERNET_OFFLINE, UserPreferences.INTERNET_ON_DEMAND,
        UserPreferences.INTERNET_ALWAYS, UserPreferences.INTERNET_ASK
    )
    private val VALID_ROBOT_SIZES = setOf(
        UserPreferences.ROBOT_TINY, UserPreferences.ROBOT_SMALL, UserPreferences.ROBOT_MEDIUM, UserPreferences.ROBOT_LARGE
    )

    private val LANG_REGEX = Regex("^[a-z]{2,8}$")
    private val FONT_REGEX = Regex("^[a-z0-9_]{1,40}$")
    private val KEYBOARD_REGEX = Regex("^[a-z0-9_-]{1,24}$")
    private val STYLE_PROFILE_REGEX = Regex("^[a-z0-9_-]{1,20}$")
    private val AVATAR_REGEX = Regex("^[a-z0-9_-]{1,60}$")

    private fun isTrueFalse(v: String): Boolean {
        val low = v.trim().lowercase(Locale.ROOT)
        return low == "true" || low == "false"
    }

    /** Valide une valeur de réglage ; null si la clé ou la valeur est refusée. */
    fun sanitizeValue(key: String, raw: String): String? {
        val v = raw.trim()
        return when (key) {
            "ai_name" -> v.takeIf { it.isNotEmpty() && it.length <= 24 }
            "ai_appellations" -> raw.trim().takeIf { it.length <= 200 }
            "ai_personality" -> v.takeIf { it in VALID_PERSONALITIES }
            "ai_temperature" -> v.toFloatOrNull()
                ?.takeIf { it.isFinite() && it in 0f..2f }?.toString()
            "ai_max_tokens" -> v.toIntOrNull()?.takeIf { it in 64..2048 }?.toString()
            "ui_language" -> v.lowercase(Locale.ROOT).takeIf { LANG_REGEX.matches(it) }
            "app_theme" -> v.takeIf { it in VALID_THEMES }
            "screen_brightness" -> v.toFloatOrNull()
                ?.takeIf { it.isFinite() && it in 0.3f..1f }?.toString()
            "internet_mode" -> v.takeIf { it in VALID_INTERNET }
            "internet_data_limit_mb" -> v.toIntOrNull()?.takeIf { it in 0..100000 }?.toString()
            "robot_size" -> v.takeIf { it in VALID_ROBOT_SIZES }
            "robot_size_dp" -> v.toIntOrNull()?.takeIf {
                it == 0 || it in UserPreferences.ROBOT_MIN_DP..UserPreferences.ROBOT_MAX_DP
            }?.toString()
            "robot_opacity" -> v.toFloatOrNull()
                ?.takeIf { it.isFinite() && it in 0.5f..1f }?.toString()
            "preferred_message_app" -> v.lowercase(Locale.ROOT)
                .takeIf { it in PreferredApps.MESSAGE_APPS }
            "preferred_call_app" -> v.lowercase(Locale.ROOT)
                .takeIf { it in PreferredApps.CALL_APPS }
            "preferred_file_app" -> v.lowercase(Locale.ROOT)
                .takeIf { it in PreferredApps.FILE_APPS }
            "voice_rate", "voice_pitch" -> v.toFloatOrNull()
                ?.takeIf { it.isFinite() && it in 0.5f..2f }?.toString()
            "wake_word" -> raw.trim().takeIf { it.length <= 60 }
            "wake_sensitivity" -> v.toFloatOrNull()
                ?.takeIf { it.isFinite() && it in 0f..1f }?.toString()
            "font_choice" -> v.takeIf { FONT_REGEX.matches(it) }
            "keyboard_theme" -> v.takeIf { KEYBOARD_REGEX.matches(it) }
            "translate_lang" -> v.lowercase(Locale.ROOT).takeIf { LANG_REGEX.matches(it) }
            "active_style_profile" -> v.lowercase(Locale.ROOT)
                .takeIf { STYLE_PROFILE_REGEX.matches(it) }
            "writer_custom_style" -> raw.trim().takeIf { it.length <= 500 }
            "scheduled_export_days" -> v.toIntOrNull()?.takeIf { it in 0..90 }?.toString()
            "ai_avatar" -> v.takeIf { AVATAR_REGEX.matches(it) }
            "custom_font_name" -> v.takeIf { it.length <= 80 }
            in BOOLEAN_KEYS -> v.lowercase(Locale.ROOT).takeIf { isTrueFalse(it) }
            else -> null
        }
    }

    /** Filtre un ensemble de réglages : seules les clés connues et valeurs valides restent. */
    fun sanitize(raw: Map<String, String>): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        for ((key, value) in raw) {
            sanitizeValue(key, value)?.let { out[key] = it }
        }
        return out
    }

    /** Lit tous les réglages exportables des préférences du profil actif. */
    fun collect(prefs: UserPreferences): Map<String, String> = linkedMapOf(
        "ai_name" to prefs.aiName,
        "ai_appellations" to prefs.aiAppellations,
        "ai_personality" to prefs.aiPersonality,
        "ai_temperature" to prefs.aiTemperature.toString(),
        "ai_max_tokens" to prefs.aiMaxTokens.toString(),
        "ui_language" to prefs.uiLanguage,
        "app_theme" to prefs.appTheme,
        "screen_brightness" to prefs.screenBrightness.toString(),
        "internet_mode" to prefs.internetMode,
        "internet_data_limit_mb" to prefs.internetDataLimitMb.toString(),
        "robot_size" to prefs.robotSize,
        "robot_size_dp" to prefs.robotSizeDp.toString(),
        "robot_opacity" to prefs.robotOpacity.toString(),
        "robot_snap_edge" to prefs.robotSnapToEdge.toString(),
        "preferred_message_app" to PreferredApps.messageApp(prefs),
        "preferred_call_app" to PreferredApps.callApp(prefs),
        "preferred_file_app" to PreferredApps.fileApp(prefs),
        "confirm_before_action" to prefs.confirmBeforeAction.toString(),
        "speak_replies" to prefs.speakReplies.toString(),
        "voice_rate" to prefs.voiceRate.toString(),
        "voice_pitch" to prefs.voicePitch.toString(),
        "wake_word" to prefs.wakeWord,
        "wake_sensitivity" to prefs.wakeSensitivity.toString(),
        "wake_whisper_mode" to prefs.wakeWhisperMode.toString(),
        "wake_haptic" to prefs.wakeHaptic.toString(),
        "font_choice" to prefs.fontChoice,
        "custom_font_name" to prefs.customFontName,
        "keyboard_theme" to prefs.keyboardTheme,
        "translate_lang" to prefs.translateLang,
        "active_style_profile" to prefs.activeStyleProfile,
        "writer_custom_style" to prefs.writerCustomStyle,
        "action_log_enabled" to prefs.actionLogEnabled.toString(),
        "notify_internet" to prefs.notifyInternet.toString(),
        "notify_app_control" to prefs.notifyAppControl.toString(),
        "scheduled_export_days" to prefs.scheduledExportDays.toString(),
        "one_hand_mode" to prefs.oneHandMode.toString(),
        "notif_translate" to prefs.notifTranslateEnabled.toString(),
        "ai_avatar" to prefs.aiAvatar
    ).let(::sanitize)

    /** Applique des réglages validés aux préférences. Retourne le nombre de clés appliquées. */
    fun apply(prefs: UserPreferences, raw: Map<String, String>): Int {
        val clean = sanitize(raw)
        var count = 0
        fun boolean(key: String, setter: (Boolean) -> Unit) {
            val v = clean[key]?.toBooleanStrictOrNull() ?: return
            runCatching { setter(v) }.onSuccess { count++ }
        }
        fun float(key: String, setter: (Float) -> Unit) {
            val v = clean[key]?.toFloatOrNull() ?: return
            runCatching { setter(v) }.onSuccess { count++ }
        }
        fun int(key: String, setter: (Int) -> Unit) {
            val v = clean[key]?.toIntOrNull() ?: return
            runCatching { setter(v) }.onSuccess { count++ }
        }
        fun text(key: String, setter: (String) -> Unit) {
            val v = clean[key] ?: return
            runCatching { setter(v) }.onSuccess { count++ }
        }

        text("ai_name") { prefs.aiName = it }
        text("ai_appellations") { prefs.aiAppellations = it }
        text("ai_personality") { prefs.aiPersonality = it }
        float("ai_temperature") { prefs.aiTemperature = it }
        int("ai_max_tokens") { prefs.aiMaxTokens = it }
        text("ui_language") { prefs.uiLanguage = it }
        text("app_theme") { prefs.appTheme = it }
        float("screen_brightness") { prefs.screenBrightness = it }
        text("internet_mode") { prefs.internetMode = it }
        int("internet_data_limit_mb") { prefs.internetDataLimitMb = it }
        text("robot_size") { prefs.robotSize = it }
        int("robot_size_dp") { prefs.robotSizeDp = it }
        float("robot_opacity") { prefs.robotOpacity = it }
        boolean("robot_snap_edge") { prefs.robotSnapToEdge = it }
        text("preferred_message_app") { PreferredApps.setMessageApp(prefs, it) }
        text("preferred_call_app") { PreferredApps.setCallApp(prefs, it) }
        text("preferred_file_app") { PreferredApps.setFileApp(prefs, it) }
        boolean("confirm_before_action") { prefs.confirmBeforeAction = it }
        boolean("speak_replies") { prefs.speakReplies = it }
        float("voice_rate") { prefs.voiceRate = it }
        float("voice_pitch") { prefs.voicePitch = it }
        text("wake_word") { prefs.wakeWord = it }
        float("wake_sensitivity") { prefs.wakeSensitivity = it }
        boolean("wake_whisper_mode") { prefs.wakeWhisperMode = it }
        boolean("wake_haptic") { prefs.wakeHaptic = it }
        text("font_choice") { prefs.fontChoice = it }
        text("custom_font_name") { prefs.customFontName = it }
        text("keyboard_theme") { prefs.keyboardTheme = it }
        text("translate_lang") { prefs.translateLang = it }
        text("active_style_profile") { prefs.activeStyleProfile = it }
        text("writer_custom_style") { prefs.writerCustomStyle = it }
        boolean("action_log_enabled") { prefs.actionLogEnabled = it }
        boolean("notify_internet") { prefs.notifyInternet = it }
        boolean("notify_app_control") { prefs.notifyAppControl = it }
        int("scheduled_export_days") { prefs.scheduledExportDays = it }
        boolean("one_hand_mode") { prefs.oneHandMode = it }
        boolean("notif_translate") { prefs.notifTranslateEnabled = it }
        text("ai_avatar") { prefs.aiAvatar = it }
        return count
    }

    fun toJson(settings: Map<String, String>): String {
        val obj = JSONObject()
        settings.forEach { (k, v) -> obj.put(k, v) }
        return obj.toString()
    }

    /** Relit settings.json ; null si le JSON est invalide. */
    fun fromJson(text: String): Map<String, String>? = runCatching {
        val obj = JSONObject(text)
        val map = LinkedHashMap<String, String>()
        obj.keys().forEach { key ->
            if (!obj.isNull(key)) {
                val value = obj.opt(key)
                if (value is String || value is Number || value is Boolean) map[key] = value.toString()
            }
        }
        sanitize(map)
    }.getOrNull()

    // ----- Applications préférées -----

    fun encodePreferredApps(prefs: UserPreferences): String = JSONObject()
        .put("version", 1)
        .put("message_app", PreferredApps.messageApp(prefs))
        .put("call_app", PreferredApps.callApp(prefs))
        .put("file_app", PreferredApps.fileApp(prefs))
        .toString()

    fun decodePreferredApps(text: String): PreferredAppsSelection? = runCatching {
        val obj = JSONObject(text)
        val msg = obj.optString("message_app", "").trim().lowercase(Locale.ROOT)
            .takeIf { it in PreferredApps.MESSAGE_APPS }
        val call = obj.optString("call_app", "").trim().lowercase(Locale.ROOT)
            .takeIf { it in PreferredApps.CALL_APPS }
        val file = obj.optString("file_app", "").trim().lowercase(Locale.ROOT)
            .takeIf { it in PreferredApps.FILE_APPS }
        if (msg == null && call == null && file == null) null
        else PreferredAppsSelection(msg, call, file)
    }.getOrNull()

    fun applyPreferredApps(prefs: UserPreferences, selection: PreferredAppsSelection): Int {
        var count = 0
        selection.messageApp?.let { PreferredApps.setMessageApp(prefs, it); count++ }
        selection.callApp?.let { PreferredApps.setCallApp(prefs, it); count++ }
        selection.fileApp?.let { PreferredApps.setFileApp(prefs, it); count++ }
        return count
    }

    // ----- Corrections de contacts -----

    fun encodeCorrections(list: List<BackupCorrection>): String {
        val arr = JSONArray()
        list.take(MAX_CORRECTIONS).forEach { c ->
            arr.put(
                JSONObject()
                    .put("queryKey", c.queryKey.take(200))
                    .put("contactId", c.contactId.take(120))
                    .put("contactName", c.contactName.take(200))
                    .put("timestamp", c.timestamp)
            )
        }
        return arr.toString()
    }

    fun decodeCorrections(text: String): List<BackupCorrection> = runCatching {
        val arr = JSONArray(text)
        val result = ArrayList<BackupCorrection>()
        for (i in 0 until minOf(arr.length(), MAX_CORRECTIONS)) {
            val o = arr.optJSONObject(i) ?: continue
            val query = o.optString("queryKey").trim().take(200)
            val id = o.optString("contactId").trim().take(120)
            val name = o.optString("contactName").trim().take(200)
            if (query.isEmpty() || id.isEmpty()) continue
            result.add(BackupCorrection(query, id, name, o.optLong("timestamp", 0L).coerceAtLeast(0L)))
        }
        result
    }.getOrDefault(emptyList())

    // ----- Profils vocaux (métadonnées uniquement, sans signature ni audio) -----

    fun encodeVoiceProfiles(context: Context): String? = runCatching {
        val profiles = VoiceProfileStore.list(context).take(MAX_VOICE_PROFILES)
        val active = VoiceProfileStore.activeName(context)
        if (profiles.isEmpty() && active.isBlank()) return@runCatching null
        val arr = JSONArray()
        profiles.forEach { p ->
            arr.put(
                JSONObject()
                    .put("name", p.name)
                    .put("createdAt", p.createdAt)
                    .put("updatedAt", p.updatedAt)
                    .put("source", p.source)
            )
        }
        JSONObject()
            .put("version", 1)
            .put("active", active)
            .put("profiles", arr)
            .toString()
    }.getOrNull()

    /** Nom du profil vocal à réactiver si un profil du même nom existe déjà sur l'appareil. */
    fun decodeActiveVoiceName(text: String): String? = runCatching {
        JSONObject(text).optString("active", "").trim().takeIf { it.isNotEmpty() }
    }.getOrNull()
}
