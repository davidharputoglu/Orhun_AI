package com.harputoglu.orhun.util

/**
 * Analyse pure des commandes d'action précise dans YouTube et Spotify.
 * Exemples : « ouvre YouTube et mets cette vidéo », « playlist jazz sur Spotify »,
 * « open YouTube and play lofi », « cherche musique turque sur YouTube ».
 */
object PreciseAppCommand {

    enum class Target { YOUTUBE, SPOTIFY }

    data class Result(val target: Target, val query: String)

    private val patterns: List<Pair<Target, Regex>> = listOf(
        Target.YOUTUBE to Regex(
            "^(?:ouvre|ouvrir|open|lance|lancer|aç)\\s+youtube\\s+(?:et\\s+(?:mets(?:[- ]moi)?|met|joue(?:[- ]moi)?|lance|cherche|trouve)|and\\s+(?:play|search(?:\\s+for)?|put|find)|ve\\s+(?:oynat|çal|ara))\\s+(.+)$",
            RegexOption.IGNORE_CASE
        ),
        Target.YOUTUBE to Regex(
            "^(?:cherche|recherche|search|trouve)\\s+(.+?)\\s+(?:sur|on)\\s+youtube$",
            RegexOption.IGNORE_CASE
        ),
        Target.YOUTUBE to Regex(
            "^(?:joue(?:[- ]moi)?|play|mets(?:[- ]moi)?)\\s+(.+?)\\s+(?:sur|on)\\s+youtube$",
            RegexOption.IGNORE_CASE
        ),
        Target.YOUTUBE to Regex(
            "^youtube\\s*[:\\-]?\\s*(?:cherche|recherche|search|play|joue)\\s+(.+)$",
            RegexOption.IGNORE_CASE
        ),
        Target.SPOTIFY to Regex(
            "^(?:ouvre|ouvrir|open|lance|lancer|aç)\\s+spotify\\s+(?:et\\s+(?:mets(?:[- ]moi)?|met|joue(?:[- ]moi)?|lance|cherche|trouve)|and\\s+(?:play|search(?:\\s+for)?|put|find)|ve\\s+(?:oynat|çal|ara))\\s+(.+)$",
            RegexOption.IGNORE_CASE
        ),
        Target.SPOTIFY to Regex(
            "^(?:mets(?:[- ]moi)?|met|joue(?:[- ]moi)?|lance|play)\\s+(?:la\\s+|ma\\s+|mon\\s+|une\\s+|the\\s+)?(?:playlist|musique|chanson|morceau|album|song|track)\\s+(.+?)\\s+(?:sur|on)\\s+spotify$",
            RegexOption.IGNORE_CASE
        ),
        Target.SPOTIFY to Regex(
            "^(?:playlist|musique|chanson)\\s+(.+?)\\s+(?:sur|on)\\s+spotify$",
            RegexOption.IGNORE_CASE
        ),
        Target.SPOTIFY to Regex(
            "^spotify\\s*[:\\-]?\\s*(?:cherche|recherche|search|play|joue)\\s+(.+)$",
            RegexOption.IGNORE_CASE
        ),
        Target.SPOTIFY to Regex(
            "^(?:joue(?:[- ]moi)?|play|mets(?:[- ]moi)?|met|lance)\\s+(.+?)\\s+(?:sur|on)\\s+spotify$",
            RegexOption.IGNORE_CASE
        )
    )

    fun parse(raw: String): Result? {
        val text = raw.trim().trimEnd('.', '!', '?', '…')
        if (text.isEmpty()) return null
        for ((target, regex) in patterns) {
            val match = regex.find(text) ?: continue
            var query = match.groupValues[1].trim().trim('"', '“', '”', '\'')
            query = query.replace(
                Regex("^(?:(?:la|le|les|ma|mon|mes|une|un|the|a)\\s+)", RegexOption.IGNORE_CASE),
                ""
            ).trim()
            if (query.isNotEmpty()) return Result(target, query)
        }
        return null
    }
}
