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
    const val APP_TELEGRAM = "telegram"
    const val APP_MESSENGER = "messenger"
    const val APP_SIGNAL = "signal"
    const val APP_INSTAGRAM = "instagram"

    private const val APP_WORDS = "whatsapp|whats|wp|sms|telegram|t[ée]l[ée]gramme|telegramme|messenger|signal|instagram|insta"

    private val PREFIX = Regex(
        "^(?:(?:peux[- ]tu|tu peux|est[- ]ce que tu peux|please|merci de|stp|s['’]il te pla[iî]t)\\s+)*" +
            "(envoie|envoies|envoyer|ecris|écris|programme|programmes|planifie|planifies|schedule|send|write|g[oö]nder|planla|yaz)" +
            "[\\s,:-]*(.*)$",
        RegexOption.IGNORE_CASE
    )
    private val SCHEDULE_VERBS = setOf("programme", "programmes", "planifie", "planifies", "schedule", "planla")
    private val FILLER = Regex(
        "^(?:un|une|le|la|les|des|du|de|a|an|the|par|via|sur|on|whatsapp|whats|wp|sms|telegram|t[ée]l[ée]gramme|telegramme|messenger|signal|instagram|insta|message|mesaj[ıi]?)\\b[\\s,:-]*",
        RegexOption.IGNORE_CASE
    )
    private val APP_CLAUSE = Regex(
        "\\s+(?:sur|via|avec|on|using|par|through|ile|üzerinden)\\s+(?:$APP_WORDS)\\b.*$",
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

    private val TR_VERB = Regex(
        "\\s+(gönder(?:ir)?\\s*(?:misin|mısın|misiniz|mısınız)?|gonder(?:ir)?|" +
            "yolla(?:yabilir\\s+misin)?|at|yaz|ilet|planla|zamanla)\\s*$",
        RegexOption.IGNORE_CASE
    )
    private val TR_SCHEDULE_VERBS = setOf("planla", "zamanla")
    private val TR_TIME_COLON = Regex(
        "(?:saat\\s*)?(?<!\\d)(\\d{1,2})\\s*[:.]\\s*(\\d{2})(?!\\d)(?:['’]?(?:da|de|ta|te))?",
        RegexOption.IGNORE_CASE
    )
    private val TR_TIME_HOUR = Regex(
        "saat\\s*(\\d{1,2})\\s*(?:['’]?(?:da|de|ta|te))?\\b",
        RegexOption.IGNORE_CASE
    )
    private val TR_TRAILING = Regex(
        "\\s+(?:mesaj[ıi]?|whatsapp(?:\\s+mesaj[ıi]?)?|wp|sms(?:\\s+mesaj[ıi]?)?|telegram(?:\\s+mesaj[ıi]?)?|t[ée]l[ée]gramme(?:\\s+mesaj[ıi]?)?|messenger(?:\\s+mesaj[ıi]?)?|signal(?:\\s+mesaj[ıi]?)?|instagram(?:\\s+mesaj[ıi]?)?)\\s*$",
        RegexOption.IGNORE_CASE
    )

    /** Détecte l'application de message citée dans la phrase (ou l'application par défaut). */
    private fun detectApp(lower: String, defaultApp: String): String? {
        val words = lower.replace('é', 'e').replace('è', 'e')
        return when {
            Regex("\\b(whatsapp|whats|wp)\\b").containsMatchIn(words) -> APP_WHATSAPP
            Regex("\\b(telegram|telegramme|tg)\\b").containsMatchIn(words) -> APP_TELEGRAM
            Regex("\\bmessenger\\b").containsMatchIn(words) -> APP_MESSENGER
            Regex("\\bsignal\\b").containsMatchIn(words) -> APP_SIGNAL
            Regex("\\b(instagram|insta)\\b").containsMatchIn(words) -> APP_INSTAGRAM
            Regex("\\bsms\\b").containsMatchIn(words) -> APP_SMS
            Regex("\\b(message|mesaj[ıi]?)\\b|\\b(ecris|écris|write|yaz)\\b").containsMatchIn(lower) ->
                PreferredApps.normalizeMessageApp(defaultApp)
            else -> null
        }
    }

    fun parse(raw: String, defaultApp: String = APP_SMS): MessageRequest? {
        val original = raw.trim()
        if (original.length < 6) return null
        parseTurkish(original, defaultApp)?.let { return it }
        val pref = PREFIX.matchEntire(original) ?: return null
        val verb = pref.groupValues[1].lowercase(Locale.ROOT)
        var rest = pref.groupValues[2].trim()
        val lower = original.lowercase(Locale.ROOT)
        val app = detectApp(lower, defaultApp) ?: return null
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
        headClean = APP_CLAUSE.replace(headClean, " ")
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

    /**
     * Commandes turques : le verbe est à la fin et le destinataire porte un suffixe
     * (« Emre'ye WhatsApp mesajı gönder: merhaba », « Emre'ye yarın saat 14:30'da mesaj gönder: … »).
     */
    private fun parseTurkish(original: String, defaultApp: String): MessageRequest? {
        // Sépare le message après « : » (ou « diye »), sans confondre avec l'heure « 14:30 ».
        val timeRanges = (TR_TIME_COLON.findAll(original).map { it.range } +
            TIME.findAll(original).map { it.range }).toList()
        val intro = INTRO.findAll(original).firstOrNull { m ->
            timeRanges.none { t -> t.first <= m.range.last && m.range.first <= t.last }
        } ?: return null
        val head = original.substring(0, intro.range.first).trim()
        val message = original.substring(intro.range.last + 1).trim().trim('"', '\'', '«', '»').trim()
        if (message.isEmpty()) return null
        val verbMatch = TR_VERB.find(head) ?: return null
        var headRest = head.substring(0, verbMatch.range.first).trim()
        if (headRest.isEmpty()) return null
        val verb = verbMatch.groupValues[1].lowercase(Locale.ROOT)
        val lower = original.lowercase(Locale.ROOT)
        val app = detectApp(lower, defaultApp) ?: return null
        // Heure et jour demandés.
        val colonTime = TR_TIME_COLON.find(headRest)
        val hourTime = if (colonTime == null) TR_TIME_HOUR.find(headRest) else null
        val timeMatch = colonTime ?: hourTime
        val dayMatch = DAY.find(headRest)
        val dayOffset = when (dayMatch?.groupValues?.get(1)?.lowercase(Locale.ROOT)) {
            "demain", "tomorrow", "yarın", "yarin" -> 1
            else -> 0
        }
        val schedule = if (timeMatch != null) {
            val hour = timeMatch.groupValues[1].toIntOrNull() ?: return null
            val minute = if (timeMatch === colonTime) {
                timeMatch.groupValues[2].toIntOrNull() ?: 0
            } else 0
            if (hour !in 0..23 || minute !in 0..59) return null
            MessageSchedule(dayOffset, hour, minute)
        } else null
        if (verb.startsWith("planla") || verb.startsWith("zamanla")) {
            if (schedule == null) return null
        }
        // Retire l'heure, le jour et les mots de message pour ne garder que le destinataire.
        var targetPart = headRest
        if (timeMatch != null) targetPart = targetPart.removeRange(timeMatch.range)
        targetPart = DAY.replace(targetPart, " ").trim()
        targetPart = Regex("(?i)\\s*(?:'?(?:dan|den|tan|ten)|\\s+(?:ile|üzerinden))\\s+.*$").replace(targetPart, " ").trim()
        while (true) {
            val m = TR_TRAILING.find(targetPart) ?: break
            val next = targetPart.substring(0, m.range.first).trim()
            if (next == targetPart) break
            targetPart = next
        }
        val target = stripTurkishDative(targetPart.trim().trim(',', '.', '-', ';').trim())
        if (target.isEmpty() || target.length > 60) return null
        return MessageRequest(app, target, message, schedule)
    }

    /** Retire le suffixe turc « -e / -a / -ye / -ya » (avec ou sans apostrophe). */
    private fun stripTurkishDative(raw: String): String {
        val t = raw.trim()
        val apos = Regex("['’](?:ye|ya|e|a|na|ne)$", RegexOption.IGNORE_CASE)
        if (apos.containsMatchIn(t)) return apos.replace(t, "").trim()
        val vowels = "aeıioöuü"
        val yeYa = Regex("(?:ye|ya)$", RegexOption.IGNORE_CASE).find(t)
        if (yeYa != null && yeYa.range.first > 0 && t[yeYa.range.first - 1].lowercaseChar() in vowels) {
            return t.substring(0, yeYa.range.first).trim()
        }
        val ea = Regex("[ea]$", RegexOption.IGNORE_CASE).find(t)
        if (ea != null && ea.range.first > 0 && t[ea.range.first - 1].lowercaseChar() !in vowels) {
            return t.substring(0, ea.range.first).trim()
        }
        return t
    }

    /**
     * Lit une commande dans une langue téléchargée avec les mots-clés du pack
     * (« Envía un WhatsApp a Emre: hola », « Schicke eine WhatsApp an Emre: hallo »).
     * Le verbe d'envoi, le type de message et le séparateur sont obligatoires.
     */
    fun parseWithPack(raw: String, defaultApp: String, commands: PackCommands): MessageRequest? {
        val original = raw.trim()
        if (original.length < 6) return null
        if (commands.sendVerbs.isEmpty()) return null
        val timeRanges = TIME.findAll(original).map { it.range }.toList()
        val intro = packIntro(commands).findAll(original).firstOrNull { m ->
            timeRanges.none { t -> t.first <= m.range.last && m.range.first <= t.last }
        } ?: return null
        val head = original.substring(0, intro.range.first).trim()
        val message = original.substring(intro.range.last + 1).trim().trim('"', '\'', '«', '»').trim()
        if (head.isEmpty() || message.isEmpty()) return null
        val headLower = head.lowercase(Locale.ROOT)
        if (commands.sendVerbs.none { containsPackWord(headLower, it) }) return null
        val app = when {
            commands.whatsappWords.any { containsPackWord(headLower, it) } -> APP_WHATSAPP
            commands.smsWords.any { containsPackWord(headLower, it) } -> APP_SMS
            commands.messageWords.any { containsPackWord(headLower, it) } ->
                PreferredApps.normalizeMessageApp(defaultApp)
            else -> return null
        }
        val timeMatch = TIME.find(head)
        val dayOffset = if (commands.tomorrowWords.any { containsPackWord(headLower, it) }) 1 else 0
        val schedule = if (timeMatch != null) {
            val hour = timeMatch.groupValues[1].toIntOrNull() ?: return null
            val minute = timeMatch.groupValues[2].takeIf { it.isNotEmpty() }?.toIntOrNull() ?: 0
            if (hour !in 0..23 || minute !in 0..59) return null
            MessageSchedule(dayOffset, hour, minute)
        } else null
        var clean = head
        if (timeMatch != null) clean = clean.removeRange(timeMatch.range)
        val words = (commands.sendVerbs + commands.messageWords + commands.whatsappWords + commands.smsWords +
            commands.toWords + commands.todayWords + commands.tomorrowWords + commands.sayingWords +
            PACK_FILLER)
            .distinct().sortedByDescending { it.length }
        for (word in words) clean = removePackWord(clean, word)
        clean = clean.trim().trim(',', '.', '-', '—', ';', ':', '!', '?').trim()
        val target = stripPackDative(clean, commands.dativeSuffixes)
        if (target.isEmpty() || target.length > 60) return null
        return MessageRequest(app, target, message, schedule)
    }

    private val PACK_FILLER = setOf(
        "un", "una", "une", "le", "la", "les", "der", "die", "das", "den", "dem",
        "ein", "eine", "einen", "il", "lo", "gli", "o", "os", "as", "um", "uma", "bir"
    )

    private fun packIntro(commands: PackCommands): Regex {
        val parts = ArrayList<String>()
        parts.add("\\s*:\\s*")
        if (commands.sayingWords.isNotEmpty()) {
            val alt = commands.sayingWords.joinToString("|") { Regex.escape(it) }
            parts.add("\\s+(?:$alt)\\s+")
        }
        return Regex(parts.joinToString("|"), RegexOption.IGNORE_CASE)
    }

    private fun isCjk(word: String): Boolean = word.any {
        it.code in 0x2E80..0x9FFF || it.code in 0xAC00..0xD7AF || it.code in 0x3040..0x30FF
    }

    private fun containsPackWord(text: String, word: String): Boolean {
        if (word.isEmpty()) return false
        if (isCjk(word)) return text.contains(word)
        val regex = Regex(
            "(?<![\\p{L}\\p{N}])" + Regex.escape(word) + "(?![\\p{L}\\p{N}])",
            RegexOption.IGNORE_CASE
        )
        return regex.containsMatchIn(text)
    }

    private fun removePackWord(text: String, word: String): String {
        if (word.isEmpty()) return text
        if (isCjk(word)) return text.replace(word, " ")
        val regex = Regex(
            "(?<![\\p{L}\\p{N}])" + Regex.escape(word) + "(?![\\p{L}\\p{N}])",
            RegexOption.IGNORE_CASE
        )
        return regex.replace(text, " ")
    }

    /** Retire un suffixe datif du dernier mot (« Emre'ye » → « Emre », « Ayşe'ye » → « Ayşe »). */
    private fun stripPackDative(raw: String, suffixes: List<String>): String {
        val t = raw.trim()
        if (suffixes.isEmpty() || t.isEmpty()) return t
        val parts = t.split(Regex("\\s+")).toMutableList()
        if (parts.isEmpty()) return t
        val last = parts.last()
        for (suffix in suffixes.sortedByDescending { it.length }) {
            if (suffix.isEmpty()) continue
            if (last.length > suffix.length + 1 && last.lowercase(Locale.ROOT).endsWith(suffix.lowercase(Locale.ROOT))) {
                val stem = last.substring(0, last.length - suffix.length).trimEnd('\'', '’')
                if (stem.isNotEmpty()) {
                    parts[parts.lastIndex] = stem
                    return parts.joinToString(" ")
                }
            }
        }
        return t
    }
}
