package com.harputoglu.orhun.util

import java.text.Normalizer
import java.util.Locale
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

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
    const val COND_LOCATION = "location"
    const val COND_CALENDAR = "calendar"
    const val COND_AI_NAME = "ai_name"
    const val COND_WEEKLY = "weekly"

    const val ACT_NOTIFY = "notify"
    const val ACT_OPEN_APP = "open_app"
    const val ACT_SPEAK = "speak"
    const val ACT_THEME = "theme"
    const val ACT_INCOGNITO_ON = "incognito_on"
    const val ACT_INCOGNITO_OFF = "incognito_off"
    const val ACT_URL = "url"
    const val ACT_NOTE = "note"
    const val ACT_SMS = "sms"
    const val ACT_CALL = "call"
    const val ACT_CLIPBOARD = "clipboard"
    const val ACT_TRANSLATE = "translate"
    const val ACT_READ_ALOUD = "read_aloud"
    const val ACT_WIFI_PANEL = "wifi"
    const val ACT_BLUETOOTH_PANEL = "bluetooth"
    const val ACT_AIRPLANE_PANEL = "airplane"
    const val ACT_INTERNET_ON = "internet_on"
    const val ACT_INTERNET_OFF = "internet_off"
    const val ACT_FILE = "file"
    const val ACT_CONTROL_APP = "control_app"
    const val ACT_AI = "ai"
    const val ACT_WRITE_DOC = "write_doc"
    const val ACT_FILL_FORM = "fill_form"
    const val ACT_SCREENSHOT = "screenshot"
    const val ACT_MUSIC = "music"
    const val ACT_PODCAST = "podcast"
    const val ACT_EMAIL = "email"
    const val ACT_EXPORT = "export"
    const val ACT_LANGUAGE = "language"
    const val ACT_MESSAGE = "message"

    /** Destinataire et chemin de fichier pour l'action « envoyer un fichier ». */
    data class FileSpec(val target: String, val path: String)

    /** Application et action facultative (texte à cliquer) pour le contrôle d'application. */
    data class AppControlSpec(val app: String, val action: String = "")

    /** Chemin de modèle et réponses pour l'action « remplir un formulaire ». */
    data class FormSpec(val path: String, val answers: Map<String, String>)

    /** Destinataire, objet et corps pour l'action « envoyer un email ». */
    data class EmailSpec(val to: String, val subject: String = "", val body: String = "")

    /** Application, destinataire et texte pour l'action « envoyer un message ». */
    data class MessageSpec(val app: String, val target: String, val message: String)

    /** Lieu d'un scénario : nom lisible, coordonnées et rayon en kilomètres. */
    data class LocationSpec(val name: String, val latitude: Double, val longitude: Double, val radiusKm: Double)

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

    private val anyWords = setOf("any", "tous", "toutes", "all", "tumu", "hepsi", "n importe", "nimporte", "*")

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

    /**
     * Comme [matchesTime], mais accepte une alarme retardée : vrai si l'heure est
     * comprise entre un créneau et [toleranceMinutes] minutes après ce créneau.
     */
    fun matchesTimeNear(value: String, hour: Int, minute: Int, toleranceMinutes: Int = 15): Boolean {
        val now = hour * 60 + minute
        return tokens(value).any { token ->
            val parsed = parseTime(token) ?: return@any false
            (now - (parsed.first * 60 + parsed.second)) in 0..toleranceMinutes
        }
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
     * Lit un planning simple « jours|heures » (ex. « 1,2,3,4,5|07:00,08:00 »).
     * Les jours vont de 1 (lundi) à 7 (dimanche).
     */
    fun parseWeekly(value: String): Pair<Set<Int>, List<Pair<Int, Int>>> {
        val parts = value.split('|', limit = 2)
        if (parts.size < 2) return emptySet<Int>() to emptyList()
        val daySet = LinkedHashSet<Int>()
        for (t in tokens(parts[0])) {
            when {
                t == "weekday" || t == "semaine" || t == "hafta ici" -> daySet.addAll(listOf(1, 2, 3, 4, 5))
                t == "weekend" || t == "hafta sonu" -> daySet.addAll(listOf(6, 7))
                t == "tous" || t == "everyday" || t == "her gun" || t == "all" -> daySet.addAll(1..7)
                else -> {
                    val num = t.toIntOrNull()
                    if (num != null && num in 1..7) daySet.add(num)
                    else days[t]?.let { daySet.add(it) }
                }
            }
        }
        val timeList = tokens(parts[1])
            .mapNotNull { parseTime(it) }
            .distinct()
            .sortedWith(compareBy({ it.first }, { it.second }))
        return daySet to timeList
    }

    /** Formate des jours et des heures pour [COND_WEEKLY]. */
    fun formatWeekly(days: Set<Int>, times: List<String>): String {
        val d = days.filter { it in 1..7 }.distinct().sorted().joinToString(",")
        val t = times.mapNotNull { parseTime(it) }
            .distinct()
            .sortedWith(compareBy({ it.first }, { it.second }))
            .joinToString(",") { String.format(Locale.ROOT, "%02d:%02d", it.first, it.second) }
        return "$d|$t"
    }

    /** Vrai si le jour et l'heure correspondent au planning [value]. */
    fun matchesWeekly(value: String, dayOfWeek: Int, hour: Int, minute: Int): Boolean {
        val (daySet, timeList) = parseWeekly(value)
        return dayOfWeek in daySet && timeList.any { it.first == hour && it.second == minute }
    }

    /** Comme [matchesWeekly], avec une tolérance pour une alarme retardée par Android. */
    fun matchesWeeklyNear(
        value: String,
        dayOfWeek: Int,
        hour: Int,
        minute: Int,
        toleranceMinutes: Int = 15
    ): Boolean {
        val (daySet, timeList) = parseWeekly(value)
        if (dayOfWeek !in daySet) return false
        val now = hour * 60 + minute
        return timeList.any { (h, m) -> (now - (h * 60 + m)) in 0..toleranceMinutes }
    }

    private fun dayLabelFr(day: Int): String = when (day) {
        1 -> "lundi"
        2 -> "mardi"
        3 -> "mercredi"
        4 -> "jeudi"
        5 -> "vendredi"
        6 -> "samedi"
        7 -> "dimanche"
        else -> ""
    }

    fun describeWeekly(value: String): String {
        val (daySet, timeList) = parseWeekly(value)
        val dayText = when (daySet) {
            (1..7).toSet() -> "tous les jours"
            setOf(1, 2, 3, 4, 5) -> "du lundi au vendredi"
            setOf(6, 7) -> "le week-end"
            else -> daySet.sorted().joinToString(", ") { dayLabelFr(it) }
        }
        val timeText = timeList.joinToString(", ") {
            String.format(Locale.ROOT, "%02d:%02d", it.first, it.second)
        }
        return if (timeText.isEmpty()) dayText else "$dayText à $timeText"
    }

    /** Lit « application|destinataire|message » pour l'action « envoyer un message ». */
    fun parseMessageAction(value: String): MessageSpec? {
        val parts = value.split('|', limit = 3)
        val app = parts.getOrNull(0)?.trim()?.lowercase(Locale.ROOT).orEmpty()
        val target = parts.getOrNull(1)?.trim().orEmpty()
        val message = parts.getOrNull(2)?.trim().orEmpty()
        if (app.isEmpty() || target.isEmpty()) return null
        return MessageSpec(app, target, message)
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

    /**
     * Lit un lieu « nom|latitude|longitude|rayonKm ».
     * Le rayon est facultatif (1 km par défaut). La virgule décimale est acceptée.
     */
    fun parseLocation(value: String): LocationSpec? {
        val parts = value.split('|').map { it.trim() }
        if (parts.size < 3) return null
        val name = parts[0].ifEmpty { "lieu" }
        val lat = parts[1].replace(',', '.').toDoubleOrNull() ?: return null
        val lng = parts[2].replace(',', '.').toDoubleOrNull() ?: return null
        if (lat !in -90.0..90.0 || lng !in -180.0..180.0) return null
        val radius = parts.getOrNull(3)?.replace(',', '.')?.toDoubleOrNull() ?: 1.0
        if (radius <= 0.0) return null
        return LocationSpec(name, lat, lng, radius)
    }

    /** Distance à vol d'oiseau (formule de Haversine) en kilomètres. */
    fun distanceKm(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val earthRadius = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLng / 2).pow(2)
        return 2 * earthRadius * asin(sqrt(a.coerceIn(0.0, 1.0)))
    }

    /** Vrai si la position connue est dans le rayon du lieu décrit par [value]. */
    fun matchesLocation(value: String, latitude: Double?, longitude: Double?): Boolean {
        if (latitude == null || longitude == null) return false
        val spec = parseLocation(value) ?: return false
        return distanceKm(spec.latitude, spec.longitude, latitude, longitude) <= spec.radiusKm
    }

    /**
     * Agenda : vrai si un titre d'événement du jour contient le mot-clé [value]
     * (insensible à la casse et aux accents). Vide, « any », « tous »… : vrai dès
     * qu'il y a au moins un événement.
     */
    fun matchesCalendarEvent(value: String, eventTitles: List<String>): Boolean {
        if (eventTitles.isEmpty()) return false
        val wanted = norm(value)
        if (wanted.isEmpty() || wanted in anyWords) return true
        if (wanted.startsWith("any ") || wanted.startsWith("tous ")) return true
        return eventTitles.any { norm(it).contains(wanted) }
    }

    /** Vrai si [text] contient le nom [name] (insensible à la casse, aux accents et à la ponctuation). */
    fun matchesName(name: String, text: String): Boolean {
        val wanted = norm(name)
        if (wanted.isEmpty()) return false
        val haystack = norm(text).replace(Regex("[^a-z0-9\\s]"), " ").replace(Regex("\\s+"), " ").trim()
        if (haystack.isEmpty()) return false
        if (haystack == wanted || haystack.split(' ').contains(wanted)) return true
        return haystack.contains(wanted)
    }

    /** Lit « numéro|message » pour l'action SMS. Null si le numéro est vide. */
    fun parseSmsAction(value: String): Pair<String, String>? {
        val sep = value.indexOf('|')
        val number = (if (sep >= 0) value.substring(0, sep) else value).trim()
        if (number.isEmpty()) return null
        val message = (if (sep >= 0) value.substring(sep + 1) else "").trim()
        return number to message
    }

    /** Nettoie un numéro de téléphone pour l'action appel. Null si vide. */
    fun parseCallAction(value: String): String? = value.trim().takeIf { it.isNotEmpty() }

    /** Lit « numéro ou contact|chemin » pour l'action fichier. */
    fun parseFileAction(value: String): FileSpec? {
        val sep = value.indexOf('|')
        if (sep < 0) return null
        val target = value.substring(0, sep).trim()
        val path = value.substring(sep + 1).trim()
        if (target.isEmpty() || path.isEmpty()) return null
        return FileSpec(target, path)
    }

    /** Lit « application|action » ou « application » pour le contrôle d'application. */
    fun parseControlAppAction(value: String): AppControlSpec? {
        val sep = value.indexOf('|')
        val app = (if (sep >= 0) value.substring(0, sep) else value).trim()
        if (app.isEmpty()) return null
        val action = if (sep >= 0) value.substring(sep + 1).trim() else ""
        return AppControlSpec(app, action)
    }

    /** Lit « chemin|clé=valeur;clé2=valeur2 » pour le remplissage de formulaire. */
    fun parseFormAction(value: String): FormSpec? {
        val sep = value.indexOf('|')
        val path = (if (sep >= 0) value.substring(0, sep) else value).trim()
        if (path.isEmpty()) return null
        val rawAnswers = if (sep >= 0) value.substring(sep + 1) else ""
        val answers = LinkedHashMap<String, String>()
        rawAnswers.split(';', '\n').forEach { pair ->
            val eq = pair.indexOf('=')
            if (eq > 0) {
                val key = pair.substring(0, eq).trim()
                val v = pair.substring(eq + 1).trim()
                if (key.isNotEmpty()) answers[key] = v
            }
        }
        return FormSpec(path, answers)
    }

    /** Lit « destinataire|objet|corps » pour l'action email. */
    fun parseEmailAction(value: String): EmailSpec? {
        val parts = value.split('|', limit = 3)
        val to = parts.getOrNull(0)?.trim().orEmpty()
        if (to.isEmpty()) return null
        return EmailSpec(
            to = to,
            subject = parts.getOrNull(1)?.trim().orEmpty(),
            body = parts.getOrNull(2)?.trim().orEmpty()
        )
    }

    /** Valide un code de langue contre les langues intégrées et les packs disponibles. */
    fun parseLanguageAction(value: String): String? {
        val code = value.trim().lowercase(Locale.ROOT)
        if (code.isEmpty()) return null
        return code.takeIf { LanguagePacks.isKnownCode(it) }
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
        COND_LOCATION -> "lieu"
        COND_CALENDAR -> "événement du calendrier"
        COND_AI_NAME -> "nom de l’IA"
        COND_WEEKLY -> "jours et heures"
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
        ACT_SMS -> "envoyer un SMS"
        ACT_CALL -> "appeler"
        ACT_CLIPBOARD -> "copier dans le presse-papiers"
        ACT_TRANSLATE -> "traduire"
        ACT_READ_ALOUD -> "lire à voix haute (TTS)"
        ACT_WIFI_PANEL -> "réglages Wi-Fi"
        ACT_BLUETOOTH_PANEL -> "réglages Bluetooth"
        ACT_AIRPLANE_PANEL -> "réglages mode avion"
        ACT_INTERNET_ON -> "réglages internet (activer)"
        ACT_INTERNET_OFF -> "réglages internet (couper)"
        ACT_FILE -> "envoyer un fichier"
        ACT_CONTROL_APP -> "contrôler une application"
        ACT_AI -> "commande IA"
        ACT_WRITE_DOC -> "rédiger un document"
        ACT_FILL_FORM -> "remplir un formulaire"
        ACT_SCREENSHOT -> "capture d’écran"
        ACT_MUSIC -> "lancer une musique"
        ACT_PODCAST -> "lancer un podcast"
        ACT_EMAIL -> "envoyer un email"
        ACT_EXPORT -> "exporter les données"
        ACT_LANGUAGE -> "changer la langue"
        ACT_MESSAGE -> "envoyer un message"
        else -> type
    }

    /** Phrase lisible : « Si heure : 08:00 alors notifier : Bonjour ». */
    fun describe(conditionType: String, conditionValue: String, actionType: String, actionValue: String): String {
        val c = conditionLabel(conditionType)
        val a = actionLabel(actionType)
        val cv = conditionValue.trim()
        val av = actionValue.trim()
        val left = when {
            conditionType == COND_WEEKLY -> describeWeekly(conditionValue)
            cv.isEmpty() -> c
            else -> "$c : $cv"
        }
        val right = when {
            actionType == ACT_MESSAGE -> parseMessageAction(actionValue)?.let { spec ->
                val app = PreferredApps.label(spec.app)
                if (spec.message.isEmpty()) "$a : $app à ${spec.target}" else "$a : $app à ${spec.target} — ${spec.message}"
            } ?: a
            av.isEmpty() -> a
            else -> "$a : $av"
        }
        return "Si $left alors $right"
    }
}
