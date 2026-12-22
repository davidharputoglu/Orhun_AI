package com.harputoglu.orhun.util

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * Calculatrice et conversions d'unités, comprise par phrases simples (FR, EN, TR).
 * Code pur (aucune dépendance Android), testé par CalculatorTest.
 */
object Calculator {

    data class Result(val ok: Boolean, val value: Double, val text: String)

    private val UNIT = "([\\p{L}°³²]+)"

    private val convertPrefixes = listOf(
        "convertis ", "convertir ", "convertir ", "convert ", "converti ",
        "çevir ", "çevirir misin ", "dönüştür ", "dönüştürür müsün "
    )

    private val calcPrefixes = listOf(
        "calcule ", "calculer ", "calcul ", "calculez ",
        "combien font ", "combien fait ", "combien ça fait ", "combien ca fait ",
        "combien vaut ", "compute ", "calculate ", "what is ", "what's ",
        "hesapla ", "kaç eder ", "kaç yapar ", "kaç "
    )

    private val wordOperators = listOf(
        "multiplié par" to "*", "multiplie par" to "*", "multiplied by" to "*",
        "divisé par" to "/", "divise par" to "/", "divided by" to "/",
        "puissance" to "^",
        "fois" to "*", "plus" to "+", "moins" to "-",
        "times" to "*", "divided" to "/", "power" to "^",
        "artı" to "+", "eksi" to "-", "çarpı" to "*", "bölü" to "/"
    )

    private val length = mapOf(
        "m" to 1.0, "metre" to 1.0, "metres" to 1.0, "meter" to 1.0, "meters" to 1.0,
        "km" to 1000.0, "kilometre" to 1000.0, "kilometres" to 1000.0, "kilometer" to 1000.0, "kilometers" to 1000.0,
        "cm" to 0.01, "mm" to 0.001,
        "mile" to 1609.344, "miles" to 1609.344, "mi" to 1609.344,
        "yard" to 0.9144, "yards" to 0.9144, "yd" to 0.9144,
        "foot" to 0.3048, "feet" to 0.3048, "pied" to 0.3048, "pieds" to 0.3048, "ft" to 0.3048,
        "inch" to 0.0254, "inches" to 0.0254, "pouce" to 0.0254, "pouces" to 0.0254, "in" to 0.0254
    )

    private val mass = mapOf(
        "kg" to 1.0, "kilo" to 1.0, "kilos" to 1.0, "kilogramme" to 1.0, "kilogrammes" to 1.0,
        "kilogram" to 1.0, "kilograms" to 1.0,
        "g" to 0.001, "gramme" to 0.001, "grammes" to 0.001, "gram" to 0.001, "grams" to 0.001,
        "mg" to 0.000001,
        "t" to 1000.0, "tonne" to 1000.0, "tonnes" to 1000.0, "ton" to 1000.0, "tons" to 1000.0,
        "livre" to 0.45359237, "livres" to 0.45359237, "lb" to 0.45359237, "lbs" to 0.45359237,
        "pound" to 0.45359237, "pounds" to 0.45359237,
        "once" to 0.028349523125, "onces" to 0.028349523125, "oz" to 0.028349523125,
        "ounce" to 0.028349523125, "ounces" to 0.028349523125
    )

    private val temperature = mapOf("c" to "c", "celsius" to "c", "f" to "f", "fahrenheit" to "f", "k" to "k", "kelvin" to "k")

    private val volume = mapOf(
        "l" to 1.0, "litre" to 1.0, "litres" to 1.0, "liter" to 1.0, "liters" to 1.0,
        "ml" to 0.001, "millilitre" to 0.001, "millilitres" to 0.001, "milliliter" to 0.001, "milliliters" to 0.001,
        "cl" to 0.01, "m3" to 1000.0, "m³" to 1000.0,
        "gallon" to 3.785411784, "gallons" to 3.785411784
    )

    private val data = mapOf(
        "o" to 1.0, "octet" to 1.0, "octets" to 1.0, "b" to 1.0, "byte" to 1.0, "bytes" to 1.0,
        "ko" to 1024.0, "kb" to 1024.0, "kio" to 1024.0,
        "mo" to 1024.0 * 1024.0, "mb" to 1024.0 * 1024.0, "mio" to 1024.0 * 1024.0,
        "go" to 1024.0 * 1024.0 * 1024.0, "gb" to 1024.0 * 1024.0 * 1024.0, "gio" to 1024.0 * 1024.0 * 1024.0,
        "to" to 1024.0 * 1024.0 * 1024.0 * 1024.0, "tb" to 1024.0 * 1024.0 * 1024.0 * 1024.0,
        "tio" to 1024.0 * 1024.0 * 1024.0 * 1024.0
    )

    private val duration = mapOf(
        "s" to 1.0, "sec" to 1.0, "seconde" to 1.0, "secondes" to 1.0, "second" to 1.0, "seconds" to 1.0,
        "min" to 60.0, "minute" to 60.0, "minutes" to 60.0,
        "h" to 3600.0, "heure" to 3600.0, "heures" to 3600.0, "hour" to 3600.0, "hours" to 3600.0,
        "jour" to 86400.0, "jours" to 86400.0, "day" to 86400.0, "days" to 86400.0, "j" to 86400.0
    )

    /** Évalue une expression arithmétique : + - * / % ^ et parenthèses. */
    fun evaluate(expression: String): Result {
        val prepared = prepare(expression)
        if (prepared.isEmpty()) return Result(false, Double.NaN, "")
        return try {
            val value = Parser(prepared).parse()
            if (value.isNaN() || value.isInfinite()) Result(false, Double.NaN, "") else Result(true, value, formatNumber(value))
        } catch (e: Exception) {
            Result(false, Double.NaN, "")
        }
    }

    /** Convertit [value] de [fromUnit] vers [toUnit]. */
    fun convert(value: Double, fromUnit: String, toUnit: String): Result {
        val from = normalizeUnit(fromUnit)
        val to = normalizeUnit(toUnit)
        if (from.isEmpty() || to.isEmpty()) return fail()
        if (from in temperature && to in temperature) {
            val c = when (temperature[from]) {
                "f" -> (value - 32.0) * 5.0 / 9.0
                "k" -> value - 273.15
                else -> value
            }
            val out = when (temperature[to]) {
                "f" -> c * 9.0 / 5.0 + 32.0
                "k" -> c + 273.15
                else -> c
            }
            return Result(true, out, "${formatNumber(value)} ${fromUnit.trim()} = ${formatNumber(out, 4)} ${toUnit.trim()}")
        }
        val family = listOf(length, mass, volume, data, duration).firstOrNull { from in it && to in it }
            ?: return fail()
        val base = value * (family.getValue(from))
        val out = base / family.getValue(to)
        return Result(true, out, "${formatNumber(value)} ${fromUnit.trim()} = ${formatNumber(out, 4)} ${toUnit.trim()}")
    }

    /**
     * Comprend une demande en langage naturel (« calcule 2+2 », « convertis 5 km en miles »…).
     * Retourne null si le texte n'est pas un calcul.
     */
    fun handle(raw: String): Result? {
        val cleaned = raw.trim().trimEnd('?', '!', '.', ' ').trim()
        if (cleaned.isEmpty()) return null
        val lower = cleaned.lowercase(Locale.ROOT)

        // 1) Conversions avec mot-clé : « convertis 5 km en miles »
        for (prefix in convertPrefixes) {
            if (lower.startsWith(prefix)) {
                val rest = lower.removePrefix(prefix).trim()
                val direct = Regex("^([-+]?\\d+(?:[.,]\\d+)?)\\s*$UNIT\\s+(?:en|to|in|vers|→|->)\\s*$UNIT$").find(rest)
                if (direct != null) {
                    val value = direct.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return fail()
                    return convert(value, direct.groupValues[2], direct.groupValues[3])
                }
                return fail()
            }
        }

        // 2) Conversions sans mot-clé : « 10 kg en livres », « 5 km to miles »
        Regex("^([-+]?\\d+(?:[.,]\\d+)?)\\s*$UNIT\\s+(?:en|to|in|vers|→|->)\\s*$UNIT$").find(lower)?.let { m ->
            val from = normalizeUnit(m.groupValues[2])
            val to = normalizeUnit(m.groupValues[3])
            if (knownUnit(from) && knownUnit(to)) {
                val value = m.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return null
                return convert(value, m.groupValues[2], m.groupValues[3])
            }
        }

        // 3) Calcul avec mot-clé ou expression pure
        var expr = lower
        var hasPrefix = false
        for (prefix in calcPrefixes) {
            if (expr.startsWith(prefix)) {
                expr = expr.removePrefix(prefix).trim()
                hasPrefix = true
                break
            }
        }
        val converted = replaceWords(expr)
        if (!looksLikeExpression(converted)) return if (hasPrefix) fail() else null
        return evaluate(converted)
    }

    private fun fail(): Result = Result(false, Double.NaN, "")

    private fun knownUnit(unit: String): Boolean =
        unit in temperature || listOf(length, mass, volume, data, duration).any { unit in it }

    private fun prepare(expression: String): String = expression
        .replace(',', '.')
        .replace('×', '*')
        .replace('÷', '/')
        .replace('−', '-')
        .replace(" ", "")

    private fun replaceWords(input: String): String {
        var s = " " + input.replace(Regex("\\s+"), " ") + " "
        s = Regex("(?<=[0-9)])\\s*[xX×]\\s*(?=[0-9(])").replace(s, "*")
        for ((word, symbol) in wordOperators) {
            s = s.replace(" $word ", " $symbol ")
        }
        return s.trim().replace("×", "*").replace("÷", "/").replace("−", "-")
    }

    private fun looksLikeExpression(s: String): Boolean {
        if (s.isEmpty()) return false
        if (!Regex("^[0-9+\\-*/^%().\\s]+$").matches(s)) return false
        return s.any { it.isDigit() } && s.any { it in "+-*/^%" }
    }

    private fun normalizeUnit(unit: String): String {
        val nfd = Normalizer.normalize(unit.trim().lowercase(Locale.ROOT), Normalizer.Form.NFD)
        return nfd.replace(Regex("\\p{Mn}+"), "").replace("°", "").replace(".", "").trim()
    }

    /** Formate un nombre sans zéros inutiles (Locale.US). */
    fun formatNumber(value: Double, maxDecimals: Int = 6): String {
        if (value.isNaN() || value.isInfinite()) return ""
        if (abs(value) < 1e-12) return "0"
        if (abs(value) < 9e15 && abs(value - value.roundToLong()) < 1e-9) {
            return value.roundToLong().toString()
        }
        return BigDecimal.valueOf(value)
            .setScale(maxDecimals, RoundingMode.HALF_UP)
            .stripTrailingZeros()
            .toPlainString()
    }

    private class Parser(private val s: String) {
        private var pos = 0

        fun parse(): Double {
            val v = expr()
            skip()
            if (pos < s.length) throw IllegalArgumentException("Unexpected character")
            return v
        }

        private fun expr(): Double {
            var v = term()
            while (true) {
                skip()
                when {
                    peek('+') -> { pos++; v += term() }
                    peek('-') -> { pos++; v -= term() }
                    else -> return v
                }
            }
        }

        private fun term(): Double {
            var v = unary()
            while (true) {
                skip()
                when {
                    peek('*') -> { pos++; v *= unary() }
                    peek('/') -> {
                        pos++
                        val d = unary()
                        if (d == 0.0) throw ArithmeticException("Division by zero")
                        v /= d
                    }
                    peek('%') -> {
                        pos++
                        val d = unary()
                        if (d == 0.0) throw ArithmeticException("Division by zero")
                        v %= d
                    }
                    else -> return v
                }
            }
        }

        private fun unary(): Double {
            skip()
            return when {
                peek('-') -> { pos++; -unary() }
                peek('+') -> { pos++; unary() }
                else -> power()
            }
        }

        private fun power(): Double {
            val base = primary()
            skip()
            if (peek('^')) {
                pos++
                return Math.pow(base, unary())
            }
            return base
        }

        private fun primary(): Double {
            skip()
            if (pos >= s.length) throw IllegalArgumentException("Unexpected end")
            val c = s[pos]
            if (c == '(') {
                pos++
                val v = expr()
                skip()
                if (!peek(')')) throw IllegalArgumentException("Missing parenthesis")
                pos++
                return v
            }
            val start = pos
            while (pos < s.length && (s[pos].isDigit() || s[pos] == '.')) pos++
            if (start == pos) throw IllegalArgumentException("Number expected")
            val number = s.substring(start, pos)
            if (number == "." || number.count { it == '.' } > 1) throw IllegalArgumentException("Bad number")
            return number.toDouble()
        }

        private fun skip() {
            while (pos < s.length && s[pos].isWhitespace()) pos++
        }

        private fun peek(c: Char): Boolean = pos < s.length && s[pos] == c
    }
}
