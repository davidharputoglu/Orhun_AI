package com.harputoglu.orhun.util

/**
 * Remplissage de formulaire : champs {{nom}} ou [nom], réponses fournies
 * par l'utilisateur ou trouvées dans des documents (« clé: valeur »).
 * Fonctions pures, testées par FormFillerTest.
 */
object FormFiller {
    private val braceRegex = Regex("\\{\\{\\s*([^{}]+?)\\s*\\}\\}")
    private val bracketRegex = Regex("\\[\\s*([^\\[\\]]+?)\\s*\\]")

    /** Liste les champs du modèle, sans doublons (insensible à la casse), dans l'ordre d'apparition. */
    fun extractPlaceholders(template: String): List<String> {
        val found = ArrayList<Pair<Int, String>>()
        braceRegex.findAll(template).forEach { m ->
            val name = m.groupValues[1].trim()
            if (name.isNotEmpty()) found.add(m.range.first to name)
        }
        bracketRegex.findAll(template).forEach { m ->
            val name = m.groupValues[1].trim()
            if (name.isNotEmpty()) found.add(m.range.first to name)
        }
        val seen = LinkedHashMap<String, String>()
        found.sortedBy { it.first }.forEach { (_, name) ->
            val key = name.lowercase()
            if (!seen.containsKey(key)) seen[key] = name
        }
        return seen.values.toList()
    }

    /** Remplace les champs connus ; un champ sans réponse reste inchangé. */
    fun fill(template: String, answers: Map<String, String>): String {
        val lookup = HashMap<String, String>()
        answers.forEach { (key, value) -> lookup[key.trim().lowercase()] = value }
        var out = braceRegex.replace(template) { m ->
            val key = m.groupValues[1].trim().lowercase()
            lookup[key] ?: m.value
        }
        out = bracketRegex.replace(out) { m ->
            val key = m.groupValues[1].trim().lowercase()
            lookup[key] ?: m.value
        }
        return out
    }

    /**
     * Cherche les réponses dans des sources : chaque ligne « clé: valeur » ou
     * « clé = valeur ». Correspondance exacte d'abord, puis partielle.
     */
    fun autoAnswers(template: String, sources: List<String>): Map<String, String> {
        val placeholders = extractPlaceholders(template)
        if (placeholders.isEmpty()) return emptyMap()
        val pairs = ArrayList<Pair<String, String>>()
        for (line in sources.flatMap { it.lines() }) {
            val trimmed = line.trim()
            if (trimmed.isEmpty()) continue
            val sep = trimmed.indexOfFirst { it == ':' || it == '=' }
            if (sep <= 0) continue
            val key = trimmed.substring(0, sep).trim().lowercase()
            val value = trimmed.substring(sep + 1).trim()
            if (key.isNotEmpty() && value.isNotEmpty()) pairs.add(key to value)
        }
        val result = LinkedHashMap<String, String>()
        for (p in placeholders) {
            val k = p.lowercase()
            val exact = pairs.firstOrNull { it.first == k }
            val partial = if (k.length >= 2) {
                pairs.firstOrNull { it.first.contains(k) || k.contains(it.first) }
            } else null
            val match = exact ?: partial
            if (match != null) result[p] = match.second
        }
        return result
    }
}
