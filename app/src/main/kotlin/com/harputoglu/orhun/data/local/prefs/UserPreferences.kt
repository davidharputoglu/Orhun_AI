package com.harputoglu.orhun.data.local.prefs

import android.content.Context
import android.content.SharedPreferences
import com.harputoglu.orhun.util.IncognitoWriteGate
import com.harputoglu.orhun.util.VolumePanelMath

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

    /**
     * Certains réglages sont propres à chaque profil utilisateur : pour le profil principal
     * (identifiant 1), la clé reste inchangée ; pour les autres profils, un suffixe est ajouté.
     */
    private fun scopedKey(key: String): String {
        if (key !in PROFILE_SCOPED_KEYS) return key
        val pid = prefs.getLong(KEY_ACTIVE_PROFILE_ID, 1L)
        return if (pid <= 1L) key else "${key}_p$pid"
    }

    private fun getBoolean(key: String, default: Boolean): Boolean =
        prefs.getBoolean(scopedKey(key), default)

    private fun getString(key: String, default: String?): String? =
        prefs.getString(scopedKey(key), default)

    private fun getInt(key: String, default: Int): Int =
        prefs.getInt(scopedKey(key), default)

    private fun getLong(key: String, default: Long): Long =
        prefs.getLong(scopedKey(key), default)

    private fun getFloat(key: String, default: Float): Float =
        prefs.getFloat(scopedKey(key), default)

    private fun putBoolean(key: String, value: Boolean) {
        if (!canWrite(key)) return
        prefs.edit().putBoolean(scopedKey(key), value).apply()
    }

    private fun putString(key: String, value: String?) {
        if (!canWrite(key)) return
        prefs.edit().putString(scopedKey(key), value).apply()
    }

    private fun putInt(key: String, value: Int) {
        if (!canWrite(key)) return
        prefs.edit().putInt(scopedKey(key), value).apply()
    }

    private fun putLong(key: String, value: Long) {
        if (!canWrite(key)) return
        prefs.edit().putLong(scopedKey(key), value).apply()
    }

    private fun putFloat(key: String, value: Float) {
        if (!canWrite(key)) return
        prefs.edit().putFloat(scopedKey(key), value).apply()
    }

    companion object {
        const val THEME_SYSTEM = "system"
        const val THEME_LIGHT = "light"
        const val THEME_DARK = "dark"

        const val INTERNET_OFFLINE = "offline"
        const val INTERNET_ON_DEMAND = "on_demand"
        const val INTERNET_ALWAYS = "always"
        const val INTERNET_ASK = "ask"

        const val ROBOT_MIN_DP = 36
        const val ROBOT_MAX_DP = 160

        const val ROBOT_TINY = "tiny"
        const val ROBOT_SMALL = "small"
        const val ROBOT_MEDIUM = "medium"
        const val ROBOT_LARGE = "large"

        /** Taille en dp d'une taille prédéfinie. */
        fun presetRobotSizeDp(size: String): Int = when (size) {
            ROBOT_TINY -> 48
            ROBOT_SMALL -> 80
            ROBOT_LARGE -> 160
            else -> 120
        }

        /** Taille libre si elle est valide (36..160 dp), sinon la taille prédéfinie. */
        fun effectiveRobotSizeDp(size: String, customDp: Int): Int =
            if (customDp in ROBOT_MIN_DP..ROBOT_MAX_DP) customDp else presetRobotSizeDp(size)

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
        private const val KEY_ROBOT_SIZE_DP = "robot_size_dp"
        private const val KEY_ROBOT_OPACITY = "robot_opacity"
        private const val KEY_ROBOT_IMAGE = "robot_image_path"
        private const val KEY_ROBOT_SNAP = "robot_snap_edge"
        private const val KEY_ORHUN_VOLUME_PANEL = "orhun_volume_panel_enabled"
        private const val KEY_ORHUN_VOLUME_KEYS = "orhun_volume_panel_keys"
        private const val KEY_ORHUN_VOLUME_TIMEOUT = "orhun_volume_panel_timeout"
        private const val KEY_ORHUN_VOLUME_POSITION = "orhun_volume_panel_position"
        private const val KEY_ORHUN_VOLUME_SCALE = "orhun_volume_panel_scale"
        private const val KEY_ORHUN_VOLUME_STEP = "orhun_volume_panel_step"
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
        private const val KEY_TTS_VOICE = "tts_voice_key"
        private const val KEY_ACTIVE_MODEL_ID = "active_model_id"
        private const val KEY_ACTIVE_MODEL_MANUAL = "active_model_manual"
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
        private const val KEY_AI_APPELLATIONS = "ai_appellations"
        private const val KEY_AI_TEMPERATURE = "ai_temperature"
        private const val KEY_AI_MAX_TOKENS = "ai_max_tokens"
        private const val KEY_SCREEN_BRIGHTNESS = "screen_brightness"
        private const val KEY_INTERNET_DATA_LIMIT = "internet_data_limit_mb"
        private const val KEY_INTERNET_DATA_USED = "internet_data_used_bytes"
        private const val KEY_INTERNET_DATA_DATE = "internet_data_date"
        private const val KEY_WRITER_CUSTOM_STYLE = "writer_custom_style"
        private const val KEY_ACTIVE_STYLE_PROFILE = "active_style_profile"
        private const val KEY_WAKE_SENSITIVITY = "wake_sensitivity"
        private const val KEY_WAKE_WHISPER = "wake_whisper_mode"
        private const val KEY_WAKE_HAPTIC = "wake_haptic"
        private const val KEY_WAKE_HISTORY = "wake_history"
        private const val KEY_NOTE_PAGE_SOUND = "note_page_sound"
        private const val KEY_AUTO_UPDATE = "auto_update_enabled"
        private const val KEY_UPDATE_LAST_CHECK = "update_last_check"
        private const val KEY_UPDATE_LAST_VERSION = "update_last_version"
        private const val KEY_UPDATE_LAST_STATUS = "update_last_status"
        private const val KEY_UPDATE_DOWNLOADED_VERSION = "update_downloaded_version"

        /** Clés dont la valeur est propre à chaque profil utilisateur. */
        private val PROFILE_SCOPED_KEYS = setOf(
            KEY_PREFERRED_MESSAGE_APP,
            KEY_INTERNET_MODE,
            KEY_INTERNET_CONSENT,
            KEY_CONFIRM_BEFORE_ACTION,
            KEY_CONTACT_LEARNING,
            KEY_STYLE_LEARNING,
            KEY_TRANSLATE_LANG,
            KEY_NOTIFY_INTERNET,
            KEY_NOTIFY_APP_CONTROL,
            KEY_AI_APPELLATIONS,
            KEY_AI_TEMPERATURE,
            KEY_AI_MAX_TOKENS,
            KEY_WRITER_CUSTOM_STYLE,
            KEY_ACTIVE_STYLE_PROFILE,
            KEY_WAKE_SENSITIVITY,
            KEY_WAKE_WHISPER,
            KEY_WAKE_HAPTIC,
            KEY_WAKE_HISTORY
        )

        /** Calcule la clé effective d'un réglage pour un identifiant de profil donné (fonction pure). */
        fun scopedKeyFor(key: String, profileId: Long): String =
            if (key in PROFILE_SCOPED_KEYS && profileId > 1L) "${key}_p$profileId" else key
    }

    var onboardingDone: Boolean
        get() = getBoolean(KEY_ONBOARDING_DONE, false)
        set(value) = putBoolean(KEY_ONBOARDING_DONE, value)

    var aiName: String
        get() = getString(KEY_AI_NAME, null)?.takeIf { it.isNotBlank() } ?: "Orhun"
        set(value) = putString(KEY_AI_NAME, value.trim().take(24))

    /** Appellations multiples de l'IA, séparées par des virgules ou des points-virgules. */
    var aiAppellations: String
        get() = getString(KEY_AI_APPELLATIONS, "") ?: ""
        set(value) = putString(KEY_AI_APPELLATIONS, value.trim().take(200))

    var aiPersonality: String
        get() = getString(KEY_AI_PERSONALITY, PERSONALITY_FRIEND) ?: PERSONALITY_FRIEND
        set(value) = putString(KEY_AI_PERSONALITY, value)

    /** Température du modèle local (0 = très déterministe, 2 = très créatif). */
    var aiTemperature: Float
        get() = getFloat(KEY_AI_TEMPERATURE, 0.7f).coerceIn(0f, 2f)
        set(value) = putFloat(KEY_AI_TEMPERATURE, value.coerceIn(0f, 2f))

    /** Nombre maximal de tokens générés par réponse (64 à 2048). */
    var aiMaxTokens: Int
        get() = getInt(KEY_AI_MAX_TOKENS, 256).coerceIn(64, 2048)
        set(value) = putInt(KEY_AI_MAX_TOKENS, value.coerceIn(64, 2048))

    var uiLanguage: String
        get() = getString(KEY_UI_LANGUAGE, "fr") ?: "fr"
        set(value) = putString(KEY_UI_LANGUAGE, value)

    var appTheme: String
        get() = getString(KEY_APP_THEME, THEME_SYSTEM) ?: THEME_SYSTEM
        set(value) = putString(KEY_APP_THEME, value)

    /** Luminosité des écrans de l'application (0,3 à 1,0 ; 1,0 = luminosité système). */
    var screenBrightness: Float
        get() = getFloat(KEY_SCREEN_BRIGHTNESS, 1f).coerceIn(0.3f, 1f)
        set(value) = putFloat(KEY_SCREEN_BRIGHTNESS, value.coerceIn(0.3f, 1f))

    var internetMode: String
        get() = getString(KEY_INTERNET_MODE, INTERNET_OFFLINE) ?: INTERNET_OFFLINE
        set(value) = putString(KEY_INTERNET_MODE, value)

    /** Limite de données internet par jour en Mo (0 = illimitée). */
    var internetDataLimitMb: Int
        get() = getInt(KEY_INTERNET_DATA_LIMIT, 0).coerceIn(0, 100000)
        set(value) = putInt(KEY_INTERNET_DATA_LIMIT, value.coerceIn(0, 100000))

    var internetDataUsedBytes: Long
        get() = getLong(KEY_INTERNET_DATA_USED, 0L).coerceAtLeast(0L)
        set(value) = putLong(KEY_INTERNET_DATA_USED, value.coerceAtLeast(0L))

    var internetDataDate: String
        get() = getString(KEY_INTERNET_DATA_DATE, "") ?: ""
        set(value) = putString(KEY_INTERNET_DATA_DATE, value)

    var robotSize: String
        get() = getString(KEY_ROBOT_SIZE, ROBOT_MEDIUM) ?: ROBOT_MEDIUM
        set(value) = putString(KEY_ROBOT_SIZE, value)

    /** Taille libre du robot en dp (0 = utiliser la taille prédéfinie). */
    var robotSizeDp: Int
        get() = getInt(KEY_ROBOT_SIZE_DP, 0)
            .let { if (it in ROBOT_MIN_DP..ROBOT_MAX_DP) it else 0 }
        set(value) = putInt(
            KEY_ROBOT_SIZE_DP,
            if (value == 0) 0 else value.coerceIn(ROBOT_MIN_DP, ROBOT_MAX_DP)
        )

    var robotOpacity: Float
        get() = getFloat(KEY_ROBOT_OPACITY, 1f).coerceIn(0.5f, 1f)
        set(value) = putFloat(KEY_ROBOT_OPACITY, value.coerceIn(0.5f, 1f))

    var robotImagePath: String?
        get() = getString(KEY_ROBOT_IMAGE, null)
        set(value) = putString(KEY_ROBOT_IMAGE, value)

    var robotSnapToEdge: Boolean
        get() = getBoolean(KEY_ROBOT_SNAP, true)
        set(value) = putBoolean(KEY_ROBOT_SNAP, value)

    /** Panneau de volume Orhun : désactivé, Orhun laisse le panneau de volume du téléphone. */
    var orhunVolumePanelEnabled: Boolean
        get() = getBoolean(KEY_ORHUN_VOLUME_PANEL, true)
        set(value) = putBoolean(KEY_ORHUN_VOLUME_PANEL, value)

    /** Les boutons physiques de volume ouvrent le panneau Orhun (service d'accessibilité requis). */
    var orhunVolumePanelCaptureKeys: Boolean
        get() = getBoolean(KEY_ORHUN_VOLUME_KEYS, false)
        set(value) = putBoolean(KEY_ORHUN_VOLUME_KEYS, value)

    /** Durée avant fermeture automatique du panneau Orhun, en secondes (2 à 15). */
    var orhunVolumePanelTimeoutSec: Int
        get() = VolumePanelMath.clampTimeout(getInt(KEY_ORHUN_VOLUME_TIMEOUT, VolumePanelMath.TIMEOUT_DEFAULT_SEC))
        set(value) = putInt(KEY_ORHUN_VOLUME_TIMEOUT, VolumePanelMath.clampTimeout(value))

    /** Position du panneau Orhun : « bottom » (bas) ou « top » (haut). */
    var orhunVolumePanelPosition: String
        get() = VolumePanelMath.normalizePosition(getString(KEY_ORHUN_VOLUME_POSITION, VolumePanelMath.POSITION_BOTTOM))
        set(value) = putString(KEY_ORHUN_VOLUME_POSITION, VolumePanelMath.normalizePosition(value))

    /** Taille du panneau Orhun, en pourcentage (80 à 130). */
    var orhunVolumePanelScale: Int
        get() = VolumePanelMath.clampScale(getInt(KEY_ORHUN_VOLUME_SCALE, VolumePanelMath.SCALE_DEFAULT))
        set(value) = putInt(KEY_ORHUN_VOLUME_SCALE, VolumePanelMath.clampScale(value))

    /** Pas des boutons + et − du panneau Orhun (1 à 3 crans). */
    var orhunVolumePanelStep: Int
        get() = VolumePanelMath.clampStep(getInt(KEY_ORHUN_VOLUME_STEP, VolumePanelMath.STEP_DEFAULT))
        set(value) = putInt(KEY_ORHUN_VOLUME_STEP, VolumePanelMath.clampStep(value))

    var robotX: Int
        get() = getInt(KEY_ROBOT_X, -1)
        set(value) = putInt(KEY_ROBOT_X, value)

    var robotY: Int
        get() = getInt(KEY_ROBOT_Y, -1)
        set(value) = putInt(KEY_ROBOT_Y, value)

    var preferredMessageApp: String
        get() = getString(KEY_PREFERRED_MESSAGE_APP, APP_SMS) ?: APP_SMS
        set(value) = putString(KEY_PREFERRED_MESSAGE_APP, value)

    var confirmBeforeAction: Boolean
        get() = getBoolean(KEY_CONFIRM_BEFORE_ACTION, true)
        set(value) = putBoolean(KEY_CONFIRM_BEFORE_ACTION, value)

    var contactLearningEnabled: Boolean
        get() = getBoolean(KEY_CONTACT_LEARNING, true)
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
        get() = getBoolean(KEY_SYNC_ENABLED, false)
        set(value) = putBoolean(KEY_SYNC_ENABLED, value)

    /** Lire les réponses de l'assistant à voix haute (synthèse vocale Android). */
    var speakReplies: Boolean
        get() = getBoolean(KEY_SPEAK_REPLIES, false)
        set(value) = putBoolean(KEY_SPEAK_REPLIES, value)

    var voiceRate: Float
        get() = getFloat(KEY_VOICE_RATE, 1f).coerceIn(0.5f, 2f)
        set(value) = putFloat(KEY_VOICE_RATE, value.coerceIn(0.5f, 2f))

    var voicePitch: Float
        get() = getFloat(KEY_VOICE_PITCH, 1f).coerceIn(0.5f, 2f)
        set(value) = putFloat(KEY_VOICE_PITCH, value.coerceIn(0.5f, 2f))

    /** Voix de synthèse hors ligne choisie (paquet du moteur | nom de la voix). Vide = automatique. */
    var ttsVoiceKey: String
        get() = getString(KEY_TTS_VOICE, "") ?: ""
        set(value) = putString(KEY_TTS_VOICE, value.trim().take(300))

    /** Identifiant du modèle d’IA actif parmi les modèles installés. */
    var activeModelId: String
        get() = getString(KEY_ACTIVE_MODEL_ID, "") ?: ""
        set(value) = putString(KEY_ACTIVE_MODEL_ID, value.trim().take(200))

    /** Vrai si l'utilisateur a choisi explicitement le modèle actif (pas de choix automatique). */
    var activeModelManual: Boolean
        get() = getBoolean(KEY_ACTIVE_MODEL_MANUAL, false)
        set(value) = putBoolean(KEY_ACTIVE_MODEL_MANUAL, value)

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
        get() = getInt(KEY_INCOGNITO_AUTO_CLOSE_MIN, 5).coerceIn(0, 120)
        set(value) = putInt(KEY_INCOGNITO_AUTO_CLOSE_MIN, value.coerceIn(0, 120))

    var wakeWordEnabled: Boolean
        get() = getBoolean(KEY_WAKE_WORD_ENABLED, false)
        set(value) = putBoolean(KEY_WAKE_WORD_ENABLED, value)

    /** Mot d'activation personnalisé (séparé par des virgules pour les variantes). */
    var wakeWord: String
        get() = getString(KEY_WAKE_WORD, "") ?: ""
        set(value) = putString(KEY_WAKE_WORD, value.trim().take(60))

    /** Sensibilité de détection du mot d'activation (0 = stricte, 1 = très permissive). */
    var wakeSensitivity: Float
        get() = getFloat(KEY_WAKE_SENSITIVITY, 0.5f).coerceIn(0f, 1f)
        set(value) = putFloat(KEY_WAKE_SENSITIVITY, value.coerceIn(0f, 1f))

    /** Mode chuchotement : augmente le gain du micro pour capter une voix faible. */
    var wakeWhisperMode: Boolean
        get() = getBoolean(KEY_WAKE_WHISPER, false)
        set(value) = putBoolean(KEY_WAKE_WHISPER, value)

    /** Retour haptique quand le mot d'activation est reconnu. */
    var wakeHaptic: Boolean
        get() = getBoolean(KEY_WAKE_HAPTIC, true)
        set(value) = putBoolean(KEY_WAKE_HAPTIC, value)

    /** Dernières activations du mot d'activation, une par ligne (horodatage et texte reconnu). */
    var wakeHistory: String
        get() = getString(KEY_WAKE_HISTORY, "") ?: ""
        set(value) = putString(KEY_WAKE_HISTORY, value.take(4000))

    /** Apprentissage du style d'écriture : uniquement avec consentement explicite. */
    var styleLearningEnabled: Boolean
        get() = getBoolean(KEY_STYLE_LEARNING, false)
        set(value) = putBoolean(KEY_STYLE_LEARNING, value)

    /** Nom du profil stylistique actif (parmi ceux du profil utilisateur). */
    var activeStyleProfile: String
        get() = getString(KEY_ACTIVE_STYLE_PROFILE, StyleStoreNames.DEFAULT) ?: StyleStoreNames.DEFAULT
        set(value) = putString(KEY_ACTIVE_STYLE_PROFILE, StyleStoreNames.sanitize(value))

    /** Consigne personnalisée pour le style de rédaction « Personnalisé ». */
    var writerCustomStyle: String
        get() = getString(KEY_WRITER_CUSTOM_STYLE, "") ?: ""
        set(value) = putString(KEY_WRITER_CUSTOM_STYLE, value.trim().take(500))

    var fontChoice: String
        get() = getString(KEY_FONT_CHOICE, FONT_SYSTEM) ?: FONT_SYSTEM
        set(value) = putString(KEY_FONT_CHOICE, value)

    /** Journal des actions (consultable et effaçable). */
    var actionLogEnabled: Boolean
        get() = getBoolean(KEY_ACTION_LOG_ENABLED, true)
        set(value) = putBoolean(KEY_ACTION_LOG_ENABLED, value)

    /** Consentement donné pour la première utilisation d'internet. */
    var internetConsent: Boolean
        get() = getBoolean(KEY_INTERNET_CONSENT, false)
        set(value) = putBoolean(KEY_INTERNET_CONSENT, value)

    var notifyInternet: Boolean
        get() = getBoolean(KEY_NOTIFY_INTERNET, true)
        set(value) = putBoolean(KEY_NOTIFY_INTERNET, value)

    var notifyAppControl: Boolean
        get() = getBoolean(KEY_NOTIFY_APP_CONTROL, true)
        set(value) = putBoolean(KEY_NOTIFY_APP_CONTROL, value)

    /** Export automatique planifié (tous les X jours, 0 = désactivé). */
    var scheduledExportDays: Int
        get() = getInt(KEY_SCHEDULED_EXPORT, 0).coerceIn(0, 90)
        set(value) = putInt(KEY_SCHEDULED_EXPORT, value.coerceIn(0, 90))

    var translateLang: String
        get() = getString(KEY_TRANSLATE_LANG, "tr") ?: "tr"
        set(value) = putString(KEY_TRANSLATE_LANG, value)

    /** Mode une main : décale les commandes vers le bas sur les grands écrans. */
    var oneHandMode: Boolean
        get() = getBoolean(KEY_ONE_HAND, false)
        set(value) = putBoolean(KEY_ONE_HAND, value)

    /** Quitter le mode incognito demande un code PIN ou la biométrie. */
    var incognitoLock: Boolean
        get() = getBoolean(KEY_INCOGNITO_LOCK, false)
        set(value) = putBoolean(KEY_INCOGNITO_LOCK, value)

    /** Empreinte PBKDF2 du code de sortie incognito (vide = pas de code). */
    var incognitoPinHash: String
        get() = getString(KEY_INCOGNITO_PIN_HASH, "") ?: ""
        set(value) = putString(KEY_INCOGNITO_PIN_HASH, value)

    /** Police importée par l'utilisateur (.ttf/.otf copiée dans le dossier privé). */
    var customFontPath: String
        get() = getString(KEY_CUSTOM_FONT_PATH, "") ?: ""
        set(value) = putString(KEY_CUSTOM_FONT_PATH, value)

    var customFontName: String
        get() = getString(KEY_CUSTOM_FONT_NAME, "") ?: ""
        set(value) = putString(KEY_CUSTOM_FONT_NAME, value)

    /** Thème du clavier : system, light ou dark. */
    var keyboardTheme: String
        get() = getString(KEY_KEYBOARD_THEME, "system") ?: "system"
        set(value) = putString(KEY_KEYBOARD_THEME, value)

    /** Suivi du temps d'écran du profil Enfant (date AAAA-MM-JJ et minutes utilisées). */
    var childUsageDate: String
        get() = getString(KEY_CHILD_USAGE_DATE, "") ?: ""
        set(value) = putString(KEY_CHILD_USAGE_DATE, value)

    var childUsageMinutes: Int
        get() = getInt(KEY_CHILD_USAGE_MIN, 0)
        set(value) = putInt(KEY_CHILD_USAGE_MIN, value)

    /** Consentement pour la localisation (condition de scénario « lieu »). */
    var locationConsent: Boolean
        get() = getBoolean(KEY_LOCATION_CONSENT, false)
        set(value) = putBoolean(KEY_LOCATION_CONSENT, value)

    /** Traduire les notifications étrangères dans l'écran Notifications. */
    var notifTranslateEnabled: Boolean
        get() = getBoolean(KEY_NOTIF_TRANSLATE, false)
        set(value) = putBoolean(KEY_NOTIF_TRANSLATE, value)

    /** Avatar intégré du profil d'IA actif (identifiant du catalogue). */
    var aiAvatar: String
        get() = getString(KEY_AI_AVATAR, "robot_default") ?: "robot_default"
        set(value) = putString(KEY_AI_AVATAR, value)

    /** Son de tourne-page personnalisé : nom du fichier dans le dossier privé des sons de notes (vide = son d'origine). */
    var notePageSound: String
        get() = getString(KEY_NOTE_PAGE_SOUND, "") ?: ""
        set(value) = putString(KEY_NOTE_PAGE_SOUND, value)

    /** Mise à jour automatique depuis GitHub (désactivée par défaut ; vaut consentement internet). */
    var autoUpdateEnabled: Boolean
        get() = getBoolean(KEY_AUTO_UPDATE, false)
        set(value) = putBoolean(KEY_AUTO_UPDATE, value)

    /** Date de la dernière vérification de mise à jour (millisecondes). */
    var updateLastCheckAt: Long
        get() = getLong(KEY_UPDATE_LAST_CHECK, 0L)
        set(value) = putLong(KEY_UPDATE_LAST_CHECK, value)

    /** Dernière version vue sur GitHub (ou version installée si à jour). */
    var updateLastVersion: String
        get() = getString(KEY_UPDATE_LAST_VERSION, "") ?: ""
        set(value) = putString(KEY_UPDATE_LAST_VERSION, value)

    /** Dernier résultat de mise à jour (code affiché dans les paramètres). */
    var updateLastStatus: String
        get() = getString(KEY_UPDATE_LAST_STATUS, "") ?: ""
        set(value) = putString(KEY_UPDATE_LAST_STATUS, value)

    /** Version de l'APK de mise à jour déjà présent dans le cache. */
    var updateDownloadedVersion: String
        get() = getString(KEY_UPDATE_DOWNLOADED_VERSION, "") ?: ""
        set(value) = putString(KEY_UPDATE_DOWNLOADED_VERSION, value)
}

/** Noms des profils stylistiques : utilitaires purs partagés entre préférences et stockage. */
object StyleStoreNames {
    const val DEFAULT = "default"

    /** Nettoie un nom de profil stylistique (lettres, chiffres, tiret, underscore ; 20 caractères max). */
    fun sanitize(raw: String): String {
        val cleaned = raw.trim().lowercase()
            .replace(Regex("[^a-z0-9_-]+"), "_")
            .trim('_')
            .take(20)
        return cleaned.ifBlank { DEFAULT }
    }
}
