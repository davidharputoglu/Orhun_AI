package com.harputoglu.orhun.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RssParserTest {

    private val rss = """
        <?xml version="1.0" encoding="UTF-8"?>
        <rss version="2.0"><channel>
        <title>Flux</title>
        <item><title><![CDATA[Bonjour & bienvenue]]></title><link>https://example.com/1</link></item>
        <item><title>Deuxième &amp; article</title><link>https://example.com/2?a=1&amp;b=2</link></item>
        <item><title>  Troisième
            article  </title><link>https://example.com/3</link></item>
        <item><link>https://example.com/sans-titre</link></item>
        </channel></rss>
    """.trimIndent()

    @Test
    fun parsesTitlesAndLinksInOrder() {
        val items = RssParser.parse(rss, limit = 10)
        assertEquals(3, items.size)
        assertEquals("Bonjour & bienvenue", items[0].title)
        assertEquals("https://example.com/1", items[0].link)
        assertEquals("https://example.com/2?a=1&b=2", items[1].link)
        assertEquals("Troisième article", items[2].title)
    }

    @Test
    fun decodesEntitiesInTitle() {
        val items = RssParser.parse(rss, limit = 10)
        assertEquals("Deuxième & article", items[1].title)
    }

    @Test
    fun skipsItemsWithoutTitle() {
        val items = RssParser.parse(rss, limit = 10)
        assertTrue(items.none { it.link.contains("sans-titre") })
    }

    @Test
    fun respectsLimit() {
        assertEquals(2, RssParser.parse(rss, limit = 2).size)
        assertEquals(1, RssParser.parse(rss, limit = 1).size)
    }

    @Test
    fun emptyOrZeroLimitGivesEmptyList() {
        assertTrue(RssParser.parse("", 5).isEmpty())
        assertTrue(RssParser.parse(rss, 0).isEmpty())
        assertTrue(RssParser.parse("<rss></rss>", 5).isEmpty())
    }

    @Test
    fun stripsHtmlTagsInsideTitle() {
        val xml = "<item><title>Un <b>titre</b> fort</title><link>https://x.test</link></item>"
        val items = RssParser.parse(xml, 5)
        assertEquals(1, items.size)
        assertEquals("Un titre fort", items[0].title)
    }

    @Test
    fun decodesNumericAndNestedEntities() {
        assertEquals("L'été", HtmlEntities.decode("L&#39;&#xE9;t&#233;"))
        assertEquals("&lt;b&gt;", HtmlEntities.decode("&amp;lt;b&amp;gt;"))
        assertEquals("a < b > c", HtmlEntities.decode("a &lt; b &gt; c"))
        assertEquals("\"citation\"", HtmlEntities.decode("&quot;citation&quot;"))
    }
}
