package com.frost.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class UiThemeTest {
    @Test
    fun `color codes become colors, bold and all`() {
        assertEquals(0xFFFF55FF.toInt(), UiTheme.legacyColor("§d§l"))
        assertTrue(UiTheme.legacyBold("§d§l"))
        assertEquals(0xFFFFAA00.toInt(), UiTheme.legacyColor("§6"))
        assertFalse(UiTheme.legacyBold("§6"))
        // The last color wins, as in Minecraft.
        assertEquals(0xFF5555FF.toInt(), UiTheme.legacyColor("§6§9"))
        assertEquals(UiTheme.TEXT, UiTheme.legacyColor(""))
    }

    @Test
    fun `master mode floors are red, normal ones blue`() {
        assertEquals(UiTheme.RED, UiTheme.floorColor("M5"))
        assertEquals(UiTheme.ACCENT, UiTheme.floorColor("F7"))
    }
}
