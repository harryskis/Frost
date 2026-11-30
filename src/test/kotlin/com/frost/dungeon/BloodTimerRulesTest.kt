package com.frost.dungeon

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BloodTimerRulesTest {
    @Test
    fun `time goes by the server's ticks, even when real time has run ahead with lag`() {
        assertEquals(10.0, BloodTimerRules.tickSeconds(200, 12.5), 0.0001)
        // Just opened: no tick yet is no time yet.
        assertEquals(0.0, BloodTimerRules.tickSeconds(0, 0.5), 0.0001)
        // No ticks coming at all, so real time stands in.
        assertEquals(3.0, BloodTimerRules.tickSeconds(0, 3.0), 0.0001)
    }

    @Test
    fun `the warning comes its seconds before 20, and the timer ends at 20`() {
        assertFalse(BloodTimerRules.warningDue(16.95, 3))
        assertTrue(BloodTimerRules.warningDue(17.0, 3))
        assertTrue(BloodTimerRules.warningDue(15.0, 5))
        assertFalse(BloodTimerRules.isOver(19.95))
        assertTrue(BloodTimerRules.isOver(20.0))
    }

    @Test
    fun `the timer shows hundredths`() {
        assertEquals("Blood: 12.35s", BloodTimerRules.timerText(12.35))
        assertEquals("Blood: 0.05s", BloodTimerRules.timerText(0.05))
    }

    @Test
    fun `only on Mage keeps the timer to Mage, but a class not read yet still gets it`() {
        assertTrue(BloodTimerRules.showsForClass(onlyMage = true, playerClass = "Mage"))
        assertFalse(BloodTimerRules.showsForClass(onlyMage = true, playerClass = "Archer"))
        assertTrue(BloodTimerRules.showsForClass(onlyMage = true, playerClass = null))
        assertTrue(BloodTimerRules.showsForClass(onlyMage = false, playerClass = "Tank"))
    }
}
