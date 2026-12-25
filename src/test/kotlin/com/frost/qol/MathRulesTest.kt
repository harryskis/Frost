package com.frost.qol

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MathRulesTest {
    @Test
    fun `sums are worked out in the usual order`() {
        assertEquals(1000.0, MathRules.evaluate("50*20"))
        assertEquals(1000.0, MathRules.evaluate("50x20"))
        assertEquals(1000.0, MathRules.evaluate("50 X 20"))
        assertEquals(14.0, MathRules.evaluate("2+3*4"))
        assertEquals(20.0, MathRules.evaluate("(2+3)x4"))
        assertEquals(-6.0, MathRules.evaluate("-2*3"))
        assertEquals(500.0, MathRules.evaluate("1,500 / 3"))
        assertEquals(375_000.0, MathRules.evaluate("1.5m/4"))
        assertEquals(2_500.0, MathRules.evaluate("5k-2.5k"))
    }

    @Test
    fun `things that aren't sums are left alone`() {
        assertNull(MathRules.evaluate("5"))
        assertNull(MathRules.evaluate("-5"))
        assertNull(MathRules.evaluate("hello"))
        assertNull(MathRules.evaluate("5*"))
        assertNull(MathRules.evaluate("5/0"))
        assertNull(MathRules.evaluate("x5"))
        assertNull(MathRules.evaluate("5kg*2"))
        assertNull(MathRules.evaluate("(2+3"))
    }

    @Test
    fun `a sum at the end of a line is found`() {
        assertEquals(MathRules.Found(0, 1000.0), MathRules.trailing("50*20"))
        assertEquals(MathRules.Found(4, 1000.0), MathRules.trailing("/pc 50*20"))
        assertEquals(MathRules.Found(9, 6.0), MathRules.trailing("it costs 2 * 3"))
        assertNull(MathRules.trailing("hello 5"))
        assertNull(MathRules.trailing("max5"))
    }

    @Test
    fun `answers are rounded to 2 places`() {
        assertEquals("1,000", MathRules.format(1000.0))
        assertEquals("0.33", MathRules.format(1.0 / 3))
        assertEquals("-12.5", MathRules.format(-12.5))
        assertEquals("1,234,567.89", MathRules.format(1234567.891))
        assertEquals("0", MathRules.format(-0.001))
        assertEquals("1000", MathRules.plain(1000.0))
        assertEquals("0.67", MathRules.plain(2.0 / 3))
        assertEquals("375000", MathRules.plain(375_000.0))
    }
}
