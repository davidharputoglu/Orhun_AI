package com.harputoglu.orhun.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RichTextTest {

    @Test
    fun plainTextWithoutMarkersIsUnchanged() {
        val doc = RichText.parse("Bonjour le monde")
        assertEquals("Bonjour le monde", doc.text)
        assertTrue(doc.spans.isEmpty())
        assertEquals("", RichText.plainText(""))
    }

    @Test
    fun boldSpanCoversTextWithoutMarkers() {
        val doc = RichText.parse("a **gras** b")
        assertEquals("a gras b", doc.text)
        assertEquals(listOf(RichSpan(2, 6, RichStyle.BOLD)), doc.spans)
    }

    @Test
    fun italicAndUnderlineSpans() {
        val doc = RichText.parse("*it* et __soul__")
        assertEquals("it et soul", doc.text)
        assertEquals(
            listOf(
                RichSpan(0, 2, RichStyle.ITALIC),
                RichSpan(6, 10, RichStyle.UNDERLINE)
            ),
            doc.spans
        )
    }

    @Test
    fun colorsAreDetectedAndClosed() {
        val doc = RichText.parse("{{r:rouge}} {{b:bleu}} {{g:vert}}")
        assertEquals("rouge bleu vert", doc.text)
        assertEquals(
            listOf(
                RichSpan(0, 5, RichStyle.RED),
                RichSpan(6, 10, RichStyle.BLUE),
                RichSpan(11, 15, RichStyle.GREEN)
            ),
            doc.spans
        )
    }

    @Test
    fun turquoiseAndAquamarineColorsAreDetected() {
        val doc = RichText.parse("{{t:turquoise}} {{a:aigue-marine}}")
        assertEquals("turquoise aigue-marine", doc.text)
        assertEquals(
            listOf(
                RichSpan(0, 9, RichStyle.TURQUOISE),
                RichSpan(10, 22, RichStyle.AQUAMARINE)
            ),
            doc.spans
        )
        assertEquals("x y", RichText.plainText("{{t:x}} {{a:y}}"))
    }

    @Test
    fun addedColorsAreDetectedAndClosed() {
        val doc = RichText.parse("{{or:orange}} {{vi:violet}} {{ro:rose}} {{ma:marron}} {{gr:gris}}")
        assertEquals("orange violet rose marron gris", doc.text)
        assertEquals(
            listOf(
                RichSpan(0, 6, RichStyle.ORANGE),
                RichSpan(7, 13, RichStyle.VIOLET),
                RichSpan(14, 18, RichStyle.ROSE),
                RichSpan(19, 25, RichStyle.BROWN),
                RichSpan(26, 30, RichStyle.GRAY)
            ),
            doc.spans
        )
    }

    @Test
    fun nestedStylesAreBothKept() {
        val doc = RichText.parse("**gras {{r:et *rouge*}}**")
        assertEquals("gras et rouge", doc.text)
        val styles = doc.spans.map { it.style to (it.start to it.end) }.toSet()
        assertEquals(
            setOf(
                RichStyle.BOLD to (0 to 13),
                RichStyle.RED to (5 to 13),
                RichStyle.ITALIC to (8 to 13)
            ),
            styles
        )
    }

    @Test
    fun unmatchedMarkersApplyToEndOfText() {
        val doc = RichText.parse("debut **fin")
        assertEquals("debut fin", doc.text)
        assertEquals(listOf(RichSpan(6, 9, RichStyle.BOLD)), doc.spans)
    }

    @Test
    fun strayColorCloseStaysLiteral() {
        val doc = RichText.parse("a }} b")
        assertEquals("a }} b", doc.text)
        assertTrue(doc.spans.isEmpty())
    }

    @Test
    fun plainTextRemovesMarkers() {
        assertEquals("Titre important", RichText.plainText("**Titre** {{r:important}}"))
        assertEquals("x y", RichText.plainText("__x__ *y*"))
    }

    @Test
    fun wrapSelectionSurroundsSelectedText() {
        val edit = RichText.wrapSelection("Bonjour monde", 8, 13, RichMarker.BOLD)
        assertEquals("Bonjour **monde**", edit.text)
        assertEquals(10, edit.selectionStart)
        assertEquals(15, edit.selectionEnd)
    }

    @Test
    fun wrapSelectionWithEmptySelectionInsertsEmptyPair() {
        val edit = RichText.wrapSelection("ab", 1, 1, RichMarker.RED)
        assertEquals("a{{r:}}b", edit.text)
        assertEquals(5, edit.selectionStart)
        assertEquals(5, edit.selectionEnd)
    }

    @Test
    fun wrapSelectionClampsOutOfRangeSelection() {
        val edit = RichText.wrapSelection("abc", -5, 99, RichMarker.ITALIC)
        assertEquals("*abc*", edit.text)
        assertEquals(1, edit.selectionStart)
        assertEquals(4, edit.selectionEnd)
    }

    @Test
    fun markersCanBeAppliedTwiceOnWrappedText() {
        val once = RichText.wrapSelection("texte", 0, 5, RichMarker.BOLD)
        val twice = RichText.wrapSelection(once.text, once.selectionStart, once.selectionEnd, RichMarker.ITALIC)
        assertEquals("***texte***", twice.text)
    }
}
