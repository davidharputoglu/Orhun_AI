package com.harputoglu.orhun.util

import java.text.Normalizer
import java.util.Locale

/**
 * Moteur des scénarios « si [condition] alors [action] ».
 * Fonctions pures (sans Android), testées par ScenarioEngineTest.
 */
object ScenarioEngine {

    const val COND_TIME = "time"
    const val COND_DAY = "day"
    const val COND_BATTERY = "battery"
    const val COND_WIFI = "wifi"
    const val COND_INTERNET = "internet"
    const val COND_NOTIFICATION = "notification"
    const val COND_APP_OPEN = "app_open"
    const val COND_WAKE_WORD = "wake_word"

    const val ACT_NOTIFY = "notify"
    const val ACT_OPEN_APP = "open_app"
    const val ACT_SPEAK = "speak"
    const val ACT_THEME = "theme"
    const val ACT_INCOGNITO_ON = "incognito_on"
    const val ACT_INCOGNITO_OFF = "incognito_off"
    const val ACT_URL = "url"
    const val ACT_NOTE = "note"

    private val days: Map<String, Int> = mapOf(
        "lundi" to 1, "monday" to 1, "pazartesi" to 1,
        "mardi" to 2, "tuesday" to 2, "sali" to 2,
        "mercredi" to 3, "wednesday" to 3, "carsamba" to 3,
        "jeudi" to 4, "thursday" to 4, "persembe" to 4,
        "vendredi" to 5, "friday" to 5, "cuma" to 5,
        "samedi" to 6, "saturday" to 6, "cumartesi" to 6,
        "dimanche" to 7, "sunday" to 7, "pazar" to 7
    )

    private val truthy = setOf(
        "on", "true", "1", "oui", "yes", "evet", "acik", "connected", "connecte",
        "wifi", "aktif", "enable", "enabled", "var"
    )

    private val falsy = setOf(
        "off", "false", "0", "non", "no", "hayir", "kapali", "disconnected", "deconnecte",
        "desactive", "disabled", "yok"
    )

    private fun norm(value: String): String =
        Normalizer.normalize(value.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .replace('ı', 'i')
            .replace('ß', 's')
            .trim()

    private fun tokens(value: String): List<String> =
        value.split(',', ';').map { norm(it) }.filter { it.isNotEmpty() }

    /** Lit « 08:00 », « 8h30 », « 7h » … et retourne (heure, minute), ou null si invalide. */
    fun parseTime(raw: String): Pair<Int, Int>? {
        val t = norm(raw)
        val m = Regex("^(\\d{1,2})(?:[:h.](\\d{2}))?h?$").find(t) ?: return null
        val h = m.groupValues[1].toIntOrNull() ?: return null
        val mi = m.groupValues[2].takeIf { it.isNotEmpty() }?.toIntOrNull() ?: 0
        return if (h in 0..23 && mi in 0..59) h to mi else null
    }

    /** Une ou plusieurs heures séparées par des virgules ou des points-virgules. */
    fun matchesTime(value: String, hour: Int, minute: Int): Boolean =
        tokens(value).any { token ->
            val parsed = parseTime(token)
            parsed != null && parsed.first == hour && parsed.second == minute
        }

    /** Jours : noms FR/EN/TR, nombres 1 (lundi) à 7 (dimanche), weekday/semaine, weekend. */
    fun matchesDay(value: String, dayOfWeek: Int): Boolean {
        for (t in tokens(value)) {
            when {
                t == "weekday" || t == "semaine" || t == "hafta ici" -> if (dayOfWeek in 1..5) return true
                t == "weekend" || t == "hafta sonu" -> if (dayOfWeek in 6..7) return true
                t == "tous" || t == "everyday" || t == "her gun" || t == "all" -> return true
                else -> {
                    val num = t.toIntOrNull()
                    if (num != null) {
                        if (num == dayOfWeek) return true
                    } else if (days[t] == dayOfWeek) {
                        return true
                    }
                }
            }
        }
        return false
    }

    /**
     * Batterie : « <20 », « <=20 », « >80 », « >=50 », « =30 », « 30 »,
     * « charging » / « en charge » / « sarjda », « discharging » / « sur batterie ».
     * Plusieurs conditions séparées par des virgules : vrai si l'une est vraie.
     * Valeur vide : toujours vrai.
     */
    fun matchesBattery(value: String, level: Int, charging: Boolean): Boolean {
        if (norm(value).isEmpty()) return true
        for (t in tokens(value)) {
            when {
                t == "charging" || t == "en charge" || t == "charge" || t == "sarj" || t == "sarjda" || t == "brancharge" ->
                    if (charging) return true
                t == "discharging" || t == "decharge" || t == "sur batterie" || t == "pilde" || t == "batarya" ->
                    if (!charging) return true
                t.startsWith("<=") -> t.removePrefix("<=").toIntOrNull()?.let { if (level <= it) return true }
                t.startsWith(">=") -> t.removePrefix(">=").toIntOrNull()?.let { if (level >= it) return true }
                t.startsWith("<") -> t.removePrefix("<").toIntOrNull()?.let { if (level < it) return true }
                t.startsWith(">") -> t.removePrefix(">").toIntOrNull()?.let { if (level > it) return true }
                t.startsWith("=") -> t.removePrefix("=").toIntOrNull()?.let { if (level == it) return true }
                else -> t.toIntOrNull()?.let { if (level == it) return true }
            }
        }
        return false
    }

    /** Wi-Fi / internet : « on », « off », « connecté », « déconnecté », « açık », « kapalı ». Vide = vrai. */
    fun matchesWifi(value: String, connected: Boolean): Boolean {
        val v = norm(value)
        if (v.isEmpty()) return true
        if (v in truthy) return connected
        if (v in falsy) return !connected
        return tokens(value).any { t -> (t in truthy && connected) || (t in falsy && !connected) }
    }

    fun conditionLabel(type: String): String = when (type) {
        COND_TIME -> "heure"
        COND_DAY -> "jour"
        COND_BATTERY -> "batterie"
        COND_WIFI -> "Wi-Fi"
        COND_INTERNET -> "internet"
        COND_NOTIFICATION -> "notification"
        COND_APP_OPEN -> "application ouverte"
        COND_WAKE_WORD -> "mot d’activation"
        else -> type
    }

    fun actionLabel(type: String): String = when (type) {
        ACT_NOTIFY -> "notifier"
        ACT_OPEN_APP -> "ouvrir une application"
        ACT_SPEAK -> "lire à voix haute"
        ACT_THEME -> "changer le thème"
        ACT_INCOGNITO_ON -> "activer incognito"
        ACT_INCOGNITO_OFF -> "désactiver incognito"
        ACT_URL -> "ouvrir un lien"
        ACT_NOTE -> "prendre une note"
        else -> type
    }

    /** Phrase lisible : « Si heure : 08:00 alors notifier : Bonjour ». */
    fun describe(conditionType: String, conditionValue: String, actionType: String, actionValue: String): String {
        val c = conditionLabel(conditionType)
        val a = actionLabel(actionType)
        val cv = conditionValue.trim()
        val av = actionValue.trim()
        val left = if (cv.isEmpty()) c else "$c : $cv"
        val right = if (av.isEmpty()) a else "$a : $av"
        return "Si $left alors $right"
    }
}
