package com.harputoglu.orhun.util

import com.harputoglu.orhun.data.local.prefs.UserPreferences
import java.net.URLEncoder
import java.util.Locale

/**
 * Applications préférées par action (messages, appels, fichiers).
 * Les choix sont stockés dans les préférences du profil actif :
 * - messages : réutilise la clé existante `preferredMessageApp` (déjà isolée par profil) ;
 * - appels et fichiers : clés `preferred_call_app` / `preferred_file_app`, suffixées `_p<id>`
 *   pour les profils autres que le profil principal.
 *
 * Les URI de conversation sont des fonctions pures (testables sans Android).
 */
object PreferredApps {

    // Messages
    const val SMS = "sms"
    const val WHATSAPP = "whatsapp"
    const val TELEGRAM = "telegram"
    const val MESSENGER = "messenger"
    const val SIGNAL = "signal"
    const val INSTAGRAM = "instagram"

    // Appels
    const val PHONE = "phone"

    // Fichiers
    const val SYSTEM = "system"
    const val EMAIL = "email"

    val MESSAGE_APPS: List<String> = listOf(SMS, WHATSAPP, TELEGRAM, MESSENGER, SIGNAL, INSTAGRAM)
    val CALL_APPS: List<String> = listOf(PHONE, WHATSAPP, TELEGRAM, SIGNAL)
    val FILE_APPS: List<String> = listOf(SYSTEM, WHATSAPP, TELEGRAM, SIGNAL, EMAIL)

    private const val KEY_CALL_APP = "preferred_call_app"
    private const val KEY_FILE_APP = "preferred_file_app"

    fun label(app: String): String = when (app) {
        SMS -> "SMS"
        WHATSAPP -> "WhatsApp"
        TELEGRAM -> "Telegram"
        MESSENGER -> "Messenger"
        SIGNAL -> "Signal"
        INSTAGRAM -> "Instagram"
        PHONE -> "Téléphone"
        SYSTEM -> "Partage système"
        EMAIL -> "E-mail"
        else -> app
    }

    /** Paquet Android de l'application (null pour SMS, téléphone système, partage ou e-mail). */
    fun packageFor(app: String): String? = when (app) {
        WHATSAPP -> "com.whatsapp"
        TELEGRAM -> "org.telegram.messenger"
        MESSENGER -> "com.facebook.orca"
        SIGNAL -> "org.thoughtcrime.securesms"
        INSTAGRAM -> "com.instagram.android"
        else -> null
    }

    /** Clé de permission par application (les apps système gardent les clés historiques). */
    fun permissionKey(app: String): String = when (app) {
        SMS -> "sms"
        PHONE -> "call"
        else -> packageFor(app) ?: app
    }

    fun normalizeMessageApp(raw: String?, fallback: String = SMS): String {
        val value = raw?.trim()?.lowercase(Locale.ROOT).orEmpty()
        return if (value in MESSAGE_APPS) value else fallback.takeIf { it in MESSAGE_APPS } ?: SMS
    }

    fun normalizeCallApp(raw: String?, fallback: String = PHONE): String {
        val value = raw?.trim()?.lowercase(Locale.ROOT).orEmpty()
        return if (value in CALL_APPS) value else fallback.takeIf { it in CALL_APPS } ?: PHONE
    }

    fun normalizeFileApp(raw: String?, fallback: String = SYSTEM): String {
        val value = raw?.trim()?.lowercase(Locale.ROOT).orEmpty()
        return if (value in FILE_APPS) value else fallback.takeIf { it in FILE_APPS } ?: SYSTEM
    }

    /** Convertit un nom d'application (FR/EN/TR) en identifiant interne. */
    fun appFromWord(word: String, forCall: Boolean = false, forFile: Boolean = false): String? {
        val w = word.trim().lowercase(Locale.ROOT)
            .replace('é', 'e').replace('è', 'e').replace('ê', 'e')
        return when {
            w == "sms" || w == "texto" -> SMS
            w == "whatsapp" || w == "whats" || w == "wp" -> WHATSAPP
            w == "telegram" || w == "telegramme" || w == "tg" -> TELEGRAM
            w == "messenger" -> MESSENGER
            w == "signal" -> SIGNAL
            w == "instagram" || w == "insta" -> INSTAGRAM
            w == "phone" || w == "telephone" || w == "appel" || w == "call" -> if (forCall) PHONE else null
            w == "email" || w == "e-mail" || w == "mail" || w == "courriel" -> if (forFile) EMAIL else null
            w == "system" || w == "systeme" || w == "partage" || w == "share" -> if (forFile) SYSTEM else null
            else -> null
        }
    }

    /** Vrai si l'application choisie accepte l'ouverture d'une conversation par deep link. */
    fun supportsConversationDeepLink(app: String): Boolean =
        app != SYSTEM && app != PHONE && app != EMAIL

    /** Vrai si l'envoi automatique par accessibilité peut être tenté pour cette application. */
    fun supportsAutoSend(app: String): Boolean =
        app == WHATSAPP || app == TELEGRAM || app == MESSENGER || app == SIGNAL || app == INSTAGRAM

    private fun scopedKey(prefs: UserPreferences, base: String): String =
        if (prefs.activeProfileId > 1L) "${base}_p${prefs.activeProfileId}" else base

    fun messageApp(prefs: UserPreferences): String =
        normalizeMessageApp(runCatching { prefs.preferredMessageApp }.getOrNull())

    fun callApp(prefs: UserPreferences): String =
        normalizeCallApp(runCatching { prefs.prefs.getString(scopedKey(prefs, KEY_CALL_APP), null) }.getOrNull())

    fun fileApp(prefs: UserPreferences): String =
        normalizeFileApp(runCatching { prefs.prefs.getString(scopedKey(prefs, KEY_FILE_APP), null) }.getOrNull())

    fun setMessageApp(prefs: UserPreferences, app: String) {
        val safe = normalizeMessageApp(app)
        prefs.preferredMessageApp = safe
    }

    fun setCallApp(prefs: UserPreferences, app: String) {
        val safe = normalizeCallApp(app)
        if (prefs.incognito) return
        prefs.prefs.edit().putString(scopedKey(prefs, KEY_CALL_APP), safe).apply()
    }

    fun setFileApp(prefs: UserPreferences, app: String) {
        val safe = normalizeFileApp(app)
        if (prefs.incognito) return
        prefs.prefs.edit().putString(scopedKey(prefs, KEY_FILE_APP), safe).apply()
    }

    // ---------- URI pures ----------

    private fun encode(value: String): String = runCatching {
        URLEncoder.encode(value.trim(), "UTF-8").replace("+", "%20")
    }.getOrDefault(value.trim())

    private fun digitsOf(target: String): String = target.filter { it.isDigit() }

    private fun isPhoneLike(target: String): Boolean {
        val digits = digitsOf(target)
        return digits.length >= 4 && target.count { it.isDigit() || it in " +-()." } == target.length
    }

    /**
     * URI de conversation pour une application et une cible (numéro ou nom d'utilisateur).
     * Retourne null si l'application ne permet pas d'ouvrir la conversation avec cette cible.
     */
    fun conversationUri(app: String, target: String, message: String = ""): String? {
        val t = target.trim()
        if (t.isEmpty()) return null
        val digits = digitsOf(t)
        val text = if (message.isBlank()) "" else "?text=" + encode(message)
        return when (normalizeMessageApp(app, SMS)) {
            SMS -> "smsto:" + encode(t)
            WHATSAPP -> if (digits.isEmpty()) null else "https://wa.me/$digits$text"
            TELEGRAM -> when {
                digits.isNotEmpty() && isPhoneLike(t) -> "tg://resolve?phone=$digits" +
                    if (message.isBlank()) "" else "&text=" + encode(message)
                t.startsWith("@") || Regex("^[A-Za-z][A-Za-z0-9_]{3,}$").matches(t) ->
                    "https://t.me/${t.removePrefix("@")}"
                else -> null
            }
            MESSENGER -> if (digits.isNotEmpty() && isPhoneLike(t)) null
                else "https://m.me/${encode(t.removePrefix("@"))}"
            SIGNAL -> if (digits.isNotEmpty() && isPhoneLike(t)) "https://signal.me/#p/+$digits"
                else "https://signal.me/#p/${encode(t.removePrefix("@"))}"
            INSTAGRAM -> if (digits.isNotEmpty() && isPhoneLike(t)) null
                else "https://ig.me/m/${encode(t.removePrefix("@"))}"
            else -> null
        }
    }

    /** URI pour ouvrir un appel ou la conversation permettant d'appeler dans l'application. */
    fun callUri(app: String, target: String): String? {
        val t = target.trim()
        if (t.isEmpty()) return null
        val digits = digitsOf(t)
        return when (normalizeCallApp(app, PHONE)) {
            PHONE -> "tel:" + encode(t)
            WHATSAPP -> if (digits.isEmpty()) null else "https://wa.me/$digits"
            TELEGRAM -> if (digits.isEmpty()) null else "tg://resolve?phone=$digits"
            SIGNAL -> if (digits.isEmpty()) null else "https://signal.me/#p/+$digits"
            else -> null
        }
    }

    /** Nom lisible d'une application pour les messages de confirmation. */
    fun appLabel(app: String): String = if (app in MESSAGE_APPS + CALL_APPS + FILE_APPS) label(app) else label(normalizeMessageApp(app))
}
