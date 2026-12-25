package com.frost.qol

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

/**
 * The maths behind [ChatMath]: working out a sum like "50*20", "1,500 / 3" or "(2+3)x4", kept free
 * of Minecraft types so it's unit-testable. + - * x and / work, with brackets, the usual order
 * (multiplying and dividing first), commas in numbers, and k, m and b for thousands, millions and
 * billions ("1.5m/4"). Something without an operator between two numbers isn't a sum.
 */
object MathRules {
    /** A sum at the end of a line: where it starts, and what it comes to. */
    data class Found(val start: Int, val value: Double)

    /** What [expression] comes to, or null if it isn't a sum - or divides by zero. */
    fun evaluate(expression: String): Double? {
        val parser = Parser(expression)
        val value = runCatching { parser.parse() }.getOrNull() ?: return null
        return value.takeIf { parser.operated && it.isFinite() }
    }

    /**
     * The longest sum [text] ends with, starting at the beginning of it or after a space - so
     * "/pc 50*20" finds "50*20". Null if it doesn't end with one.
     */
    fun trailing(text: String): Found? {
        for (start in text.indices) {
            if (start > 0 && !text[start - 1].isWhitespace()) continue
            if (text[start].isWhitespace()) continue
            evaluate(text.substring(start))?.let { return Found(start, it) }
        }
        return null
    }

    private val SYMBOLS = DecimalFormatSymbols(Locale.US)

    /** [value] rounded to 2 decimal places, with commas: "1,000", "0.33", "-12.5". */
    fun format(value: Double): String = DecimalFormat("#,##0.##", SYMBOLS).apply { roundingMode = RoundingMode.HALF_UP }.format(rounded(value))

    /** [value] rounded to 2 decimal places, as a plain number to type in: "1000", "0.33". */
    fun plain(value: Double): String = rounded(value).toPlainString()

    private fun rounded(value: Double): BigDecimal {
        val result = BigDecimal(value.toString()).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros()
        return if (result.signum() == 0) BigDecimal.ZERO else result
    }

    /** A recursive-descent parser: sum = term (+|- term)*, term = factor (*|x|/ factor)*, factor = -factor | number | (sum). */
    private class Parser(private val text: String) {
        private var at = 0

        // Whether any + - * x or / joined two numbers: a lone number, or "-5", isn't a sum.
        var operated = false
            private set

        fun parse(): Double? {
            val value = sum() ?: return null
            skipSpaces()
            return value.takeIf { at == text.length }
        }

        private fun sum(): Double? {
            var value = term() ?: return null
            while (true) {
                skipSpaces()
                val op = text.getOrNull(at)?.takeIf { it == '+' || it == '-' } ?: return value
                at++
                val right = term() ?: return null
                operated = true
                value = if (op == '+') value + right else value - right
            }
        }

        private fun term(): Double? {
            var value = factor() ?: return null
            while (true) {
                skipSpaces()
                val op = text.getOrNull(at)?.takeIf { it == '*' || it == 'x' || it == 'X' || it == '/' } ?: return value
                at++
                val right = factor() ?: return null
                operated = true
                value = if (op == '/') {
                    if (right == 0.0) return null
                    value / right
                } else {
                    value * right
                }
            }
        }

        private fun factor(): Double? {
            skipSpaces()
            val c = text.getOrNull(at) ?: return null
            return when {
                c == '-' -> { at++; factor()?.let { -it } }
                c == '+' -> { at++; factor() }
                c == '(' -> {
                    at++
                    val inside = sum() ?: return null
                    skipSpaces()
                    if (text.getOrNull(at) != ')') return null
                    at++
                    inside
                }
                c.isDigit() || c == '.' -> number()
                else -> null
            }
        }

        private fun number(): Double? {
            val start = at
            while (at < text.length && (text[at].isDigit() || text[at] == '.' || text[at] == ',')) at++
            val digits = text.substring(start, at).replace(",", "")
            if (digits.count { it == '.' } > 1 || digits.trim('.').isEmpty()) return null
            var value = digits.toDoubleOrNull() ?: return null
            when (text.getOrNull(at)?.lowercaseChar()) {
                'k' -> { value *= 1e3; at++ }
                'm' -> { value *= 1e6; at++ }
                'b' -> { value *= 1e9; at++ }
            }
            // A suffix or number running straight into a letter is a word, not a sum.
            if (text.getOrNull(at)?.let { it.isLetterOrDigit() && it != 'x' && it != 'X' } == true) return null
            return value
        }

        private fun skipSpaces() {
            while (at < text.length && text[at] == ' ') at++
        }
    }
}
