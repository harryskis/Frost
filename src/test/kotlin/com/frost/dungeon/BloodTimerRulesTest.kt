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
    fun `the warning comes its seconds before the Kill Alert, and the timer ends at it`() {
        assertFalse(BloodTimerRules.warningDue(16.95, 3, 20))
        assertTrue(BloodTimerRules.warningDue(17.0, 3, 20))
        assertTrue(BloodTimerRules.warningDue(15.0, 5, 20))
        assertFalse(BloodTimerRules.isOver(19.95, 20))
        assertTrue(BloodTimerRules.isOver(20.0, 20))
        // A Kill Alert moved to 25s moves the warning with it.
        assertFalse(BloodTimerRules.warningDue(21.95, 3, 25))
        assertTrue(BloodTimerRules.warningDue(22.0, 3, 25))
        assertFalse(BloodTimerRules.isOver(24.95, 25))
        assertTrue(BloodTimerRules.isOver(25.0, 25))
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
