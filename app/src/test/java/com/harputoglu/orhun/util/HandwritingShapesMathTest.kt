package com.harputoglu.orhun.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class HandwritingShapesMathTest {

    private fun line(x1: Float, y1: Float, x2: Float, y2: Float, n: Int = 20): List<Pair<Float, Float>> =
        (0..n).map { i ->
            val t = i.toFloat() / n
            (x1 + (x2 - x1) * t) to (y1 + (y2 - y1) * t)
        }

    private fun circle(cx: Float, cy: Float, r: Float, n: Int = 40): List<Pair<Float, Float>> =
        (0..n).map { i ->
            val a = i.toFloat() / n * 2f * PI.toFloat()
            (cx + r * cos(a)) to (cy + r * sin(a))
        }

    @Test
    fun recognizesStraightLine() {
        assertEquals("line", HandwritingRecognizer.recognizeShape(listOf(line(10f, 20f, 210f, 20f))))
    }

    @Test
    fun recognizesCircleAndOval() {
        assertEquals("circle", HandwritingRecognizer.recognizeShape(listOf(circle(100f, 100f, 80f))))
        val oval = (0..40).map { i ->
            val a = i.toFloat() / 40f * 2f * PI.toFloat()
            (100f + 110f * cos(a)) to (100f + 70f * sin(a))
        }
        assertEquals("circle", HandwritingRecognizer.recognizeShape(listOf(oval)))
    }

    @Test
    fun recognizesRectangleFromFourStrokes() {
        val strokes = listOf(
            line(0f, 0f, 200f, 0f),
            line(200f, 0f, 200f, 120f),
            line(200f, 120f, 0f, 120f),
            line(0f, 120f, 0f, 0f)
        )
        assertEquals("rectangle", HandwritingRecognizer.recognizeShape(strokes))
    }

    @Test
    fun recognizesTriangleFromClosedStroke() {
        val triangle = listOf(
            line(0f, 150f, 100f, 0f) +
                line(100f, 0f, 200f, 150f).drop(1) +
                line(200f, 150f, 0f, 150f).drop(1)
        )
        assertEquals("triangle", HandwritingRecognizer.recognizeShape(triangle))
    }

    @Test
    fun openOrCrossedStrokesAreNotShapes() {
        val xShape = listOf(line(0f, 0f, 100f, 100f), line(100f, 0f, 0f, 100f))
        assertNull(HandwritingRecognizer.recognizeShape(xShape))
        assertEquals("line", HandwritingRecognizer.recognizeShape(listOf(line(0f, 0f, 100f, 100f))))
        val openCurve = listOf(line(0f, 0f, 100f, 0f) + line(100f, 0f, 100f, 40f).drop(1))
        assertNull(HandwritingRecognizer.recognizeShape(openCurve))
        assertNull(HandwritingRecognizer.recognizeShape(emptyList()))
    }

    @Test
    fun evaluatesSimpleArithmeticExpressions() {
        assertEquals("15", HandwritingRecognizer.evaluateExpression("12+3"))
        assertEquals("9", HandwritingRecognizer.evaluateExpression("12-3"))
        assertEquals("6", HandwritingRecognizer.evaluateExpression("2x3"))
        assertEquals("4", HandwritingRecognizer.evaluateExpression("8/2"))
        assertEquals("14", HandwritingRecognizer.evaluateExpression("2+3*4"))
        assertEquals("20", HandwritingRecognizer.evaluateExpression("(2+3)*4"))
        assertEquals("2.5", HandwritingRecognizer.evaluateExpression("5/2"))
    }

    @Test
    fun evaluatesDecimalsRootsAndPercentages() {
        assertEquals("3.75", HandwritingRecognizer.evaluateExpression("2.5+1.25"))
        assertEquals("3", HandwritingRecognizer.evaluateExpression("√9"))
        assertEquals("5", HandwritingRecognizer.evaluateExpression("√(9+16)"))
        assertEquals("0.5", HandwritingRecognizer.evaluateExpression("50%"))
        assertEquals("20", HandwritingRecognizer.evaluateExpression("200*10%"))
        assertEquals("6", HandwritingRecognizer.evaluateExpression("(2+4)%*100"))
    }

    @Test
    fun rejectsInvalidExpressions() {
        assertNull(HandwritingRecognizer.evaluateExpression("1/0"))
        assertNull(HandwritingRecognizer.evaluateExpression("abc"))
        assertNull(HandwritingRecognizer.evaluateExpression("5"))
        assertNull(HandwritingRecognizer.evaluateExpression("2+"))
        assertNull(HandwritingRecognizer.evaluateExpression(""))
        assertNull(HandwritingRecognizer.evaluateExpression("√-4"))
    }
}
