package com.harputoglu.orhun.util

import java.text.Normalizer
import java.util.Locale

/** Résultat d'une commande personnalisée reconnue. */
data class CustomCommandMatch(val commandId: Long, val action: String)

/**
 * Commandes personnalisées : « quand je dis [phrase] alors faire [action] ».
 * Fonctions pures (sans Android), testées par CustomCommandEngineTest.
 */
object CustomCommandEngine {

    /** Minuscules, sans accents, sans ponctuation, espaces réduits. */
    fun normalize(text: String): String {
        val decomposed = Normalizer.normalize(text.lowercase(Locale.ROOT), Normalizer.Form.NFD)
        val stripped = decomposed
            .replace(Regex("\\p{M}+"), "")
            .replace('ı', 'i')
            .replace('ß', 's')
        return stripped
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    /** Découpe les phrases de déclenchement d'une commande (« ; » ou « | »). */
    fun phrases(raw: String): List<String> =
        raw.split(';', '|').map { it.trim() }.filter { it.isNotEmpty() }

    /**
     * Cherche la commande qui correspond à [input].
     * [commands] : couples (identifiant, phrases de déclenchement).
     * Une phrase terminée par « * » capture le reste de la demande (en texte normalisé),
     * à réutiliser avec [formatAction].
     */
    fun match(input: String, commands: List<Pair<Long, String>>): CustomCommandMatch? {
        val normInput = normalize(input)
        if (normInput.isEmpty()) return null
        val sorted = commands.sortedByDescending { it.second.length }
        for ((id, rawPhrases) in sorted) {
            for (phrase in phrases(rawPhrases)) {
                val wildcard = phrase.endsWith("*")
                val normPhrase = normalize(phrase.removeSuffix("*"))
                if (normPhrase.isEmpty()) continue
                if (!wildcard) {
                    if (normInput == normPhrase) return CustomCommandMatch(id, "")
                } else if (normInput == normPhrase || normInput.startsWith("$normPhrase ")) {
                    val captured = normInput.removePrefix(normPhrase).trim()
                    return CustomCommandMatch(id, captured)
                }
            }
        }
        return null
    }

    /**
     * Remplace « %s » par le texte capturé, puis les variables « {texte} » / « {text} »
     * par ce même texte et « {langue} » / « {language} » par la langue fournie.
     */
    fun formatAction(
        action: String,
        captured: String,
        text: String = captured,
        language: String = ""
    ): String = action
        .replace("%s", captured)
        .replace("{texte}", text)
        .replace("{text}", text)
        .replace("{langue}", language)
        .replace("{language}", language)

    /**
     * Export texte : une commande par ligne, « phrases;action ».
     * La phrase est mise entre guillemets (doublés à l'intérieur) si elle contient « ; » ou « " ».
     */
    fun exportCommands(commands: List<Pair<String, String>>): String =
        commands.joinToString("\n") { (phrase, action) ->
            val p = if (phrase.contains(';') || phrase.contains('"')) {
                "\"" + phrase.replace("\"", "\"\"") + "\""
            } else {
                phrase
            }
            "$p;$action"
        }

    /** Relit un texte d'export. Ignore les lignes vides, celles qui commencent par # et les lignes invalides. */
    fun parseImport(text: String): List<Pair<String, String>> {
        val result = ArrayList<Pair<String, String>>()
        for (rawLine in text.lines()) {
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            var phrase: String
            var action: String
            if (line.startsWith("\"")) {
                val sb = StringBuilder()
                var i = 1
                var closed = false
                while (i < line.length) {
                    val c = line[i]
                    if (c == '"') {
                        if (i + 1 < line.length && line[i + 1] == '"') {
                            sb.append('"')
                            i += 2
                            continue
                        }
                        closed = true
                        i++
                        break
                    }
                    sb.append(c)
                    i++
                }
                if (!closed) continue
                phrase = sb.toString().trim()
                action = line.substring(i).trim().removePrefix(";").trim()
            } else {
                val sep = line.indexOf(';')
                if (sep <= 0) continue
                phrase = line.substring(0, sep).trim()
                action = line.substring(sep + 1).trim()
            }
            if (phrase.isNotEmpty() && action.isNotEmpty()) result.add(phrase to action)
        }
        return result
    }
}
