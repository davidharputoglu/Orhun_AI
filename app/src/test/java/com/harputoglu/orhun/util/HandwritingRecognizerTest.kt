package com.harputoglu.orhun.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class HandwritingRecognizerTest {

    private fun line(x1: Float, y1: Float, x2: Float, y2: Float, n: Int = 20): List<Pair<Float, Float>> =
        (0..n).map { i ->
            val t = i.toFloat() / n
            (x1 + (x2 - x1) * t) to (y1 + (y2 - y1) * t)
        }

    private fun ellipse(cx: Float, cy: Float, rx: Float, ry: Float, n: Int = 40): List<Pair<Float, Float>> =
        (0..n).map { i ->
            val a = i.toFloat() / n * 2f * PI.toFloat()
            (cx + rx * cos(a)) to (cy + ry * sin(a))
        }

    @Test
    fun recognizesLetterX() {
        val strokes = listOf(line(100f, 100f, 400f, 500f), line(400f, 100f, 100f, 500f))
        val result = HandwritingRecognizer.recognizeBest(strokes)
        assertEquals("X", result)
    }

    @Test
    fun recognizesLetterT() {
        val strokes = listOf(line(50f, 80f, 450f, 80f), line(250f, 80f, 250f, 520f))
        val result = HandwritingRecognizer.recognizeBest(strokes)
        assertTrue("Résultat inattendu: $result", result == "T" || result == "7")
    }

    @Test
    fun recognizesLetterA() {
        val strokes = listOf(
            line(40f, 520f, 250f, 60f),
            line(250f, 60f, 460f, 520f),
            line(130f, 360f, 370f, 360f)
        )
        val result = HandwritingRecognizer.recognizeBest(strokes)
        assertEquals("A", result)
    }

    @Test
    fun recognizesZeroOrLetterO() {
        val strokes = listOf(ellipse(250f, 300f, 120f, 210f))
        val candidates = HandwritingRecognizer.recognize(strokes, 3).map { it.text }
        assertTrue("Candidats: $candidates", candidates.contains("O") || candidates.contains("0"))
    }

    @Test
    fun recognizesDigitEight() {
        val strokes = listOf(
            ellipse(250f, 190f, 95f, 90f),
            ellipse(250f, 400f, 120f, 100f)
        )
        val candidates = HandwritingRecognizer.recognize(strokes, 3).map { it.text }
        assertTrue("Candidats: $candidates", candidates.contains("8") || candidates.contains("B"))
    }

    @Test
    fun segmentsTwoCharactersWrittenSideBySide() {
        // A dessiné entre x=40 et 300, puis T entre x=450 et 700.
        val a = listOf(
            line(40f, 520f, 170f, 60f),
            line(170f, 60f, 300f, 520f),
            line(105f, 360f, 235f, 360f)
        )
        val t = listOf(line(450f, 80f, 700f, 80f), line(575f, 80f, 575f, 520f))
        val groups = HandwritingRecognizer.segmentStrokes(a + t)
        assertEquals(2, groups.size)
        assertEquals(3, groups[0].size)
        assertEquals(2, groups[1].size)
    }

    @Test
    fun strokesOfOneCharacterStayInOneGroup() {
        val x = listOf(line(100f, 100f, 400f, 500f), line(400f, 100f, 100f, 500f))
        assertEquals(1, HandwritingRecognizer.segmentStrokes(x).size)
        assertTrue(HandwritingRecognizer.segmentStrokes(emptyList()).isEmpty())
        assertTrue(HandwritingRecognizer.segmentStrokes(listOf(emptyList())).isEmpty())
        assertTrue(HandwritingRecognizer.recognizeLine(emptyList()).isEmpty())
    }

    @Test
    fun recognizesLineOfSeveralCharacters() {
        val a = listOf(
            line(40f, 520f, 170f, 60f),
            line(170f, 60f, 300f, 520f),
            line(105f, 360f, 235f, 360f)
        )
        val t = listOf(line(450f, 80f, 700f, 80f), line(575f, 80f, 575f, 520f))
        val text = HandwritingRecognizer.recognizeLine(a + t)
        assertEquals(2, text.length)
        assertTrue("Texte: $text", text.startsWith("a"))
        assertTrue("Texte: $text", text[1] == 't' || text[1] == '7')
        val upper = HandwritingRecognizer.recognizeLine(a + t, lowercase = false)
        assertEquals(text.uppercase(), upper)
        assertEquals(2, HandwritingRecognizer.recognizeLineDetailed(a + t).size)
    }

    @Test
    fun emptyOrTinyStrokeGivesNull() {
        assertEquals(null, HandwritingRecognizer.recognizeBest(emptyList()))
        assertEquals(null, HandwritingRecognizer.recognizeBest(listOf(listOf(10f to 10f))))
        assertNotNull(HandwritingRecognizer.recognizeBest(listOf(line(0f, 0f, 0f, 100f))))
    }

    @Test
    fun recognizesLowercaseO() {
        val strokes = listOf(ellipse(0.5f * 200f, 0.62f * 300f, 0.26f * 200f, 0.32f * 300f))
        val candidates = HandwritingRecognizer.recognize(strokes, 3, lowercase = true).map { it.text }
        assertTrue("Candidats: $candidates", candidates.contains("o"))
        assertEquals("o", HandwritingRecognizer.recognizeBest(strokes, lowercase = true))
    }

    @Test
    fun recognizesLowercaseA() {
        val strokes = listOf(
            ellipse(0.48f * 200f, 0.6f * 300f, 0.26f * 200f, 0.3f * 300f),
            line(0.74f * 200f, 0.36f * 300f, 0.74f * 200f, 0.94f * 300f)
        )
        val candidates = HandwritingRecognizer.recognize(strokes, 3, lowercase = true).map { it.text }
        assertTrue("Candidats: $candidates", candidates.contains("a"))
    }

    @Test
    fun lowercaseModeStillAcceptsUppercaseShapesAsLowercase() {
        val strokes = listOf(line(100f, 100f, 400f, 500f), line(400f, 100f, 100f, 500f))
        val result = HandwritingRecognizer.recognizeBest(strokes, lowercase = true)
        assertEquals("x", result)
    }
}
