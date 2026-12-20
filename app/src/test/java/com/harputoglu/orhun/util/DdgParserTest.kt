package com.harputoglu.orhun.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DdgParserTest {

    private val html = """
        <div class="result">
          <a rel="nofollow" class="result__a" href="//duckduckgo.com/l/?uddg=https%3A%2F%2Fexample.com%2Fpage%3Fx%3D1%26y%3D2&amp;rut=abc">Titre <b>important</b></a>
        </div>
        <a class="other" href="https://ignored.example">Ignoré</a>
        <div class="result">
          <a href="https://direct.example/page" class="result__a extra">Direct &amp; simple</a>
        </div>
        <a class="result__a" href="https://direct.example/page">Doublon</a>
    """.trimIndent()

    @Test
    fun parsesResultAnchors() {
        val results = DdgParser.parse(html)
        assertEquals(2, results.size)
        assertEquals("Titre important", results[0].first)
        assertEquals("https://example.com/page?x=1&y=2", results[0].second)
        assertEquals("Direct & simple", results[1].first)
        assertEquals("https://direct.example/page", results[1].second)
    }

    @Test
    fun ignoresNonResultLinks() {
        val results = DdgParser.parse(html)
        assertTrue(results.none { it.second.contains("ignored.example") })
        assertTrue(results.none { it.first == "Ignoré" })
    }

    @Test
    fun removesDuplicateUrls() {
        val results = DdgParser.parse(html)
        assertEquals(1, results.count { it.second == "https://direct.example/page" })
    }

    @Test
    fun respectsLimitAndEmptyInput() {
        assertEquals(1, DdgParser.parse(html, limit = 1).size)
        assertTrue(DdgParser.parse("", 5).isEmpty())
        assertTrue(DdgParser.parse("<html></html>", 5).isEmpty())
        assertTrue(DdgParser.parse(html, 0).isEmpty())
    }

    @Test
    fun decodesRedirectUrls() {
        assertEquals(
            "https://example.org/a b",
            DdgParser.decodeUrl("//duckduckgo.com/l/?uddg=https%3A%2F%2Fexample.org%2Fa%20b&rut=1")
        )
        assertEquals("https://plain.example/", DdgParser.decodeUrl("https://plain.example/"))
        assertEquals("https://duckduckgo.com/html/", DdgParser.decodeUrl("/html/"))
        assertEquals("", DdgParser.decodeUrl("javascript:alert(1)"))
    }

    @Test
    fun handlesSingleQuotedAttributeOrderAndEntities() {
        val custom = """<a class="result__a" href="https://a.test/?q=1&amp;r=2">R&#233;sultat</a>"""
        val results = DdgParser.parse(custom)
        assertEquals(1, results.size)
        assertEquals("Résultat", results[0].first)
        assertEquals("https://a.test/?q=1&r=2", results[0].second)
    }
}
