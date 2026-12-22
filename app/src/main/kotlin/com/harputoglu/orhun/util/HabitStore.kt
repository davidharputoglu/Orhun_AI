package com.harputoglu.orhun.util

import android.content.Context
import android.content.SharedPreferences
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import org.json.JSONObject
import java.text.Normalizer
import java.util.Locale

/**
 * Apprentissage léger et local des habitudes de l'utilisateur (opt-in).
 * Enregistre uniquement des compteurs par type de demande et par heure d'utilisation,
 * stockés dans les préférences privées de l'application. Aucune donnée ne part sur internet.
 * Aucune écriture en mode incognito ou en profil Enfant.
 */
object HabitStore {
    private const val PREFS = "orhun_habits"
    private const val KEY_ENABLED = "habits_enabled"
    private const val KEY_DATA = "habits_data"

    const val KIND_MESSAGE = "message"
    const val KIND_TRANSLATION = "traduction"
    const val KIND_NOTE = "note"
    const val KIND_DOCUMENT = "document"
    const val KIND_CALC = "calcul"
    const val KIND_WEATHER = "meteo"
    const val KIND_NEWS = "actualites"
    const val KIND_SEARCH = "recherche"
    const val KIND_APP = "application"
    const val KIND_OTHER = "autre"

    val KINDS = listOf(
        KIND_MESSAGE, KIND_TRANSLATION, KIND_NOTE, KIND_DOCUMENT, KIND_CALC,
        KIND_WEATHER, KIND_NEWS, KIND_SEARCH, KIND_APP, KIND_OTHER
    )

    private val keywords: List<Pair<String, List<String>>> = listOf(
        KIND_MESSAGE to listOf(
            "message", "sms", "whatsapp", "telegram", "signal", "messenger", "appelle", "appeler",
            "envoie", "envoi", "send", "call", "mesaj", "gonder", "ara"
        ),
        KIND_TRANSLATION to listOf(
            "traduis", "traduire", "traduction", "translate", "translation", "cevir", "ceviri"
        ),
        KIND_CALC to listOf(
            "calcule", "calcul", "calculatrice", "combien", "convertis", "conversion",
            "calculate", "plus", "moins", "multiplie", "divise", "pourcentage", "hesapla"
        ),
        KIND_NOTE to listOf("note", "notes", "bloc-notes", "not al", "bloc note"),
        KIND_DOCUMENT to listOf(
            "lettre", "document", "rapport", "redige", "rediger", "ecris", "ecrire", "email",
            "mail", "cv", "dissertation", "write", "draft", "mektup", "belge", "yaz"
        ),
        KIND_WEATHER to listOf("meteo", "weather", "temperature", "pluie", "hava durumu", "hava"),
        KIND_NEWS to listOf("actualite", "actualites", "news", "journal", "haber", "haberler"),
        KIND_SEARCH to listOf("recherche", "cherche", "trouve", "google", "wikipedia", "search", "ara", "bul"),
        KIND_APP to listOf(
            "ouvre", "ouvrir", "lance", "lancer", "youtube", "spotify", "volume", "pause", "joue",
            "open", "launch", "play", "ac", "oynat"
        )
    )

    private fun normalize(value: String): String =
        Normalizer.normalize(value.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .replace('ı', 'i')
            .replace('ß', 's')
            .trim()

    /** Classe une demande dans une catégorie d'habitude (fonction pure). */
    fun classify(text: String): String {
        val norm = normalize(text)
        if (norm.isEmpty()) return KIND_OTHER
        // "Calcule 2+2" avant les mots-clés génériques.
        if (Regex("\\d+\\s*[-+*/x×÷]\\s*\\d+").containsMatchIn(norm)) return KIND_CALC
        for ((kind, words) in keywords) {
            if (words.any { word -> Regex("(^|\\s)" + Regex.escape(word) + "(\\s|$|[,.!?])").containsMatchIn(norm) }) {
                return kind
            }
        }
        return KIND_OTHER
    }

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_ENABLED, false)

    fun setEnabled(context: Context, enabled: Boolean) {
        val app = context.applicationContext
        if (enabled) {
            val up = UserPreferences(app)
            if (up.incognito || ProfileStore.isChildRestricted(up)) return
        }
        prefs(app).edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    /** Enregistre une demande utilisateur si l'option est active et hors incognito/enfant. */
    fun recordRequest(
        context: Context,
        profileId: Long,
        text: String,
        timestamp: Long = System.currentTimeMillis()
    ) {
        val app = context.applicationContext
        if (!isEnabled(app)) return
        val up = UserPreferences(app)
        if (up.incognito || ProfileStore.isChildRestricted(up)) return
        runCatching {
            if (IncognitoWriteGate.blocks(app, up)) return
            val p = prefs(app)
            val updated = recordInData(
                p.getString(KEY_DATA, null) ?: "{}",
                profileId,
                classify(text),
                hourOf(timestamp)
            )
            p.edit().putString(KEY_DATA, updated).apply()
        }
    }

    fun clear(context: Context) {
        val app = context.applicationContext
        if (IncognitoWriteGate.isIncognito(app)) return
        prefs(app).edit().remove(KEY_DATA).apply()
    }

    // ---------- Fonctions pures (JSON et résumé) ----------

    fun hourOf(timestamp: Long): Int {
        val cal = java.util.Calendar.getInstance()
        cal.timeInMillis = timestamp
        return cal.get(java.util.Calendar.HOUR_OF_DAY).coerceIn(0, 23)
    }

    /** Ajoute une occurrence dans le JSON des habitudes et retourne le nouveau JSON. */
    fun recordInData(raw: String, profileId: Long, kind: String, hour: Int): String {
        val root = runCatching { JSONObject(raw) }.getOrElse { JSONObject() }
        val key = profileId.toString()
        val profile = root.optJSONObject(key) ?: JSONObject()
        val safeKind = if (kind in KINDS) kind else KIND_OTHER
        val h = hour.coerceIn(0, 23)
        val kinds = profile.optJSONObject("kinds") ?: JSONObject()
        kinds.put(safeKind, kinds.optInt(safeKind, 0) + 1)
        val hours = profile.optJSONObject("hours") ?: JSONObject()
        val hKey = h.toString()
        hours.put(hKey, hours.optInt(hKey, 0) + 1)
        profile.put("kinds", kinds)
        profile.put("hours", hours)
        root.put(key, profile)
        return root.toString()
    }

    /** Résumé lisible des habitudes d'un profil (fonction pure). Vide si aucune donnée. */
    fun summarize(raw: String, profileId: Long, language: String = "fr"): String {
        val root = runCatching { JSONObject(raw) }.getOrNull() ?: return ""
        val profile = root.optJSONObject(profileId.toString()) ?: return ""
        val kinds = profile.optJSONObject("kinds") ?: JSONObject()
        val hours = profile.optJSONObject("hours") ?: JSONObject()
        fun top(obj: JSONObject, limit: Int): List<Pair<String, Int>> {
            val list = ArrayList<Pair<String, Int>>()
            val it = obj.keys()
            while (it.hasNext()) {
                val k = it.next()
                val v = obj.optInt(k, 0)
                if (v > 0) list.add(k to v)
            }
            return list.sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { it.first }).take(limit)
        }
        val topKinds = top(kinds, 3)
        val topHours = top(hours, 3)
        if (topKinds.isEmpty() && topHours.isEmpty()) return ""
        val labels = mapOf(
            KIND_MESSAGE to mapOf("fr" to "messages/appels", "en" to "messages/calls", "tr" to "mesaj/arama"),
            KIND_TRANSLATION to mapOf("fr" to "traduction", "en" to "translation", "tr" to "çeviri"),
            KIND_NOTE to mapOf("fr" to "notes", "en" to "notes", "tr" to "notlar"),
            KIND_DOCUMENT to mapOf("fr" to "rédaction", "en" to "writing", "tr" to "yazım"),
            KIND_CALC to mapOf("fr" to "calculs", "en" to "calculations", "tr" to "hesap"),
            KIND_WEATHER to mapOf("fr" to "météo", "en" to "weather", "tr" to "hava durumu"),
            KIND_NEWS to mapOf("fr" to "actualités", "en" to "news", "tr" to "haberler"),
            KIND_SEARCH to mapOf("fr" to "recherche", "en" to "search", "tr" to "arama"),
            KIND_APP to mapOf("fr" to "applications", "en" to "apps", "tr" to "uygulamalar"),
            KIND_OTHER to mapOf("fr" to "autres", "en" to "other", "tr" to "diğer")
        )
        fun label(kind: String): String = labels[kind]?.get(language) ?: labels[kind]?.get("fr") ?: kind
        val kindText = topKinds.joinToString(", ") { (k, v) -> "${label(k)} ($v)" }
        val hoursText = topHours.joinToString(", ") { (h, _) -> "${h}h" }
        return when (language) {
            "en" -> "Local user habits (stored on this device only): frequent requests: $kindText; usual times: $hoursText."
            "tr" -> "Yerel kullanıcı alışkanlıkları (yalnızca bu cihazda): sık istekler: $kindText; alışılmış saatler: $hoursText."
            else -> "Habitudes locales de l'utilisateur (stockées uniquement sur cet appareil) : demandes fréquentes : $kindText ; heures habituelles : $hoursText."
        }
    }

    /** Indice à ajouter à la consigne système, vide si désactivé ou sans données. */
    fun promptHint(context: Context, profileId: Long, language: String = "fr"): String {
        val app = context.applicationContext
        if (!isEnabled(app)) return ""
        val up = UserPreferences(app)
        if (up.incognito || ProfileStore.isChildRestricted(up)) return ""
        val raw = prefs(app).getString(KEY_DATA, null) ?: return ""
        val summary = summarize(raw, profileId, language)
        return if (summary.isBlank()) "" else "Contexte local utile : $summary"
    }
}
