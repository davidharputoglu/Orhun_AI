package com.harputoglu.orhun.net

import com.harputoglu.orhun.util.NewsItem
import com.harputoglu.orhun.util.RssParser

/** Actualités : flux RSS de Google News, selon la langue. */
object NewsClient {
    fun top(language: String = "fr", limit: Int = 5): List<NewsItem> {
        val url = when (language.lowercase()) {
            "en" -> "https://news.google.com/rss?hl=en-US&gl=US&ceid=US:en"
            "tr" -> "https://news.google.com/rss?hl=tr&gl=TR&ceid=TR:tr"
            "es" -> "https://news.google.com/rss?hl=es&gl=ES&ceid=ES:es"
            "de" -> "https://news.google.com/rss?hl=de&gl=DE&ceid=DE:de"
            else -> "https://news.google.com/rss?hl=fr&gl=FR&ceid=FR:fr"
        }
        val xml = Http.get(url) ?: return emptyList()
        return RssParser.parse(xml, limit)
    }
}
