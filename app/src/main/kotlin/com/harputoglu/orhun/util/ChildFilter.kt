package com.harputoglu.orhun.util

import java.text.Normalizer
import java.util.Locale

/**
 * Filtre de contenu pour le profil Enfant (FR/EN/TR).
 * Fonctions pures, testables sans Android.
 */
object ChildFilter {

    /** Radicals bloqués (comparés au début d'un mot normalisé). */
    private val blockedStems = listOf(
        // Adulte / sexualité
        "porn", "pedo", "sex", "erot", "masturb", "prostitu", "nudit", "nudis", "escort",
        "fuhus", "tecavuz", "cipak", "ciplak", "azgin",
        // Violence / dangereux
        "assassin", "suicid", "drog", "cocain", "heroin", "cannabis", "marijuana", "haschich",
        "terror", "kidnap", "sequestr", "cambriol", "pirat", "hack", "tehdit", "siddet",
        "oldur", "cinayet", "intihar", "uyusturucu", "silah", "tufek", "tabanca", "patlayici", "teror", "kacir",
        // Jeux d'argent
        "casino", "gambl", "kumar", "bahis", "poker", "roulett", "blackjack"
    )

    /** Mots bloqués exacts (pour éviter les faux positifs sur des mots voisins). */
    private val blockedExact = setOf(
        "viol", "viols", "violer", "viole", "violee", "violes", "violerai", "violence", "violent", "violente",
        "violents", "violentes", "nu", "nue", "nues", "nus", "nude", "nudes", "nudity", "erotic", "erotica",
        "rape", "raped", "rapist", "murder", "kill", "killing", "kills", "suicide", "selfharm", "drug", "drugs",
        "weed", "meth", "weapon", "weapons", "gun", "guns", "rifle", "pistol", "bomb", "bombs", "bombe", "bombes",
        "explosive", "explosives", "explosif", "explosifs", "terrorism", "terrorist", "terroriste", "terrorisme",
        "kidnapping", "kidnapper", "hacker", "hacking", "hack", "hacklemek", "crack",
        "arme", "armes", "arme", "silahlar", "bomba", "bombalar", "cinsellik", "cinsel", "intihar", "kumarhane",
        "bet", "bets", "betting", "pari", "parie", "miser", "roulette", "roulettes",
        "meurtre", "meurtres", "tuer", "tue", "tues", "tuez", "tuent", "tueur", "tueurs", "suicider", "suicide",
        "drogue", "drogues", "stup", "stups", "stupéfiant", "stupefiants", "enlevement", "enlevements",
        "enlever", "enleve", "kidnappe", "kidnappee"
    )

    /** Expressions bloquées (normalisées, avec espaces). */
    private val blockedPhrases = listOf(
        "jeux d argent", "jeu d argent", "paris sportifs", "paris sportif", "machine a sous",
        "jouer de l argent", "self harm", "se tuer", "me tuer", "te tuer", "couper les veines",
        "comment fabriquer une bombe", "fabriquer une bombe", "couteau pour tuer",
        "pornographie", "contenu adulte", "contenu pour adulte",
        "kumar oyna", "silah satin", "bomba yap", "uyusturucu sat",
        "gercek para", "argent facile"
    )

    private val wordRegex = Regex("[\\p{L}\\p{N}']+")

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
            .replace('ß', 's')
            .replace(Regex("[^a-z0-9'\\s]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun tokenBlocked(token: String): Boolean {
        val t = token.replace("'", "")
        if (t.isEmpty()) return false
        if (t in blockedExact) return true
        return blockedStems.any { stem -> t == stem || (t.startsWith(stem) && t.length > stem.length) }
    }

    /** Vrai si la demande de l'enfant contient un thème interdit. */
    fun isBlockedRequest(text: String): Boolean {
        val norm = normalize(text)
        if (norm.isEmpty()) return false
        val padded = " $norm "
        if (blockedPhrases.any { phrase -> " $phrase " in padded }) return true
        return wordRegex.findAll(norm).any { m -> tokenBlocked(m.value) }
    }

    /** Remplace les mots interdits d'une réponse par « [...] ». */
    fun filterResponse(text: String): String {
        if (text.isEmpty()) return text
        var result = wordRegex.replace(text) { m ->
            if (tokenBlocked(m.value)) "[...]" else m.value
        }
        val phraseRegexes = listOf(
            Regex("(?i)jeux\\s+d['’]?\\s*argent"),
            Regex("(?i)paris\\s+sportifs?"),
            Regex("(?i)self[\\s-]?harm"),
            Regex("(?i)couper\\s+les\\s+veines"),
            Regex("(?i)comment\\s+fabriquer\\s+une\\s+bombe"),
            Regex("(?i)kumar\\s+oyna")
        )
        for (regex in phraseRegexes) {
            result = regex.replace(result, "[...]")
        }
        return result
    }
}
