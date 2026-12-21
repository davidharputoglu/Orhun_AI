package com.harputoglu.orhun.data.local.prefs

import android.content.Context
import android.content.SharedPreferences
import com.harputoglu.orhun.util.IncognitoWriteGate

class UserPreferences(context: Context) {
    private val appContext: Context = context.applicationContext
    val prefs: SharedPreferences =
        appContext.getSharedPreferences("orhun_prefs", Context.MODE_PRIVATE)

    /**
     * En mode incognito, tous les réglages sont bloqués sauf les clés de pilotage
     * du mode lui-même (activation, dernière activité, sortie).
     */
    private fun canWrite(key: String): Boolean {
        if (key == KEY_INCOGNITO || key == KEY_INCOGNITO_LAST_ACTIVITY) return true
        if (prefs.getBoolean(KEY_INCOGNITO, false)) {
            IncognitoWriteGate.notifyBlocked(appContext)
            return false
        }
        return true
    }

    private fun putBoolean(key: String, value: Boolean) {
        if (!canWrite(key)) return
        prefs.edit().putBoolean(key, value).apply()
    }

    private fun putString(key: String, value: String?) {
        if (!canWrite(key)) return
        prefs.edit().putString(key, value).apply()
    }

    private fun putInt(key: String, value: Int) {
        if (!canWrite(key)) return
        prefs.edit().putInt(key, value).apply()
    }

    private fun putLong(key: String, value: Long) {
        if (!canWrite(key)) return
        prefs.edit().putLong(key, value).apply()
    }

    private fun putFloat(key: String, value: Float) {
        if (!canWrite(key)) return
        prefs.edit().putFloat(key, value).apply()
    }

    companion object {
        const val THEME_SYSTEM = "system"
        const val THEME_LIGHT = "light"
        const val THEME_DARK = "dark"

        const val INTERNET_OFFLINE = "offline"
        const val INTERNET_ON_DEMAND = "on_demand"
        const val INTERNET_ALWAYS = "always"
        const val INTERNET_ASK = "ask"

        const val ROBOT_SMALL = "small"
        const val ROBOT_MEDIUM = "medium"
        const val ROBOT_LARGE = "large"

        const val PERSONALITY_PRO = "pro"
        const val PERSONALITY_FRIEND = "friend"
        const val PERSONALITY_HUMOR = "humor"
        const val PERSONALITY_COACH = "coach"
        const val PERSONALITY_EXPERT = "expert"
        const val PERSONALITY_MINIMAL = "minimal"
        const val PERSONALITY_TEACHER = "teacher"
        const val PERSONALITY_EMPATHETIC = "empathetic"
        const val PERSONALITY_CREATIVE = "creative"

        val PERSONALITIES = listOf(
            PERSONALITY_FRIEND,
            PERSONALITY_PRO,
            PERSONALITY_HUMOR,
            PERSONALITY_COACH,
            PERSONALITY_EXPERT,
            PERSONALITY_MINIMAL,
            PERSONALITY_TEACHER,
            PERSONALITY_EMPATHETIC,
            PERSONALITY_CREATIVE
        )

        val LANGUAGES = listOf("fr", "en", "tr")

        const val APP_SMS = "sms"
        const val APP_WHATSAPP = "whatsapp"

        const val PERMISSION_ALLOW = "allow"
        const val PERMISSION_DENY = "deny"
        const val PERMISSION_ONCE = "once"
        const val PERMISSION_ASK = "ask"

        const val FONT_SYSTEM = "system"
        const val FONT_ORKHON = "orkhon"
        const val FONT_SERIF = "serif"
        const val FONT_MONOSPACE = "monospace"

        private const val KEY_ONBOARDING_DONE = "onboarding_done"
        private const val KEY_AI_NAME = "ai_name"
        private const val KEY_AI_PERSONALITY = "ai_personality"
        private const val KEY_UI_LANGUAGE = "ui_language"
        private const val KEY_APP_THEME = "app_theme"
        private const val KEY_INTERNET_MODE = "internet_mode"
        private const val KEY_ROBOT_SIZE = "robot_size"
        private const val KEY_ROBOT_OPACITY = "robot_opacity"
        private const val KEY_ROBOT_IMAGE = "robot_image_path"
        private const val KEY_ROBOT_SNAP = "robot_snap_edge"
        private const val KEY_ROBOT_X = "robot_x"
        private const val KEY_ROBOT_Y = "robot_y"
        private const val KEY_PREFERRED_MESSAGE_APP = "preferred_message_app"
        private const val KEY_CONFIRM_BEFORE_ACTION = "confirm_before_action"
        private const val KEY_CONTACT_LEARNING = "contact_learning"
        private const val KEY_SYNC_TOKEN = "sync_token"
        private const val KEY_SYNC_ENABLED = "sync_enabled"
        private const val KEY_SPEAK_REPLIES = "speak_replies"
        private const val KEY_VOICE_RATE = "voice_rate"
        private const val KEY_VOICE_PITCH = "voice_pitch"
        private const val KEY_ACTIVE_PROFILE_ID = "active_profile_id"
        private const val KEY_INCOGNITO = "incognito"
        private const val KEY_INCOGNITO_LAST_ACTIVITY = "incognito_last_activity"
        private const val KEY_INCOGNITO_AUTO_CLOSE_MIN = "incognito_auto_close_min"
        private const val KEY_WAKE_WORD_ENABLED = "wake_word_enabled"
        private const val KEY_WAKE_WORD = "wake_word"
        private const val KEY_STYLE_LEARNING = "style_learning"
        private const val KEY_FONT_CHOICE = "font_choice"
        private const val KEY_ACTION_LOG_ENABLED = "action_log_enabled"
        private const val KEY_INTERNET_CONSENT = "internet_consent"
        private const val KEY_NOTIFY_INTERNET = "notify_internet"
        private const val KEY_NOTIFY_APP_CONTROL = "notify_app_control"
        private const val KEY_SCHEDULED_EXPORT = "scheduled_export"
        private const val KEY_TRANSLATE_LANG = "translate_lang"
        private const val KEY_ONE_HAND = "one_hand"
        private const val KEY_INCOGNITO_LOCK = "incognito_lock"
        private const val KEY_INCOGNITO_PIN_HASH = "incognito_pin_hash"
        private const val KEY_CUSTOM_FONT_PATH = "custom_font_path"
        private const val KEY_CUSTOM_FONT_NAME = "custom_font_name"
        private const val KEY_KEYBOARD_THEME = "keyboard_theme"
        private const val KEY_CHILD_USAGE_DATE = "child_usage_date"
        private const val KEY_CHILD_USAGE_MIN = "child_usage_min"
        private const val KEY_LOCATION_CONSENT = "location_consent"
        private const val KEY_NOTIF_TRANSLATE = "notif_translate"
        private const val KEY_AI_AVATAR = "ai_avatar"
    }

    var onboardingDone: Boolean
        get() = prefs.getBoolean(KEY_ONBOARDING_DONE, false)
        set(value) = putBoolean(KEY_ONBOARDING_DONE, value)

    var aiName: String
        get() = prefs.getString(KEY_AI_NAME, null)?.takeIf { it.isNotBlank() } ?: "Orhun"
        set(value) = putString(KEY_AI_NAME, value.trim().take(24))

    var aiPersonality: String
        get() = prefs.getString(KEY_AI_PERSONALITY, PERSONALITY_FRIEND) ?: PERSONALITY_FRIEND
        set(value) = putString(KEY_AI_PERSONALITY, value)

    var uiLanguage: String
        get() = prefs.getString(KEY_UI_LANGUAGE, "fr") ?: "fr"
        set(value) = putString(KEY_UI_LANGUAGE, value)

    var appTheme: String
        get() = prefs.getString(KEY_APP_THEME, THEME_SYSTEM) ?: THEME_SYSTEM
        set(value) = putString(KEY_APP_THEME, value)

    var internetMode: String
        get() = prefs.getString(KEY_INTERNET_MODE, INTERNET_OFFLINE) ?: INTERNET_OFFLINE
        set(value) = putString(KEY_INTERNET_MODE, value)

    var robotSize: String
        get() = prefs.getString(KEY_ROBOT_SIZE, ROBOT_MEDIUM) ?: ROBOT_MEDIUM
        set(value) = putString(KEY_ROBOT_SIZE, value)

    var robotOpacity: Float
        get() = prefs.getFloat(KEY_ROBOT_OPACITY, 1f).coerceIn(0.5f, 1f)
        set(value) = putFloat(KEY_ROBOT_OPACITY, value.coerceIn(0.5f, 1f))

    var robotImagePath: String?
        get() = prefs.getString(KEY_ROBOT_IMAGE, null)
        set(value) = putString(KEY_ROBOT_IMAGE, value)

    var robotSnapToEdge: Boolean
        get() = prefs.getBoolean(KEY_ROBOT_SNAP, true)
        set(value) = putBoolean(KEY_ROBOT_SNAP, value)

    var robotX: Int
        get() = prefs.getInt(KEY_ROBOT_X, -1)
        set(value) = putInt(KEY_ROBOT_X, value)

    var robotY: Int
        get() = prefs.getInt(KEY_ROBOT_Y, -1)
        set(value) = putInt(KEY_ROBOT_Y, value)

    var preferredMessageApp: String
        get() = prefs.getString(KEY_PREFERRED_MESSAGE_APP, APP_SMS) ?: APP_SMS
        set(value) = putString(KEY_PREFERRED_MESSAGE_APP, value)

    var confirmBeforeAction: Boolean
        get() = prefs.getBoolean(KEY_CONFIRM_BEFORE_ACTION, true)
        set(value) = putBoolean(KEY_CONFIRM_BEFORE_ACTION, value)

    var contactLearningEnabled: Boolean
        get() = prefs.getBoolean(KEY_CONTACT_LEARNING, true)
        set(value) = putBoolean(KEY_CONTACT_LEARNING, value)

    /** Jeton partagé entre les appareils Orhun pour signer les commandes de synchronisation. */
    var syncToken: String
        get() {
            val existing = prefs.getString(KEY_SYNC_TOKEN, null)
            if (!existing.isNullOrBlank()) return existing
            val token = com.harputoglu.orhun.util.SyncProtocol.generateToken()
            if (!prefs.getBoolean(KEY_INCOGNITO, false)) prefs.edit().putString(KEY_SYNC_TOKEN, token).apply()
            return token
        }
        set(value) = putString(KEY_SYNC_TOKEN, value.trim().take(com.harputoglu.orhun.util.SyncProtocol.MAX_TOKEN_LENGTH))

    var syncEnabled: Boolean
        get() = prefs.getBoolean(KEY_SYNC_ENABLED, false)
        set(value) = putBoolean(KEY_SYNC_ENABLED, value)

    /** Lire les réponses de l'assistant à voix haute (synthèse vocale Android). */
    var speakReplies: Boolean
        get() = prefs.getBoolean(KEY_SPEAK_REPLIES, false)
        set(value) = putBoolean(KEY_SPEAK_REPLIES, value)

    var voiceRate: Float
        get() = prefs.getFloat(KEY_VOICE_RATE, 1f).coerceIn(0.5f, 2f)
        set(value) = putFloat(KEY_VOICE_RATE, value.coerceIn(0.5f, 2f))

    var voicePitch: Float
        get() = prefs.getFloat(KEY_VOICE_PITCH, 1f).coerceIn(0.5f, 2f)
        set(value) = putFloat(KEY_VOICE_PITCH, value.coerceIn(0.5f, 2f))

    /** Profil utilisateur actif (voir ProfileStore). */
    var activeProfileId: Long
        get() = prefs.getLong(KEY_ACTIVE_PROFILE_ID, 1L)
        set(value) = putLong(KEY_ACTIVE_PROFILE_ID, value)

    /** Mode incognito : pas d'historique, pas de journal, pas d'internet, pas de contrôle d'applications. */
    var incognito: Boolean
        get() = prefs.getBoolean(KEY_INCOGNITO, false)
        set(value) = prefs.edit().putBoolean(KEY_INCOGNITO, value).apply()

    var incognitoLastActivity: Long
        get() = prefs.getLong(KEY_INCOGNITO_LAST_ACTIVITY, 0L)
        set(value) = prefs.edit().putLong(KEY_INCOGNITO_LAST_ACTIVITY, value).apply()

    /** Fermeture automatique du mode incognito après inactivité (0 = jamais). */
    var incognitoAutoCloseMinutes: Int
        get() = prefs.getInt(KEY_INCOGNITO_AUTO_CLOSE_MIN, 5).coerceIn(0, 120)
        set(value) = putInt(KEY_INCOGNITO_AUTO_CLOSE_MIN, value.coerceIn(0, 120))

    var wakeWordEnabled: Boolean
        get() = prefs.getBoolean(KEY_WAKE_WORD_ENABLED, false)
        set(value) = putBoolean(KEY_WAKE_WORD_ENABLED, value)

    /** Mot d'activation personnalisé (séparé par des virgules pour les variantes). */
    var wakeWord: String
        get() = prefs.getString(KEY_WAKE_WORD, "") ?: ""
        set(value) = putString(KEY_WAKE_WORD, value.trim().take(60))

    /** Apprentissage du style d'écriture : uniquement avec consentement explicite. */
    var styleLearningEnabled: Boolean
        get() = prefs.getBoolean(KEY_STYLE_LEARNING, false)
        set(value) = putBoolean(KEY_STYLE_LEARNING, value)

    var fontChoice: String
        get() = prefs.getString(KEY_FONT_CHOICE, FONT_SYSTEM) ?: FONT_SYSTEM
        set(value) = putString(KEY_FONT_CHOICE, value)

    /** Journal des actions (consultable et effaçable). */
    var actionLogEnabled: Boolean
        get() = prefs.getBoolean(KEY_ACTION_LOG_ENABLED, true)
        set(value) = putBoolean(KEY_ACTION_LOG_ENABLED, value)

    /** Consentement donné pour la première utilisation d'internet. */
    var internetConsent: Boolean
        get() = prefs.getBoolean(KEY_INTERNET_CONSENT, false)
        set(value) = putBoolean(KEY_INTERNET_CONSENT, value)

    var notifyInternet: Boolean
        get() = prefs.getBoolean(KEY_NOTIFY_INTERNET, true)
        set(value) = putBoolean(KEY_NOTIFY_INTERNET, value)

    var notifyAppControl: Boolean
        get() = prefs.getBoolean(KEY_NOTIFY_APP_CONTROL, true)
        set(value) = putBoolean(KEY_NOTIFY_APP_CONTROL, value)

    /** Export automatique planifié (tous les X jours, 0 = désactivé). */
    var scheduledExportDays: Int
        get() = prefs.getInt(KEY_SCHEDULED_EXPORT, 0).coerceIn(0, 90)
        set(value) = putInt(KEY_SCHEDULED_EXPORT, value.coerceIn(0, 90))

    var translateLang: String
        get() = prefs.getString(KEY_TRANSLATE_LANG, "tr") ?: "tr"
        set(value) = putString(KEY_TRANSLATE_LANG, value)

    /** Mode une main : décale les commandes vers le bas sur les grands écrans. */
    var oneHandMode: Boolean
        get() = prefs.getBoolean(KEY_ONE_HAND, false)
        set(value) = putBoolean(KEY_ONE_HAND, value)

    /** Quitter le mode incognito demande un code PIN ou la biométrie. */
    var incognitoLock: Boolean
        get() = prefs.getBoolean(KEY_INCOGNITO_LOCK, false)
        set(value) = putBoolean(KEY_INCOGNITO_LOCK, value)

    /** Empreinte PBKDF2 du code de sortie incognito (vide = pas de code). */
    var incognitoPinHash: String
        get() = prefs.getString(KEY_INCOGNITO_PIN_HASH, "") ?: ""
        set(value) = putString(KEY_INCOGNITO_PIN_HASH, value)

    /** Police importée par l'utilisateur (.ttf/.otf copiée dans le dossier privé). */
    var customFontPath: String
        get() = prefs.getString(KEY_CUSTOM_FONT_PATH, "") ?: ""
        set(value) = putString(KEY_CUSTOM_FONT_PATH, value)

    var customFontName: String
        get() = prefs.getString(KEY_CUSTOM_FONT_NAME, "") ?: ""
        set(value) = putString(KEY_CUSTOM_FONT_NAME, value)

    /** Thème du clavier : system, light ou dark. */
    var keyboardTheme: String
        get() = prefs.getString(KEY_KEYBOARD_THEME, "system") ?: "system"
        set(value) = putString(KEY_KEYBOARD_THEME, value)

    /** Suivi du temps d'écran du profil Enfant (date AAAA-MM-JJ et minutes utilisées). */
    var childUsageDate: String
        get() = prefs.getString(KEY_CHILD_USAGE_DATE, "") ?: ""
        set(value) = putString(KEY_CHILD_USAGE_DATE, value)

    var childUsageMinutes: Int
        get() = prefs.getInt(KEY_CHILD_USAGE_MIN, 0)
        set(value) = putInt(KEY_CHILD_USAGE_MIN, value)

    /** Consentement pour la localisation (condition de scénario « lieu »). */
    var locationConsent: Boolean
        get() = prefs.getBoolean(KEY_LOCATION_CONSENT, false)
        set(value) = putBoolean(KEY_LOCATION_CONSENT, value)

    /** Traduire les notifications étrangères dans l'écran Notifications. */
    var notifTranslateEnabled: Boolean
        get() = prefs.getBoolean(KEY_NOTIF_TRANSLATE, false)
        set(value) = putBoolean(KEY_NOTIF_TRANSLATE, value)

    /** Avatar intégré du profil d'IA actif (identifiant du catalogue). */
    var aiAvatar: String
        get() = prefs.getString(KEY_AI_AVATAR, "robot_default") ?: "robot_default"
        set(value) = putString(KEY_AI_AVATAR, value)
}
