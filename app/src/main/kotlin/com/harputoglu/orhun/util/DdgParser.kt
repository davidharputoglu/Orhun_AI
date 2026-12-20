package com.harputoglu.orhun.util

import java.net.URLDecoder

/**
 * Parseur des résultats de html.duckduckgo.com (titre + URL).
 * Fonction pure, testée par DdgParserTest.
 */
object DdgParser {
    private val anchorRegex = Regex(
        "<a\\b([^>]*)>(.*?)</a>",
        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
    )
    private val hrefRegex = Regex("href\\s*=\\s*\"([^\"]+)\"", RegexOption.IGNORE_CASE)
    private val tagRegex = Regex("<[^>]+>")
    private val spaceRegex = Regex("\\s+")

    fun parse(html: String, limit: Int = 5): List<Pair<String, String>> {
        if (limit <= 0 || html.isBlank()) return emptyList()
        val result = ArrayList<Pair<String, String>>()
        val seen = HashSet<String>()
        for (match in anchorRegex.findAll(html)) {
            if (result.size >= limit) break
            val attrs = match.groupValues[1]
            if (!attrs.contains("result__a", ignoreCase = true)) continue
            val href = hrefRegex.find(attrs)?.groupValues?.getOrNull(1) ?: continue
            val url = decodeUrl(HtmlEntities.decode(href))
            if (url.isEmpty()) continue
            val title = HtmlEntities.decode(tagRegex.replace(match.groupValues[2], " "))
                .let { spaceRegex.replace(it, " ").trim() }
            if (title.isEmpty() || !seen.add(url)) continue
            result.add(title to url)
        }
        return result
    }

    /** Décode les redirections DuckDuckGo (/l/?uddg=...) et les URL relatives. */
    fun decodeUrl(raw: String): String {
        var url = raw.trim()
        val marker = url.indexOf("uddg=")
        if (marker >= 0) {
            val value = url.substring(marker + 5).substringBefore('&')
            url = runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)
        }
        url = HtmlEntities.decode(url).trim()
        return when {
            url.startsWith("//") -> "https:$url"
            url.startsWith("/") -> "https://duckduckgo.com$url"
            url.startsWith("http://") || url.startsWith("https://") -> url
            else -> ""
        }
    }
}
