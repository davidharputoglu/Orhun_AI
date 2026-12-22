package com.harputoglu.orhun.util

/** Un article d'actualité : titre et lien. */
data class NewsItem(val title: String, val link: String)

/** Décodage des entités HTML/XML les plus courantes (fonction pure). */
object HtmlEntities {
    private val hexRegex = Regex("&#x([0-9a-fA-F]+);")
    private val decRegex = Regex("&#(\\d+);")

    fun decode(text: String): String {
        var s = text
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&#39;", "'")
            .replace("&nbsp;", " ")
        s = hexRegex.replace(s) { m -> codePoint(m.groupValues[1].toIntOrNull(16)) }
        s = decRegex.replace(s) { m -> codePoint(m.groupValues[1].toIntOrNull()) }
        // Dernier, pour que « &amp;lt; » donne bien « &lt; ».
        s = s.replace("&amp;", "&")
        return s
    }

    private fun codePoint(cp: Int?): String =
        if (cp == null || cp <= 0 || cp > 0x10FFFF) "" else String(Character.toChars(cp))
}

/** Parseur RSS 2.0 minimal (titres + liens). Fonction pure, testée par RssParserTest. */
object RssParser {
    private val itemRegex = Regex(
        "<item\\b[^>]*>(.*?)</item>",
        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
    )
    private val titleRegex = Regex(
        "<title\\b[^>]*>(.*?)</title>",
        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
    )
    private val linkRegex = Regex(
        "<link\\b[^>]*>(.*?)</link>",
        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
    )
    private val tagRegex = Regex("<[^>]+>")
    private val spaceRegex = Regex("\\s+")

    fun parse(xml: String, limit: Int = 5): List<NewsItem> {
        if (limit <= 0 || xml.isBlank()) return emptyList()
        val result = ArrayList<NewsItem>()
        for (match in itemRegex.findAll(xml)) {
            val block = match.groupValues[1]
            val title = clean(titleRegex.find(block)?.groupValues?.getOrNull(1) ?: "")
            val link = clean(linkRegex.find(block)?.groupValues?.getOrNull(1) ?: "")
            if (title.isNotEmpty()) {
                result.add(NewsItem(title, link))
                if (result.size >= limit) break
            }
        }
        return result
    }

    private fun clean(raw: String): String {
        var s = raw.trim()
        if (s.startsWith("<![CDATA[") && s.endsWith("]]>")) {
            s = s.removePrefix("<![CDATA[").removeSuffix("]]>")
        }
        s = tagRegex.replace(s, " ")
        s = HtmlEntities.decode(s)
        s = spaceRegex.replace(s, " ").trim()
        return s
    }
}
