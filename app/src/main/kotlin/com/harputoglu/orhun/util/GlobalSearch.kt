package com.harputoglu.orhun.util

import java.text.Normalizer
import java.util.Locale

/** Élément indexable pour la recherche locale globale. */
data class SearchItem(
    val type: String,
    val title: String,
    val body: String = "",
    val meta: String = ""
)

/** Résultat de recherche locale avec extrait autour du terme trouvé. */
data class SearchHit(
    val type: String,
    val title: String,
    val snippet: String,
    val meta: String = "",
    val score: Int = 0
)

/**
 * Recherche locale globale : notes, documents, historique, commandes, scénarios,
 * traductions, contacts et fichiers. Fonctions pures, testées en JVM.
 */
object GlobalSearch {
    const val TYPE_NOTES = "notes"
    const val TYPE_DOCUMENTS = "documents"
    const val TYPE_CHATS = "chats"
    const val TYPE_COMMANDS = "commands"
    const val TYPE_SCENARIOS = "scenarios"
    const val TYPE_TRANSLATIONS = "translations"
    const val TYPE_CONTACTS = "contacts"
    const val TYPE_FILES = "files"

    val TYPE_ORDER = listOf(
        TYPE_NOTES, TYPE_DOCUMENTS, TYPE_CHATS, TYPE_COMMANDS, TYPE_SCENARIOS,
        TYPE_TRANSLATIONS, TYPE_CONTACTS, TYPE_FILES
    )

    fun normalize(value: String): String =
        Normalizer.normalize(value.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .replace('ı', 'i')
            .replace('ß', 's')
            .trim()

    /**
     * Filtre [items] pour [query] (insensible à la casse et aux accents, tous les mots
     * doivent apparaître dans le titre ou le corps) et garde [perType] résultats par type.
     */
    fun search(items: List<SearchItem>, query: String, perType: Int = 5): List<SearchHit> {
        val q = normalize(query)
        if (q.isEmpty() || perType <= 0) return emptyList()
        val words = q.split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return emptyList()
        val hits = ArrayList<SearchHit>()
        for (item in items) {
            val titleNorm = normalize(item.title)
            val bodyNorm = normalize(item.body)
            val metaNorm = normalize(item.meta)
            val all = "$titleNorm $bodyNorm $metaNorm"
            if (!words.all { all.contains(it) }) continue
            var score = 0
            if (titleNorm == q) score += 100
            else if (titleNorm.startsWith(q)) score += 60
            else if (titleNorm.contains(q)) score += 40
            if (bodyNorm.contains(q)) score += 10
            val snippetSource = item.body.ifBlank { item.title }
            hits.add(
                SearchHit(
                    type = item.type,
                    title = item.title.ifBlank { "(sans titre)" },
                    snippet = snippet(snippetSource, query),
                    meta = item.meta,
                    score = score
                )
            )
        }
        return hits
            .sortedWith(compareByDescending<SearchHit> { it.score }.thenBy { it.title.lowercase(Locale.ROOT) })
            .groupBy { it.type }
            .flatMap { (_, list) -> list.take(perType) }
            .sortedBy { TYPE_ORDER.indexOf(it.type).let { i -> if (i < 0) TYPE_ORDER.size else i } }
    }

    /** Extrait court autour de la première occurrence de [query] (ou début du texte). */
    fun snippet(text: String, query: String, radius: Int = 45): String {
        val clean = text.replace(Regex("\\s+"), " ").trim()
        if (clean.isEmpty()) return ""
        if (clean.length <= radius * 2) return clean
        val q = query.trim()
        var index = if (q.isEmpty()) -1 else clean.lowercase(Locale.ROOT).indexOf(q.lowercase(Locale.ROOT))
        if (index < 0) {
            val qNorm = normalize(q)
            if (qNorm.isNotEmpty()) {
                // Recherche tolérante aux accents : compare caractère par caractère normalisé.
                val normText = normalize(clean)
                val pos = normText.indexOf(qNorm)
                if (pos >= 0) index = pos.coerceAtMost(clean.lastIndex)
            }
        }
        val start = if (index < 0) 0 else (index - radius).coerceAtLeast(0)
        val end = (start + radius * 2).coerceAtMost(clean.length)
        val prefix = if (start > 0) "…" else ""
        val suffix = if (end < clean.length) "…" else ""
        return prefix + clean.substring(start, end).trim() + suffix
    }

    /** Regroupe des résultats par type dans l'ordre d'affichage stable. */
    fun group(hits: List<SearchHit>): List<Pair<String, List<SearchHit>>> =
        hits.groupBy { it.type }
            .toList()
            .sortedBy { (type, _) -> TYPE_ORDER.indexOf(type).let { i -> if (i < 0) TYPE_ORDER.size else i } }
}
