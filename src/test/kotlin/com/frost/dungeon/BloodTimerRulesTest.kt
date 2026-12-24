package com.frost.dungeon

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BloodTimerRulesTest {
    @Test
    fun `server time is the ticks counted since blood opened, 20 a second`() {
        assertEquals(0.0, BloodTimerRules.serverSeconds(5000, 5000), 0.0001)
        assertEquals(9.75, BloodTimerRules.serverSeconds(5000, 5195), 0.0001)
        // A count that started over can't make it negative.
        assertEquals(0.0, BloodTimerRules.serverSeconds(5000, 10), 0.0001)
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
