package com.harputoglu.orhun.util

import java.net.URLEncoder
import java.text.Normalizer
import java.util.Locale

/** Demande d'e-mail analysée : destinataire, objet et message. */
data class EmailCommand(val recipient: String, val subject: String = "", val body: String = "")

/**
 * Construction pure des intentions (URI) et analyse des commandes pour les applications
 * tierces : e-mail, itinéraire, navigateur, YouTube et Spotify.
 * Aucune dépendance Android : testable sur JVM.
 */
object AppIntents {

    private fun encode(value: String): String = runCatching {
        URLEncoder.encode(value.trim(), "UTF-8").replace("+", "%20")
    }.getOrDefault(value.trim())

    private fun normalize(text: String): String {
        val lower = text.lowercase(Locale.ROOT).replace('’', '\'')
        val plain = Normalizer.normalize(lower, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
        return plain.replace(Regex("\\s+"), " ").trim()
    }

    /** Adresse e-mail simple où les caractères spéciaux sont encodés, sauf « @ » et « . ». */
    private fun encodeAddress(value: String): String =
        value.trim().split(',').joinToString(",") {
            encode(it).replace("%40", "@").replace("%2E", ".")
        }

    fun encodeQuery(value: String): String = encode(value)

    fun mailtoUri(to: String, subject: String = "", body: String = ""): String {
        val query = ArrayList<String>()
        if (subject.isNotBlank()) query.add("subject=" + encode(subject))
        if (body.isNotBlank()) query.add("body=" + encode(body))
        val base = "mailto:" + encodeAddress(to)
        return if (query.isEmpty()) base else base + "?" + query.joinToString("&")
    }

    fun mapsNavigationUri(destination: String): String =
        "google.navigation:q=" + encode(destination)

    fun mapsGeoUri(destination: String): String =
        "geo:0,0?q=" + encode(destination)

    fun browserSearchUrl(query: String): String =
        "https://www.google.com/search?q=" + encode(query)

    fun youtubeSearchUrl(query: String): String =
        "https://www.youtube.com/results?search_query=" + encode(query)

    fun spotifySearchUri(query: String): String =
        "spotify:search:" + encode(query)

    fun spotifyWebUrl(query: String): String =
        "https://open.spotify.com/search/" + encode(query)

    fun isValidEmail(value: String): Boolean =
        Regex("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$").matches(value.trim())

    private val bodyMarkers = listOf(
        " pour dire ", " pour lui dire ", " disant ", " avec le message ",
        " about ", " saying ", " with the message ", " : ", " - "
    )

    private fun splitBody(raw: String): Pair<String, String> {
        val lower = raw.lowercase(Locale.ROOT)
        val marker = bodyMarkers
            .map { it to lower.indexOf(it) }
            .filter { it.second > 0 }
            .minByOrNull { it.second }
        return if (marker != null) {
            raw.substring(0, marker.second).trim() to raw.substring(marker.second + marker.first.length).trim()
        } else {
            raw.trim() to ""
        }
    }

    private fun extractSubject(text: String): String {
        val m = Regex("(?i)\\b(?:objet|subject)\\s*[:=]\\s*([^\\n]+)").find(text) ?: return ""
        var value = m.groupValues[1].trim()
        val lower = value.lowercase(Locale.ROOT)
        val cut = bodyMarkers
            .filter { it != " : " && it != " - " }
            .mapNotNull { marker -> lower.indexOf(marker).takeIf { it > 0 } }
            .minOrNull()
        if (cut != null) value = value.substring(0, cut).trim()
        return value
    }

    /**
     * Analyse une demande d'e-mail en français, anglais ou turc.
     * Exemples : « envoie un email à Emre pour dire bonjour », « send an email to a@b.com about hello »,
     * « Emre adresine e-posta gönder ».
     */
    fun parseEmailCommand(text: String): EmailCommand? {
        val raw = text.trim()
        if (raw.isEmpty()) return null
        val flat = normalize(raw)
        val mailWord = Regex("\\b(e-?mail|courriel|mail|eposta|e-posta)\\b")
        if (!mailWord.containsMatchIn(flat)) return null
        if (Regex("\\b(whatsapp|sms)\\b").containsMatchIn(flat)) return null

        val addressMatch = Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}").find(raw)
        if (addressMatch != null) {
            val rest = raw.removeRange(addressMatch.range).trim()
            val (_, body) = splitBody(rest)
            val subject = extractSubject(raw)
            return EmailCommand(addressMatch.value, subject, body)
        }

        val tr = Regex(
            "^(.+?)\\s+(?:adresine|ki[sş]isine)\\s+(?:e-?posta|eposta|mail).*$",
            RegexOption.IGNORE_CASE
        ).find(raw)
        if (tr != null) return EmailCommand(tr.groupValues[1].trim().trim('"', '\'', '«', '»'))

        val (head, body) = splitBody(raw)
        val frEn = Regex(
            "^(?:envoie|envoi|ecris|ecrire|redige|rediger|send|write)\\s+(?:un\\s+|une\\s+|a\\s+|an\\s+|the\\s+)?" +
                "(?:e-?mail|courriel|mail)\\s*(?:(?:a|au|aux|to|pour|for)\\s+)?(.+)$",
            RegexOption.IGNORE_CASE
        ).find(normalize(head))
        val recipientRaw = when {
            frEn != null -> {
                // Reprend la casse d'origine du destinataire quand c'est possible.
                val tail = frEn.groupValues[1].trim()
                findOriginalSegment(head, tail) ?: tail
            }
            else -> {
                val tr2 = Regex(
                    "^(?:g[oö]nder|yaz)\\s+(?:bir\\s+)?(?:e-?posta|eposta|mail)\\s+(?:kime\\s*)?(?:,|:)?\\s*(.+)$",
                    RegexOption.IGNORE_CASE
                ).find(raw)
                tr2?.groupValues?.getOrNull(1)?.trim()
            }
        }
        if (recipientRaw.isNullOrBlank()) return null
        val recipient = recipientRaw
            .replace(Regex("(?i)^(?:a|au|aux|to|pour|for|kime)\\s+"), "")
            .trim().trim('"', '\'', '«', '»')
        if (recipient.isEmpty()) return null
        val subject = extractSubject(raw)
        return EmailCommand(recipient, subject, body)
    }

    /** Retrouve le morceau d'origine (avec accents et majuscules) correspondant à [normalized]. */
    private fun findOriginalSegment(original: String, normalized: String): String? {
        if (normalized.isEmpty()) return null
        val words = original.split(Regex("\\s+"))
        val targetWords = normalized.split(Regex("\\s+"))
        for (i in words.indices) {
            val candidate = words.drop(i).joinToString(" ")
            if (normalize(candidate) == targetWords.joinToString(" ")) return candidate
        }
        return null
    }

    /** Destination d'un itinéraire : « itinéraire vers Lyon », « navigate to Paris ». */
    fun parseNavigationRequest(text: String): String? {
        val clean = text.trim()
        val trailingTr = Regex(
            "^(.+?)\\s+i[cç]in\\s+(?:yol tarifi|navigasyon)(?:\\s+a[cç])?$",
            RegexOption.IGNORE_CASE
        ).find(clean)
        val leading = Regex(
            "^(?:itin[eé]raire|navigation|navigue|naviguer|va [aà]|aller [aà]|conduis[- ]moi|emm[eè]ne[- ]moi|mam[eè]ne|" +
                "navigate|directions?|take me|drive me|go to|yol tarifi|navigasyon|g[oö]t[uü]r beni)\\s+" +
                "(?:(?:vers|pour|towards?)\\s+|[aà]\\s+|au\\s+|to\\s+)?(.+)$",
            RegexOption.IGNORE_CASE
        ).find(clean)
        val matched = trailingTr ?: leading ?: return null
        val destination = matched.groupValues[1]
            .replace(Regex("(?i)\\s+(?:en voiture|by car|a pied|on foot|en transport.*)$"), "")
            .trim().trimEnd('.', '!', '?', ' ')
        return destination.ifBlank { null }
    }

    /** Requête de recherche web dans le navigateur (sans faire d'appel réseau dans Orhun). */
    fun parseBrowserSearch(text: String): String? {
        val clean = text.trim()
        val trailing = Regex(
            "^(?:recherche|cherche|search)\\s+(.+?)\\s+(?:sur|on)\\s+google$",
            RegexOption.IGNORE_CASE
        ).find(clean)
        if (trailing != null) return trailing.groupValues[1].trim().trimEnd('.', '!', '?').ifBlank { null }
        val m = Regex(
            "^(?:recherche sur google|cherche sur google|recherche google|cherche google|" +
                "recherche sur le web|cherche sur le web|recherche web|search google for|search the web for|" +
                "google for|web search|internette ara|google'?da ara|web'?de ara)\\s+(.+)$",
            RegexOption.IGNORE_CASE
        ).find(clean) ?: return null
        return m.groupValues[1].trim().trimEnd('.', '!', '?').ifBlank { null }
    }

    /** Vrai si la demande est « ouvre le navigateur ». */
    fun isBrowserOpenCommand(text: String): Boolean {
        val flat = normalize(text)
        return flat in setOf(
            "ouvre le navigateur", "ouvre navigateur", "lance le navigateur",
            "open browser", "open the browser", "tarayiciyi ac", "tarayici ac"
        )
    }

    /** Recherche d'une vidéo précise sur YouTube : « joue la vidéo X sur YouTube ». */
    fun parseYoutubeVideoRequest(text: String): String? {
        val m = Regex(
            "^(?:joue|lance|ouvre|met|mets|play|open|start)\\s+(?:la\\s+|une\\s+|the\\s+|a\\s+)?vid[eé]o\\s+(.+?)\\s+(?:sur|on)\\s+youtube$",
            RegexOption.IGNORE_CASE
        ).find(text.trim()) ?: return null
        return m.groupValues[1].trim().trim('"', '\'', '«', '»').ifBlank { null }
    }

    /** Recherche d'une playlist sur Spotify : « joue la playlist X sur Spotify ». */
    fun parseSpotifyPlaylistRequest(text: String): String? {
        val m = Regex(
            "^(?:joue|lance|met|mets|ouvre|play|open)\\s+(?:la\\s+|une\\s+|the\\s+|a\\s+)?(?:playlist|liste de lecture)\\s+(.+?)\\s+(?:sur|on)\\s+spotify$",
            RegexOption.IGNORE_CASE
        ).find(text.trim())
        if (m != null) return m.groupValues[1].trim().trim('"', '\'', '«', '»').ifBlank { null }
        val tr = Regex(
            "^spotify'?da\\s+(.+?)\\s+(?:playlist|çalma listesi|calma listesi)[^.]*",
            RegexOption.IGNORE_CASE
        ).find(text.trim()) ?: return null
        return tr.groupValues[1].trim().trim('"', '\'', '«', '»').ifBlank { null }
    }
}
