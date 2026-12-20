package com.harputoglu.orhun.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CalculatorTest {

    @Test
    fun basicArithmeticRespectsPrecedence() {
        val r = Calculator.evaluate("2+3*4")
        assertTrue(r.ok)
        assertEquals(14.0, r.value, 1e-9)
        assertEquals("14", r.text)
    }

    @Test
    fun parenthesesAndDecimals() {
        assertEquals(20.0, Calculator.evaluate("(2+3)*4").value, 1e-9)
        assertEquals(4.0, Calculator.evaluate("2,5 + 1,5").value, 1e-9)
        assertEquals("4", Calculator.evaluate("2,5 + 1,5").text)
        assertEquals(2.5, Calculator.evaluate("10/4").value, 1e-9)
    }

    @Test
    fun powerUnaryAndModulo() {
        assertEquals(1024.0, Calculator.evaluate("2^10").value, 1e-9)
        assertEquals(11.0, Calculator.evaluate("2+3^2").value, 1e-9)
        assertEquals(2.0, Calculator.evaluate("-3+5").value, 1e-9)
        assertEquals(0.5, Calculator.evaluate("2^-1").value, 1e-9)
        assertEquals(1.0, Calculator.evaluate("7 % 3").value, 1e-9)
    }

    @Test
    fun invalidExpressionsFail() {
        assertFalse(Calculator.evaluate("10/0").ok)
        assertFalse(Calculator.evaluate("10%0").ok)
        assertFalse(Calculator.evaluate("1+").ok)
        assertFalse(Calculator.evaluate("(2+3").ok)
        assertFalse(Calculator.evaluate("abc").ok)
        assertFalse(Calculator.evaluate("").ok)
        assertFalse(Calculator.evaluate("1..2+1").ok)
    }

    @Test
    fun formatNumberTrimsUselessZeros() {
        assertEquals("14", Calculator.formatNumber(14.0))
        assertEquals("2.5", Calculator.formatNumber(2.5))
        assertEquals("0.333333", Calculator.formatNumber(1.0 / 3.0))
        assertEquals("0", Calculator.formatNumber(-0.0))
        assertEquals("-7", Calculator.formatNumber(-7.0))
    }

    @Test
    fun lengthAndMassConversions() {
        val miles = Calculator.convert(5.0, "km", "miles")
        assertTrue(miles.ok)
        assertEquals(3.10686, miles.value, 1e-4)
        assertTrue(miles.text.contains("miles"))
        assertEquals(1000.0, Calculator.convert(1.0, "kilomètres", "mètres").value, 1e-9)
        assertEquals(2.2046, Calculator.convert(1.0, "kg", "livres").value, 1e-4)
        assertEquals(1000.0, Calculator.convert(1.0, "kg", "g").value, 1e-9)
    }

    @Test
    fun temperatureConversions() {
        assertEquals(212.0, Calculator.convert(100.0, "c", "f").value, 1e-9)
        assertEquals(0.0, Calculator.convert(32.0, "fahrenheit", "celsius").value, 1e-9)
        assertEquals(273.15, Calculator.convert(0.0, "°C", "kelvin").value, 1e-9)
    }

    @Test
    fun dataVolumeAndDurationConversions() {
        assertEquals(1024.0, Calculator.convert(1.0, "go", "mo").value, 1e-9)
        assertEquals(2.0, Calculator.convert(2048.0, "mo", "go").value, 1e-9)
        assertEquals(60.0, Calculator.convert(1.0, "h", "min").value, 1e-9)
        assertEquals(24.0, Calculator.convert(1.0, "jour", "heures").value, 1e-9)
        assertEquals(1.0, Calculator.convert(1000.0, "ml", "l").value, 1e-9)
    }

    @Test
    fun incompatibleUnitsFail() {
        assertFalse(Calculator.convert(1.0, "kg", "xyz").ok)
        assertFalse(Calculator.convert(1.0, "kg", "litres").ok)
        assertFalse(Calculator.convert(1.0, "", "kg").ok)
    }

    @Test
    fun handleUnderstandsFrenchEnglishTurkishPhrases() {
        val r1 = Calculator.handle("combien font 3 fois 4 ?")
        assertNotNull(r1)
        assertTrue(r1!!.ok)
        assertEquals(12.0, r1.value, 1e-9)
        assertEquals("12", r1.text)

        val r2 = Calculator.handle("Calcule (2+3)×4")
        assertNotNull(r2)
        assertEquals(20.0, r2!!.value, 1e-9)

        val r3 = Calculator.handle("hesapla 2 artı 3")
        assertNotNull(r3)
        assertEquals(5.0, r3!!.value, 1e-9)

        val r4 = Calculator.handle("2+2")
        assertNotNull(r4)
        assertEquals(4.0, r4!!.value, 1e-9)

        val r5 = Calculator.handle("calcule 10/0")
        assertNotNull(r5)
        assertFalse(r5!!.ok)
    }

    @Test
    fun handleUnderstandsConversions() {
        val r1 = Calculator.handle("convertis 5 km en miles")
        assertNotNull(r1)
        assertTrue(r1!!.ok)
        assertEquals(3.10686, r1.value, 1e-4)
        assertTrue(r1.text.contains("miles"))

        val r2 = Calculator.handle("10 kg en livres")
        assertNotNull(r2)
        assertTrue(r2!!.ok)
        assertTrue(r2.text.contains("livres"))

        val r3 = Calculator.handle("convertis 100 fahrenheit en celsius")
        assertNotNull(r3)
        assertEquals(37.7778, r3!!.value, 1e-3)

        val r4 = Calculator.handle("5 km to miles")
        assertNotNull(r4)
        assertTrue(r4!!.ok)

        val r5 = Calculator.handle("convertis 5 km en licorne")
        assertNotNull(r5)
        assertFalse(r5!!.ok)
    }

    @Test
    fun handleReturnsNullForNonMathText() {
        assertNull(Calculator.handle("bonjour"))
        assertNull(Calculator.handle(""))
        assertNull(Calculator.handle("2026"))
        assertNull(Calculator.handle("quelles sont les nouvelles ?"))
    }
}
