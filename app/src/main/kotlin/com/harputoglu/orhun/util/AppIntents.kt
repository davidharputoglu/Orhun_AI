package com.harputoglu.orhun.util

import java.net.URLEncoder
import java.text.Normalizer
import java.util.Locale

/** Demande d'e-mail analysée : destinataire, objet et message. */
data class EmailCommand(val recipient: String, val subject: String = "", val body: String = "")

/** Demande d'envoi de fichier : application, contact/cible et chemin éventuel. */
data class FileSendRequest(val app: String, val target: String, val filePath: String? = null)

/** Demande d'appel : application choisie et contact/numéro. */
data class CallRequest(val app: String, val target: String)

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

    // ---------- Fichiers et appels ----------

    private val FILE_WORD = Regex(
        "\\b(fichier|file|document|photo|image|vid[eé]o|video|audio|pdf|pi[eè]ce\\s+jointe|piece\\s+jointe|attachment|dosya|belge|resim|foto[ğg]raf)\\b"
    )
    private val SEND_VERB_START = Regex(
        "^(?:(?:peux[- ]tu|tu peux|est[- ]ce que tu peux|please|merci de|stp|s['’]il te pla[iî]t)\\s+)*" +
            "(envoie|envoies|envoyer|partage|partages|partager|send|share|g[oö]nder|yolla|at)\\b"
    )
    private val CALL_VERB_START = Regex(
        "^(?:(?:peux[- ]tu|tu peux|est[- ]ce que tu peux|please|merci de|stp|s['’]il te pla[iî]t)\\s+)*" +
            "(appelle|appelles|appeler|call|dial|ara|arar|arayabilir\\s+misin|telefon\\s+et)\\b"
    )
    private val TR_CALL_END = Regex(
        "^(.*?)\\s+(?:ara|arar\\s+misin|arayabilir\\s+misin|telefon\\s+et)\\s*$",
        RegexOption.IGNORE_CASE
    )
    private val APP_NAME_WORDS = mapOf(
        "whatsapp" to PreferredApps.WHATSAPP,
        "whats" to PreferredApps.WHATSAPP,
        "wp" to PreferredApps.WHATSAPP,
        "telegram" to PreferredApps.TELEGRAM,
        "telegramme" to PreferredApps.TELEGRAM,
        "tg" to PreferredApps.TELEGRAM,
        "messenger" to PreferredApps.MESSENGER,
        "signal" to PreferredApps.SIGNAL,
        "instagram" to PreferredApps.INSTAGRAM,
        "insta" to PreferredApps.INSTAGRAM,
        "sms" to PreferredApps.SMS,
        "email" to PreferredApps.EMAIL,
        "e-mail" to PreferredApps.EMAIL,
        "mail" to PreferredApps.EMAIL,
        "courriel" to PreferredApps.EMAIL,
        "system" to PreferredApps.SYSTEM,
        "systeme" to PreferredApps.SYSTEM,
        "partage" to PreferredApps.SYSTEM,
        "share" to PreferredApps.SYSTEM
    )
    private val APP_CLAUSE = Regex(
        "(?i)\\s*(?:via|sur|avec|on|using|par|through|ile|üzerinden|auprès\\s+de|aupres\\s+de)\\s+" +
            "(whatsapp|whats|wp|telegram|t[ée]l[ée]gramme|telegramme|messenger|signal|instagram|insta|sms|e-?mail|courriel|mail|partage|systeme|syst[eè]me|system)\\b"
    )
    private val FILE_TARGET_PREPS = Regex("^(?:à|a|au|aux|to|pour|for|kime|de|du|d')\\s+", RegexOption.IGNORE_CASE)
    private val CALL_VIDEO_SUFFIX = Regex(
        "(?i)\\s+(?:en\\s+vid[eé]o|video|g[oö]r[uü]nt[uü]l[uü]|visio(?:conf[eé]rence)?)\\s*$"
    )

    private fun appFromFlatWord(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val flat = normalize(raw).replace(' ', '_')
        return APP_NAME_WORDS[raw.trim().lowercase(Locale.ROOT)]
            ?: APP_NAME_WORDS[flat]
            ?: PreferredApps.appFromWord(normalize(raw))
    }

    /** Détecte une application citée dans le texte (même sans préposition). */
    private fun detectApp(flat: String, forCall: Boolean = false, forFile: Boolean = false): String? {
        val words = flat.split(Regex("[^a-z0-9-]+"))
        for ((index, w) in words.withIndex()) {
            // « call Emre on Telegram » : le verbe d'appel n'est pas l'application Téléphone.
            if (forCall && index == 0 && w == "call") continue
            val mapped = APP_NAME_WORDS[w] ?: when (w) {
                "telegramme" -> PreferredApps.TELEGRAM
                "e" -> null
                else -> PreferredApps.appFromWord(w, forCall = forCall, forFile = forFile)
            }
            if (mapped != null) {
                if (forCall && mapped !in PreferredApps.CALL_APPS) return "!unsupported"
                if (forFile && mapped !in PreferredApps.FILE_APPS) return "!unsupported"
                return mapped
            }
        }
        return null
    }

    /** Extrait un chemin de fichier (absolu, Windows, content:// ou file://), avec guillemets éventuels. */
    private fun extractPath(text: String): String? {
        val quoted = Regex("\"([^\"]+)\"|'([^']+)'").findAll(text).firstOrNull { m ->
            val value = m.groupValues[1].ifEmpty { m.groupValues[2] }
            value.startsWith("/") || value.startsWith("content://") || value.startsWith("file://") ||
                Regex("^[A-Za-z]:\\\\").containsMatchIn(value)
        }
        if (quoted != null) return quoted.groupValues[1].ifEmpty { quoted.groupValues[2] }.trim()
        val path = Regex("(?:content|file)://[^\\s]+|[A-Za-z]:\\\\[^\\s]+|(?<![\\w])/[^\\s]+")
            .find(text)?.value ?: return null
        return path.trim().trimEnd(',', ';', '.', ':')
    }

    private fun stripTurkishAccusative(raw: String): String {
        val t = raw.trim()
        val withApos = Regex("['’](?:ye|ya|y[ıi]|yi|yu|yü|e|a|i|ı|u|ü|n[iıuü])$", RegexOption.IGNORE_CASE)
        return if (withApos.containsMatchIn(t)) withApos.replace(t, "").trim() else t
    }

    private fun cleanFileTarget(raw: String): String {
        var t = raw.replace(Regex("\\s+"), " ").trim()
        t = t.trim(':', '-', '—', ',', '.', ';', '!', '?').trim()
        var previous: String
        do {
            previous = t
            t = t.replace(
                Regex(
                    "^(?:un|une|le|la|les|des|du|de|mon|ma|mes|ton|ta|tes|son|sa|ses|a|an|the|my|this|ce|cette|" +
                        "fichier|file|document|photo|image|vid[eé]o|video|audio|pdf|pi[eè]ce\\s+jointe|piece\\s+jointe|" +
                        "attachment|dosya|belge|resim|foto[ğg]raf)\\b[\\s,:-]*",
                    RegexOption.IGNORE_CASE
                ),
                ""
            ).trim()
            t = FILE_TARGET_PREPS.replace(t, "").trim()
        } while (t != previous && t.isNotEmpty())
        t = t.trim(':', '-', '—', ',', '.', ';', '!', '?', '"', '\'', '«', '»').trim()
        val cut = Regex("(?i)\\s+(?:via|sur|avec|on|using|par|through|ile|üzerinden)\\b.*$").find(t)
        if (cut != null) t = t.substring(0, cut.range.first).trim()
        return t
    }

    /**
     * Analyse une commande d'envoi de fichier :
     * « envoie un fichier à Emre via WhatsApp », « envoie le fichier /sdcard/a.pdf à Emre »,
     * « send file /sdcard/a.pdf to Emre on Telegram », « Emre'ye dosya gönder ».
     * Le chemin est facultatif (l'application peut demander le fichier ensuite).
     */
    fun parseFileCommand(text: String): FileSendRequest? {
        val raw = text.trim()
        if (raw.isEmpty()) return null
        val flat = normalize(raw)
        if (!FILE_WORD.containsMatchIn(flat)) return null
        val app = detectApp(flat, forFile = true)
        if (app == "!unsupported") return null
        val chosenApp = if (app != null) PreferredApps.normalizeFileApp(app) else PreferredApps.SYSTEM

        // Forme turque : « Emre'ye dosya gönder », avec le verbe à la fin.
        if (!SEND_VERB_START.containsMatchIn(raw)) {
            val tr = Regex(
                "^(.+?)\\s+(?:dosya|belge|resim|foto[ğg]raf|video|ses)\\s+(?:g[oö]nder|yolla|at|payla[şs])\\b(.*)$",
                RegexOption.IGNORE_CASE
            ).find(raw) ?: return null
            val path = extractPath(tr.groupValues[2])
            val rawTarget = Regex(
                "(?i)\\s+(?:whatsapp|telegram|t[ée]l[ée]gramme|signal|messenger|instagram|sms)(?:'?(?:dan|den|tan|ten))?\\s*$"
            ).replace(tr.groupValues[1], " ").trim()
            val target = stripTurkishAccusative(rawTarget).trim().trim('\'', '’').trim()
            if (target.isEmpty() || target.length > 60) return null
            return FileSendRequest(chosenApp, target, path)
        }

        var cleaned = raw.replace(
            Regex(
                "^(?:(?:peux[- ]tu|tu peux|est[- ]ce que tu peux|please|merci de|stp|s['’]il te pla[iî]t)\\s+)*" +
                    "(?:envoie|envoies|envoyer|partage|partages|partager|send|share|g[oö]nder|yolla|at)\\s+",
                RegexOption.IGNORE_CASE
            ),
            ""
        ).trim()
        val path = extractPath(cleaned)
        if (path != null) cleaned = cleaned.replace(path, " ")
        cleaned = APP_CLAUSE.replace(cleaned, " ")
        // « un fichier à Emre : … » ou « un fichier à Emre via WhatsApp »
        val prep = Regex("(?i)\\b(?:à|a|au|aux|to|pour|for|kime)\\b").find(cleaned)
        var targetPart = if (prep != null) {
            cleaned.substring(prep.range.last + 1)
        } else {
            cleaned
        }
        targetPart = targetPart.replace(Regex("[\"']"), " ").trim()
        val target = cleanFileTarget(targetPart)
        if (target.isEmpty() || target.length > 60) return null
        return FileSendRequest(chosenApp, target, path)
    }

    /**
     * Analyse une commande d'appel : « appelle Emre », « appelle Emre via WhatsApp »,
     * « call Emre on Telegram », « Emre'yi WhatsApp ile ara ».
     */
    fun parseCallCommand(text: String): CallRequest? {
        val raw = text.trim()
        if (raw.isEmpty()) return null
        val flat = normalize(raw)
        val startsWithVerb = CALL_VERB_START.containsMatchIn(raw)
        val trEnd = if (!startsWithVerb) TR_CALL_END.find(raw) else null
        if (!startsWithVerb && trEnd == null) return null
        val app = detectApp(flat, forCall = true)
        if (app == "!unsupported") return null
        val chosenApp = if (app != null) PreferredApps.normalizeCallApp(app) else PreferredApps.PHONE
        var body: String
        if (trEnd != null) {
            body = trEnd.groupValues[1]
            body = Regex(
                "(?i)\\s+(?:whatsapp|whats|telegram|t[ée]l[ée]gramme|signal|messenger|instagram)\\s+(?:ile|üzerinden)?\\s*$"
            ).replace(body, " ")
        } else {
            body = raw.replace(
                Regex(
                    "^(?:(?:peux[- ]tu|tu peux|est[- ]ce que tu peux|please|merci de|stp|s['’]il te pla[iî]t)\\s+)*" +
                        "(?:appelle|appelles|appeler|call|dial|compose|telefon\\s+et)\\b[\\s,:-]*",
                    RegexOption.IGNORE_CASE
                ),
                ""
            ).trim()
        }
        body = APP_CLAUSE.replace(body, " ")
        body = CALL_VIDEO_SUFFIX.replace(body, " ").trim()
        body = stripTurkishAccusative(body)
        body = body.replace(Regex("[\"']"), " ").trim()
        body = body.replace(Regex("(?i)^(?:le|la|les|l'|mon|ma|mes|ton|ta|tes|the|my|contact\\s+de\\s+)?\\s+"), "").trim()
        body = body.replace(Regex("(?i)^(?:à|a|au|aux|to|pour|for)\\s+"), "").trim()
        body = stripTurkishAccusative(body)
        var target = body.replace(Regex("\\s+"), " ").trim(':', '-', '—', ',', '.', ';', '!', '?', '"', '\'', '«', '»').trim()
        val cut = Regex("(?i)\\s+(?:via|sur|avec|on|using|par|through|ile|üzerinden)\\b.*$").find(target)
        if (cut != null) target = target.substring(0, cut.range.first).trim()
        if (target.isEmpty() || target.length > 60) return null
        return CallRequest(chosenApp, target)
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
