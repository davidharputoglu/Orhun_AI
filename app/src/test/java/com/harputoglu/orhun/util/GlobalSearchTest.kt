package com.harputoglu.orhun.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GlobalSearchTest {

    @Test
    fun searchMatchesCaseAndAccentsInsensitive() {
        val items = listOf(
            SearchItem(GlobalSearch.TYPE_NOTES, "Été à Çağla", "note sur la plage"),
            SearchItem(GlobalSearch.TYPE_NOTES, "Travail", "réunion lundi"),
            SearchItem(GlobalSearch.TYPE_DOCUMENTS, "Lettre", "bonjour Çağla")
        )
        val hits = GlobalSearch.search(items, "cagla")
        assertEquals(2, hits.size)
        assertTrue(hits.all { it.title.contains("Çağla") || it.snippet.contains("Çağla") })
    }

    @Test
    fun searchRequiresAllWords() {
        val items = listOf(
            SearchItem(GlobalSearch.TYPE_NOTES, "Courses", "acheter pain et lait"),
            SearchItem(GlobalSearch.TYPE_NOTES, "Courses", "acheter du pain")
        )
        val hits = GlobalSearch.search(items, "acheter lait")
        assertEquals(1, hits.size)
        assertTrue(hits[0].snippet.contains("lait"))
    }

    @Test
    fun searchLimitsPerTypeAndKeepsOrder() {
        val items = (1..10).map { SearchItem(GlobalSearch.TYPE_NOTES, "Note $it", "texte commun") } +
            listOf(SearchItem(GlobalSearch.TYPE_DOCUMENTS, "Doc commun", "texte commun"))
        val hits = GlobalSearch.search(items, "commun", perType = 3)
        assertEquals(3, hits.count { it.type == GlobalSearch.TYPE_NOTES })
        assertEquals(1, hits.count { it.type == GlobalSearch.TYPE_DOCUMENTS })
        assertEquals(GlobalSearch.TYPE_NOTES, hits.first().type)
    }

    @Test
    fun emptyQueryReturnsEmpty() {
        val items = listOf(SearchItem(GlobalSearch.TYPE_NOTES, "Note", "contenu"))
        assertTrue(GlobalSearch.search(items, "   ").isEmpty())
        assertTrue(GlobalSearch.search(items, "note", perType = 0).isEmpty())
    }

    @Test
    fun snippetCentersOnQueryAndAddsEllipsis() {
        val text = "a".repeat(100) + " cible " + "b".repeat(100)
        val snip = GlobalSearch.snippet(text, "cible", radius = 10)
        assertTrue(snip.contains("cible"))
        assertTrue(snip.startsWith("…"))
        assertTrue(snip.endsWith("…"))
    }

    @Test
    fun groupFollowsDisplayOrder() {
        val hits = listOf(
            SearchHit(GlobalSearch.TYPE_FILES, "f", ""),
            SearchHit(GlobalSearch.TYPE_NOTES, "n", ""),
            SearchHit(GlobalSearch.TYPE_NOTES, "n2", "")
        )
        val groups = GlobalSearch.group(hits)
        assertEquals(listOf(GlobalSearch.TYPE_NOTES, GlobalSearch.TYPE_FILES), groups.map { it.first })
        assertEquals(2, groups.first().second.size)
    }
}
