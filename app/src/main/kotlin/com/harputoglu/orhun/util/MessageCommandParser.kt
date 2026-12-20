package com.harputoglu.orhun.util

import java.util.Locale

/** Heure d'envoi demandée : jour relatif (0 = aujourd'hui, 1 = demain) et heure locale. */
data class MessageSchedule(val dayOffset: Int, val hour: Int, val minute: Int)

/** Demande d'envoi de message comprise par [MessageCommandParser]. */
data class MessageRequest(
    val app: String,
    val target: String,
    val message: String,
    val schedule: MessageSchedule? = null
)

/**
 * Lit les commandes d'envoi de message (WhatsApp ou SMS), immédiates ou programmées.
 * Exemples : « envoie un whatsapp à Emre : bonjour »,
 * « programme un message à Emre demain à 14h30 pour dire bonjour »,
 * « send a whatsapp to Emre at 14:30: hello ».
 * Retourne null si la phrase ne correspond pas (le modèle local répond alors normalement).
 */
object MessageCommandParser {
    const val APP_WHATSAPP = "whatsapp"
    const val APP_SMS = "sms"

    private val PREFIX = Regex(
        "^(?:(?:peux[- ]tu|tu peux|est[- ]ce que tu peux|please|merci de|stp|s['’]il te pla[iî]t)\\s+)*" +
            "(envoie|envoies|envoyer|ecris|écris|programme|programmes|planifie|planifies|schedule|send|write|g[oö]nder|planla|yaz)" +
            "[\\s,:-]*(.*)$",
        RegexOption.IGNORE_CASE
    )
    private val SCHEDULE_VERBS = setOf("programme", "programmes", "planifie", "planifies", "schedule", "planla")
    private val FILLER = Regex(
        "^(?:un|une|le|la|les|des|du|de|a|an|the|par|via|sur|on|whatsapp|whats|sms|message|mesaj[ıi]?)\\b[\\s,:-]*",
        RegexOption.IGNORE_CASE
    )
    private val LEADING_PREP = Regex("^(?:à|a|to|au|aux|pour|for|i[çc]in)\\s+", RegexOption.IGNORE_CASE)
    private val DAY = Regex(
        "\\b(aujourd['’]?hui|aujourdhui|today|demain|tomorrow|yar[ıi]n|bug[üu]n)\\b",
        RegexOption.IGNORE_CASE
    )
    private val TIME = Regex(
        "(?:(?:à|a|at|vers|saat|for)\\s+)?(?<!\\d)(\\d{1,2})(?:\\s*h\\s*|:\\s*)(\\d{0,2})(?!\\d)",
        RegexOption.IGNORE_CASE
    )
    private val INTRO = Regex(
        "(?:\\s*:\\s*|\\s+(?:pour\\s+(?:lui\\s+|te\\s+)?dire|pour\\s+lui\\s+[ée]crire|disant|saying|de\\s+dire|to\\s+say|diye)\\s+)",
        RegexOption.IGNORE_CASE
    )

    fun parse(raw: String, defaultApp: String = APP_SMS): MessageRequest? {
        val original = raw.trim()
        if (original.length < 6) return null
        val pref = PREFIX.matchEntire(original) ?: return null
        val verb = pref.groupValues[1].lowercase(Locale.ROOT)
        var rest = pref.groupValues[2].trim()
        val lower = original.lowercase(Locale.ROOT)
        val app = when {
            Regex("\\b(whatsapp|whats)\\b").containsMatchIn(lower) -> APP_WHATSAPP
            Regex("\\bsms\\b").containsMatchIn(lower) -> APP_SMS
            Regex("\\b(message|mesaj[ıi]?)\\b|\\b(ecris|écris|write|yaz)\\b").containsMatchIn(lower) ->
                if (defaultApp == APP_WHATSAPP) APP_WHATSAPP else APP_SMS
            else -> return null
        }
        // Retire les mots de tête (un, message, whatsapp, à, the, ...).
        while (true) {
            val m = FILLER.find(rest) ?: break
            val next = rest.substring(m.range.last + 1).trimStart()
            if (next == rest) break
            rest = next
        }
        if (rest.isEmpty()) return null
        // Sépare le message (après « : » ou « pour dire »), sans confondre avec l'heure « 14:30 ».
        val timeRanges = TIME.findAll(rest).map { it.range }.toList()
        val intro = INTRO.findAll(rest).firstOrNull { m ->
            timeRanges.none { t -> t.first <= m.range.last && m.range.first <= t.last }
        } ?: return null
        val head = rest.substring(0, intro.range.first)
        val message = rest.substring(intro.range.last + 1).trim().trim('"', '\'', '«', '»').trim()
        if (message.isEmpty()) return null
        // Heure et jour demandés (seulement avant le message).
        val timeMatch = TIME.find(head)
        val dayMatch = DAY.find(head)
        val dayOffset = when (dayMatch?.groupValues?.get(1)?.lowercase(Locale.ROOT)) {
            "demain", "tomorrow", "yarın", "yarin" -> 1
            else -> 0
        }
        val schedule = if (timeMatch != null) {
            val hour = timeMatch.groupValues[1].toIntOrNull() ?: return null
            val minute = timeMatch.groupValues[2].takeIf { it.isNotEmpty() }?.toIntOrNull() ?: 0
            if (hour !in 0..23 || minute !in 0..59) return null
            MessageSchedule(dayOffset, hour, minute)
        } else null
        if (verb in SCHEDULE_VERBS && schedule == null) return null
        // Cible : retire l'heure et le jour du début.
        var headClean = head
        if (timeMatch != null) headClean = headClean.removeRange(timeMatch.range)
        headClean = DAY.replace(headClean, " ")
        headClean = headClean.trim().trim(',', '.', '-', '—', ';').trim()
        while (true) {
            val m = LEADING_PREP.find(headClean) ?: break
            val next = headClean.substring(m.range.last + 1).trim()
            if (next == headClean) break
            headClean = next
        }
        val target = headClean.trim().trim(',', '.', '-', '—', ';').trim()
        if (target.isEmpty() || target.length > 60) return null
        return MessageRequest(app, target, message, schedule)
    }
}
