package com.harputoglu.orhun.data.local.prefs

import android.content.Context
import android.content.SharedPreferences

class UserPreferences(context: Context) {
    val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("orhun_prefs", Context.MODE_PRIVATE)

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
    }

    var onboardingDone: Boolean
        get() = prefs.getBoolean(KEY_ONBOARDING_DONE, false)
        set(value) = prefs.edit().putBoolean(KEY_ONBOARDING_DONE, value).apply()

    var aiName: String
        get() = prefs.getString(KEY_AI_NAME, null)?.takeIf { it.isNotBlank() } ?: "Orhun"
        set(value) = prefs.edit().putString(KEY_AI_NAME, value.trim().take(24)).apply()

    var aiPersonality: String
        get() = prefs.getString(KEY_AI_PERSONALITY, PERSONALITY_FRIEND) ?: PERSONALITY_FRIEND
        set(value) = prefs.edit().putString(KEY_AI_PERSONALITY, value).apply()

    var uiLanguage: String
        get() = prefs.getString(KEY_UI_LANGUAGE, "fr") ?: "fr"
        set(value) = prefs.edit().putString(KEY_UI_LANGUAGE, value).apply()

    var appTheme: String
        get() = prefs.getString(KEY_APP_THEME, THEME_SYSTEM) ?: THEME_SYSTEM
        set(value) = prefs.edit().putString(KEY_APP_THEME, value).apply()

    var internetMode: String
        get() = prefs.getString(KEY_INTERNET_MODE, INTERNET_OFFLINE) ?: INTERNET_OFFLINE
        set(value) = prefs.edit().putString(KEY_INTERNET_MODE, value).apply()

    var robotSize: String
        get() = prefs.getString(KEY_ROBOT_SIZE, ROBOT_MEDIUM) ?: ROBOT_MEDIUM
        set(value) = prefs.edit().putString(KEY_ROBOT_SIZE, value).apply()

    var robotOpacity: Float
        get() = prefs.getFloat(KEY_ROBOT_OPACITY, 1f).coerceIn(0.5f, 1f)
        set(value) = prefs.edit().putFloat(KEY_ROBOT_OPACITY, value.coerceIn(0.5f, 1f)).apply()

    var robotImagePath: String?
        get() = prefs.getString(KEY_ROBOT_IMAGE, null)
        set(value) = prefs.edit().putString(KEY_ROBOT_IMAGE, value).apply()

    var robotSnapToEdge: Boolean
        get() = prefs.getBoolean(KEY_ROBOT_SNAP, true)
        set(value) = prefs.edit().putBoolean(KEY_ROBOT_SNAP, value).apply()

    var robotX: Int
        get() = prefs.getInt(KEY_ROBOT_X, -1)
        set(value) = prefs.edit().putInt(KEY_ROBOT_X, value).apply()

    var robotY: Int
        get() = prefs.getInt(KEY_ROBOT_Y, -1)
        set(value) = prefs.edit().putInt(KEY_ROBOT_Y, value).apply()

    var preferredMessageApp: String
        get() = prefs.getString(KEY_PREFERRED_MESSAGE_APP, APP_SMS) ?: APP_SMS
        set(value) = prefs.edit().putString(KEY_PREFERRED_MESSAGE_APP, value).apply()

    var confirmBeforeAction: Boolean
        get() = prefs.getBoolean(KEY_CONFIRM_BEFORE_ACTION, true)
        set(value) = prefs.edit().putBoolean(KEY_CONFIRM_BEFORE_ACTION, value).apply()

    var contactLearningEnabled: Boolean
        get() = prefs.getBoolean(KEY_CONTACT_LEARNING, true)
        set(value) = prefs.edit().putBoolean(KEY_CONTACT_LEARNING, value).apply()

    /** Jeton partagé entre les appareils Orhun pour signer les commandes de synchronisation. */
    var syncToken: String
        get() {
            val existing = prefs.getString(KEY_SYNC_TOKEN, null)
            if (!existing.isNullOrBlank()) return existing
            val token = com.harputoglu.orhun.util.SyncProtocol.generateToken()
            prefs.edit().putString(KEY_SYNC_TOKEN, token).apply()
            return token
        }
        set(value) = prefs.edit()
            .putString(KEY_SYNC_TOKEN, value.trim().take(com.harputoglu.orhun.util.SyncProtocol.MAX_TOKEN_LENGTH))
            .apply()

    var syncEnabled: Boolean
        get() = prefs.getBoolean(KEY_SYNC_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_SYNC_ENABLED, value).apply()

    /** Lire les réponses de l'assistant à voix haute (synthèse vocale Android). */
    var speakReplies: Boolean
        get() = prefs.getBoolean(KEY_SPEAK_REPLIES, false)
        set(value) = prefs.edit().putBoolean(KEY_SPEAK_REPLIES, value).apply()

    var voiceRate: Float
        get() = prefs.getFloat(KEY_VOICE_RATE, 1f).coerceIn(0.5f, 2f)
        set(value) = prefs.edit().putFloat(KEY_VOICE_RATE, value.coerceIn(0.5f, 2f)).apply()

    var voicePitch: Float
        get() = prefs.getFloat(KEY_VOICE_PITCH, 1f).coerceIn(0.5f, 2f)
        set(value) = prefs.edit().putFloat(KEY_VOICE_PITCH, value.coerceIn(0.5f, 2f)).apply()
}
