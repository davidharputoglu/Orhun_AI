package com.harputoglu.orhun.util

import java.text.Normalizer
import java.util.Locale

/**
 * Analyse pure des commandes vocales ajoutées : alarme, police, clavier, permissions,
 * stockage, licence, dépôt GitHub et contribution. Testable sur JVM.
 */
object FinishAppsVoice {

    data class AlarmRequest(val hour: Int, val minute: Int) {
        fun label(): String = String.format(Locale.ROOT, "%02d:%02d", hour, minute)
    }

    private fun normalize(text: String): String {
        val lower = text.lowercase(Locale.ROOT).replace('’', '\'')
        val plain = Normalizer.normalize(lower, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
        return plain
            .replace('ı', 'i')
            .replace('ş', 's')
            .replace('ğ', 'g')
            .replace('ç', 'c')
            .replace('ö', 'o')
            .replace('ü', 'u')
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun adjustAmPm(hour: Int, ampm: String?): Int {
        if (ampm.isNullOrBlank()) return hour
        return when (ampm.lowercase(Locale.ROOT)) {
            "pm" -> if (hour < 12) hour + 12 else hour
            "am" -> if (hour == 12) 0 else hour
            else -> hour
        }
    }

    /** « mets une alarme à 7h30 », « set an alarm for 7:45 pm », « saat 7'ye alarm kur ». */
    fun parseAlarmCommand(text: String): AlarmRequest? {
        val flat = normalize(text)
        if (flat.isEmpty()) return null
        val hasAlarm = Regex("\\b(alarme|alarm|reveil|uyandir|uyandirma)\\b").containsMatchIn(flat)
        if (!hasAlarm) return null
        // 1) Heure explicite avec h ou deux-points : 7h, 7h30, 07:30, 7 h 05.
        Regex("(?<!\\d)(\\d{1,2})\\s*(?:h\\s*(\\d{0,2})|:\\s*(\\d{2}))\\s*(am|pm)?(?!\\d)").find(flat)?.let { m ->
            val hour = m.groupValues[1].toIntOrNull() ?: return null
            val minute = (m.groupValues[2].ifEmpty { m.groupValues[3] }).toIntOrNull() ?: 0
            val adjusted = adjustAmPm(hour, m.groupValues[4].ifEmpty { null })
            if (adjusted in 0..23 && minute in 0..59) return AlarmRequest(adjusted, minute)
            return null
        }
        // 2) « 7 heures », « for 7 hours », « 7 saat ».
        Regex("(?<!\\d)(\\d{1,2})\\s*(?:heures?|hours?|saat)\\b\\s*(am|pm)?").find(flat)?.let { m ->
            val hour = adjustAmPm(m.groupValues[1].toIntOrNull() ?: return null, m.groupValues[2].ifEmpty { null })
            if (hour in 0..23) return AlarmRequest(hour, 0)
            return null
        }
        // 3) Turc « saat 7 », « saat 7'ye ».
        Regex("\\bsaat\\s*(\\d{1,2})(?:'?[a-z]{1,2})?\\b").find(flat)?.let { m ->
            val hour = m.groupValues[1].toIntOrNull() ?: return null
            if (hour in 0..23) return AlarmRequest(hour, 0)
            return null
        }
        // 4) « alarme à 7 », « alarm at 7 pm ».
        Regex("\\b(?:a|at|pour|for|vers)\\s+(\\d{1,2})\\s*(am|pm)?\\b").find(flat)?.let { m ->
            val base = m.groupValues[1].toIntOrNull() ?: return null
            val hour = adjustAmPm(base, m.groupValues[2].ifEmpty { null })
            if (hour in 0..23) return AlarmRequest(hour, 0)
            return null
        }
        return null
    }

    private val fontKeywords = listOf(
        "police", "font", "ecriture", "yazi tipi", "yazi stili", "tipografi"
    )
    private val changeVerbs = listOf(
        "change", "changer", "mets", "met", "mettre", "passe", "utilise", "utiliser",
        "set", "switch", "use", "apply", "yap", "degistir", "kullan", "sec", "choisis"
    )

    /** Vrai si la phrase demande un changement de police. */
    fun isFontCommand(text: String): Boolean {
        val flat = normalize(text)
        return fontKeywords.any { flat.contains(it) } && changeVerbs.any { Regex("\\b${Regex.escape(it)}\\b").containsMatchIn(flat) }
    }

    /** Identifiant [Fonts.OPTIONS] correspondant à la police citée, ou null. */
    fun matchFontId(text: String): String? {
        val flat = normalize(text)
        if (flat.isEmpty()) return null
        val aliases: List<Pair<String, List<String>>> = listOf(
            "orkhon" to listOf("orkhon", "orhon", "orkhon runes", "runes", "runique", "turk bitig", "yenisei"),
            "yenisei" to listOf("yenisei"),
            "latin_classical" to listOf("latin classical", "garamond", "eb garamond"),
            "monospace" to listOf("monospace", "mono"),
            "serif" to listOf("noto serif", "serif"),
            "noto_sans_arabic" to listOf("arabe", "arabic", "arap"),
            "noto_tr" to listOf("turkish", "turc", "turkce", "turkiye"),
            "noto_az" to listOf("azerbaijani", "azeri", "azerbaycan"),
            "noto_kk" to listOf("kazakh", "kazak", "kazakca"),
            "noto_uz" to listOf("uzbek", "ouzbek", "ozbek", "ozbekce"),
            "noto_tk" to listOf("turkmen", "turkmene", "turkmenistan"),
            "noto_ky" to listOf("kyrgyz", "kirghize", "kirgiz", "kirgizca"),
            "noto_tt" to listOf("tatar", "tatarca"),
            "open_sans" to listOf("open sans"),
            "montserrat" to listOf("montserrat"),
            "lato" to listOf("lato"),
            "noto_sans" to listOf("noto sans"),
            "system" to listOf("roboto", "systeme", "system", "defaut", "default"),
            "custom" to listOf("personnalisee", "personnalise", "custom", "importee")
        )
        for ((id, words) in aliases) {
            if (words.any { w -> Regex("\\b${Regex.escape(w)}\\b").containsMatchIn(flat) }) return id
        }
        return null
    }

    /** « active le clavier AI », « ouvre les réglages du clavier », « keyboard settings ». */
    fun isKeyboardCommand(text: String): Boolean {
        val flat = normalize(text)
        val scope = Regex("\\b(clavier|keyboard|klavye)\\b").containsMatchIn(flat)
        if (!scope) return false
        val action = Regex("\\b(active|activer|ouvre|ouvrir|open|enable|reglages?|settings?|parametres?|ayar|ac|ai|iah)\\b")
            .containsMatchIn(flat)
        return action && !Regex("\\b(screenshot|capture|photo|image)\\b").containsMatchIn(flat)
    }

    fun isPermissionListCommand(text: String): Boolean {
        val flat = normalize(text)
        val scope = Regex("\\b(permissions?|autorisations?|izin[a-z]*)\\b").containsMatchIn(flat)
        if (!scope) return false
        return Regex("\\b(montre|affiche|liste|quelles|quels|voir|show|list|display|view|goster|gosterir|neler)\\b")
            .containsMatchIn(flat) || flat.contains("permissions accordees")
    }

    fun isStorageCommand(text: String): Boolean {
        val flat = normalize(text)
        val scope = Regex("\\b(stockage|storage|espace|depolama|alan)\\b").containsMatchIn(flat)
        if (!scope) return false
        if (isMoveToSdCommand(text)) return false
        return Regex("\\b(montre|affiche|espace|utilise|utilisee|disponible|libre|show|space|used|free|goster|alan|kullanilan)\\b")
            .containsMatchIn(flat)
    }

    fun isMoveToSdCommand(text: String): Boolean {
        val flat = normalize(text)
        val sd = Regex("\\b(sd|micro sd|microsd|carte sd|carte memoire|memory card)\\b").containsMatchIn(flat)
        if (!sd) return false
        return Regex("\\b(deplace|deplacer|move|transferer|transfer|migrer|migrate|tas[iy]|tasi|kopyala|copy)\\b")
            .containsMatchIn(flat)
    }

    fun isLicenseCommand(text: String): Boolean {
        val flat = normalize(text)
        val scope = Regex("\\b(licence|license|lisans|gpl)\\b").containsMatchIn(flat)
        if (!scope) return false
        return Regex("\\b(montre|affiche|quelle|quel|voir|show|display|view|what|goster|nedir)\\b").containsMatchIn(flat) ||
            flat in setOf("licence", "license", "lisans")
    }

    fun isGithubCommand(text: String): Boolean {
        val flat = normalize(text)
        val scope = Regex("\\b(github|depot|repo|repository|deposu)\\b").containsMatchIn(flat)
        if (!scope) return false
        return Regex("\\b(ouvre|ouvrir|open|lance|montre|show|va sur|go to|ac|goster)\\b").containsMatchIn(flat)
    }

    fun isContributeCommand(text: String): Boolean {
        val flat = normalize(text)
        return Regex("\\b(contribuer|contribution|contribue|contribute|contributing|katkida|katki)\\b").containsMatchIn(flat)
    }

    /**
     * Vrai si la phrase demande à Orhun de se fermer lui-même (et non de fermer une autre application).
     * Exemples : « ferme-toi », « cache-toi », « arrête-toi », « close yourself », « kendini kapat ».
     */
    fun isSelfCloseCommand(text: String): Boolean {
        val flat = normalize(text)
            .replace('-', ' ')
            .replace('\'', ' ')
            .replace(Regex("[^a-z0-9 ]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (flat.isEmpty()) return false
        val exact = setOf(
            "ferme toi", "ferme orhun", "ferme l assistant", "ferme assistant",
            "ferme le robot", "ferme robot", "cache toi", "masque toi",
            "masque le robot", "cache le robot", "arrete toi", "arrete orhun",
            "desactive toi", "desactive", "desactive orhun", "eteins toi", "coupe toi",
            "quitte", "quitte orhun", "desactive l ecoute", "arrete l ecoute",
            "coupe le micro", "desactive le micro", "desactive le mot d activation",
            "desactive le wake word", "au revoir orhun", "bonne nuit orhun",
            "close yourself", "close orhun", "close assistant", "hide yourself",
            "hide robot", "hide the robot", "stop yourself", "stop listening",
            "disable wake word", "turn off wake word", "quit", "exit", "shutdown",
            "turn off orhun", "kendini kapat", "kapan", "gizlen", "orhunu kapat", "uyu",
            "dinlemeyi kapat", "mikrofonu kapat"
        )
        if (flat in exact) return true
        return Regex("\\b(ferme toi|cache toi|masque toi|arrete toi|desactive toi|eteins toi|close yourself|hide yourself|kendini kapat|gizlen)\\b").containsMatchIn(flat) ||
            Regex("\\b(ferme|close|arrete|eteins|desactive|coupe|disable|hide|kapat|stop|turn off)\\s+(orhun|l assistant|assistant|le robot|robot|l ecoute|le micro|le mot d activation|wake word|micro|listening|dinlemeyi|mikrofonu)\\b").containsMatchIn(flat) ||
            Regex("^(peux tu|est ce que tu peux|tu peux)\\s+(te fermer|t arreter|te cacher|te desactiver|te masquer|te couper)\\b").containsMatchIn(flat)
    }
}
