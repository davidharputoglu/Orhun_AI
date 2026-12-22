package com.harputoglu.orhun.net

import com.harputoglu.orhun.util.DdgParser
import org.json.JSONArray

/** Recherche internet : DuckDuckGo (HTML léger), puis Wikipédia en repli. */
object WebSearchClient {
    fun search(query: String, limit: Int = 5): List<Pair<String, String>> {
        val q = query.trim()
        if (q.isEmpty() || limit <= 0) return emptyList()
        val html = Http.get("https://html.duckduckgo.com/html/?q=${Http.encode(q)}")
        val ddg = if (html != null) DdgParser.parse(html, limit) else emptyList()
        if (ddg.isNotEmpty()) return ddg
        return wikipedia(q, limit)
    }

    private fun wikipedia(query: String, limit: Int): List<Pair<String, String>> {
        val raw = Http.get(
            "https://fr.wikipedia.org/w/api.php?action=opensearch&search=${Http.encode(query)}" +
                "&limit=$limit&namespace=0&format=json"
        ) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            if (arr.length() < 4) return@runCatching emptyList<Pair<String, String>>()
            val titles = arr.optJSONArray(1) ?: JSONArray()
            val urls = arr.optJSONArray(3) ?: JSONArray()
            val count = minOf(titles.length(), urls.length(), limit)
            (0 until count).map { i -> titles.optString(i) to urls.optString(i) }
                .filter { it.first.isNotBlank() && it.second.isNotBlank() }
        }.getOrDefault(emptyList())
    }
}
