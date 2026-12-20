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
    fun emptyOrTinyStrokeGivesNull() {
        assertEquals(null, HandwritingRecognizer.recognizeBest(emptyList()))
        assertEquals(null, HandwritingRecognizer.recognizeBest(listOf(listOf(10f to 10f))))
        assertNotNull(HandwritingRecognizer.recognizeBest(listOf(line(0f, 0f, 0f, 100f))))
    }
}
