package com.harputoglu.orhun.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class HandwritingTurkicTest {

    private fun line(x1: Float, y1: Float, x2: Float, y2: Float, n: Int = 20): List<Pair<Float, Float>> =
        (0..n).map { i ->
            val t = i.toFloat() / n
            (x1 + (x2 - x1) * t) to (y1 + (y2 - y1) * t)
        }

    private fun poly(vararg pts: Pair<Float, Float>, steps: Int = 12): List<Pair<Float, Float>> {
        val out = ArrayList<Pair<Float, Float>>()
        for (i in 0 until pts.size - 1) {
            val seg = line(pts[i].first, pts[i].second, pts[i + 1].first, pts[i + 1].second, steps)
            if (i == 0) out.addAll(seg) else out.addAll(seg.drop(1))
        }
        return out
    }

    private fun ellipse(cx: Float, cy: Float, rx: Float, ry: Float, n: Int = 36): List<Pair<Float, Float>> =
        (0..n).map { i ->
            val a = i.toFloat() / n * 2f * PI.toFloat()
            (cx + rx * cos(a)) to (cy + ry * sin(a))
        }

    private fun candidates(strokes: List<List<Pair<Float, Float>>>): List<String> =
        HandwritingRecognizer.recognize(strokes, 5, lowercase = true).map { it.text }

    @Test
    fun recognizesTurkishCWithCedilla() {
        val strokes = listOf(
            poly(0.78f to 0.32f, 0.58f to 0.22f, 0.34f to 0.3f, 0.22f to 0.52f, 0.34f to 0.74f, 0.58f to 0.82f, 0.78f to 0.72f),
            poly(0.42f to 0.82f, 0.58f to 0.96f, 0.7f to 0.88f)
        )
        val result = candidates(strokes)
        assertTrue("Candidats: $result", result.contains("ç"))
    }

    @Test
    fun recognizesTurkishSWithCedilla() {
        val strokes = listOf(
            poly(0.76f to 0.38f, 0.56f to 0.28f, 0.32f to 0.36f, 0.3f to 0.52f, 0.56f to 0.64f, 0.72f to 0.76f, 0.68f to 0.88f, 0.44f to 0.92f, 0.24f to 0.8f),
            poly(0.42f to 0.86f, 0.58f to 0.97f, 0.7f to 0.9f)
        )
        val result = candidates(strokes)
        assertTrue("Candidats: $result", result.contains("ş"))
    }

    @Test
    fun recognizesTurkishOAndUWithDots() {
        val o = listOf(
            ellipse(0.5f * 200f, 0.64f * 300f, 0.26f * 200f, 0.28f * 300f),
            ellipse(0.34f * 200f, 0.14f * 300f, 0.045f * 200f, 0.045f * 300f, 10),
            ellipse(0.66f * 200f, 0.14f * 300f, 0.045f * 200f, 0.045f * 300f, 10)
        )
        assertTrue("Candidats ö: ${candidates(o)}", candidates(o).contains("ö"))
        val u = listOf(
            poly(0.24f * 200f to 0.38f * 300f, 0.24f * 200f to 0.72f * 300f, 0.36f * 200f to 0.9f * 300f, 0.56f * 200f to 0.94f * 300f, 0.72f * 200f to 0.8f * 300f, 0.72f * 200f to 0.38f * 300f),
            line(0.72f * 200f, 0.38f * 300f, 0.72f * 200f, 0.95f * 300f),
            ellipse(0.34f * 200f, 0.14f * 300f, 0.045f * 200f, 0.045f * 300f, 10),
            ellipse(0.62f * 200f, 0.14f * 300f, 0.045f * 200f, 0.045f * 300f, 10)
        )
        assertTrue("Candidats ü: ${candidates(u)}", candidates(u).contains("ü"))
    }

    @Test
    fun recognizesTurkishGWithBreve() {
        val strokes = listOf(
            ellipse(0.44f * 200f, 0.48f * 300f, 0.25f * 200f, 0.22f * 300f),
            poly(0.7f * 200f to 0.24f * 300f, 0.7f * 200f to 0.74f * 300f, 0.64f * 200f to 0.96f * 300f, 0.38f * 200f to 0.98f * 300f, 0.22f * 200f to 0.88f * 300f),
            poly(0.32f * 200f to 0.05f * 300f, 0.46f * 200f to 0.12f * 300f, 0.6f * 200f to 0.05f * 300f)
        )
        val result = candidates(strokes)
        assertTrue("Candidats: $result", result.contains("ğ"))
    }

    @Test
    fun recognizesDotlessI() {
        val strokes = listOf(line(100f, 102f, 100f, 285f))
        val result = candidates(strokes)
        assertTrue("Candidats: $result", result.contains("ı"))
    }

    @Test
    fun lineModeKeepsTurkishAccents() {
        val cWithCedilla = listOf(
            poly(0.78f * 200f to 0.32f * 300f, 0.58f * 200f to 0.22f * 300f, 0.34f * 200f to 0.3f * 300f, 0.22f * 200f to 0.52f * 300f, 0.34f * 200f to 0.74f * 300f, 0.58f * 200f to 0.82f * 300f, 0.78f * 200f to 0.72f * 300f),
            poly(0.42f * 200f to 0.82f * 300f, 0.58f * 200f to 0.96f * 300f, 0.7f * 200f to 0.88f * 300f)
        )
        assertEquals("ç", HandwritingRecognizer.recognizeLine(cWithCedilla))
        val uWithDots = listOf(
            poly(0.24f * 200f to 0.38f * 300f, 0.24f * 200f to 0.72f * 300f, 0.36f * 200f to 0.9f * 300f, 0.56f * 200f to 0.94f * 300f, 0.72f * 200f to 0.8f * 300f, 0.72f * 200f to 0.38f * 300f),
            line(0.72f * 200f, 0.38f * 300f, 0.72f * 200f, 0.95f * 300f),
            ellipse(0.34f * 200f, 0.14f * 300f, 0.045f * 200f, 0.045f * 300f, 10),
            ellipse(0.62f * 200f, 0.14f * 300f, 0.045f * 200f, 0.045f * 300f, 10)
        )
        assertEquals("ü", HandwritingRecognizer.recognizeLine(uWithDots))
    }

    @Test
    fun plainLowercaseLettersAreNotChangedByAccents() {
        val plainO = listOf(ellipse(0.5f * 200f, 0.64f * 300f, 0.26f * 200f, 0.28f * 300f))
        assertTrue("Candidats o: ${candidates(plainO)}", candidates(plainO).contains("o"))
        val plainC = listOf(
            poly(0.78f * 200f to 0.32f * 300f, 0.58f * 200f to 0.22f * 300f, 0.34f * 200f to 0.3f * 300f, 0.22f * 200f to 0.52f * 300f, 0.34f * 200f to 0.74f * 300f, 0.58f * 200f to 0.82f * 300f, 0.78f * 200f to 0.72f * 300f)
        )
        assertTrue("Candidats c: ${candidates(plainC)}", candidates(plainC).contains("c"))
    }
}
