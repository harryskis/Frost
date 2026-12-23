package com.frost.dungeon

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BloodTimerRulesTest {
    private val second = 1_000_000_000L

    @Test
    fun `server time goes by the world age, carried on between time packets`() {
        // Blood opens half a second after a packet saying 1000: the world age is 1010 then.
        val packet = BloodTimerRules.WorldAge(1000, 0)
        val openTicks = BloodTimerRules.ticksAt(packet, second / 2)
        assertEquals(1010.0, openTicks, 0.0001)
        // A packet saying 1200 came at 10s, and it's now 10.25s: 195 ticks since opening.
        val later = BloodTimerRules.WorldAge(1200, 10 * second)
        assertEquals(9.75, BloodTimerRules.serverSeconds(openTicks, later, 10 * second + second / 4, 9.75, 0.0), 0.0001)
    }

    @Test
    fun `lag slows server time down, but nothing makes it run ahead of real time`() {
        val openTicks = 0.0
        // 15 real seconds in, the server has only ticked 10 seconds' worth.
        assertEquals(10.0, BloodTimerRules.serverSeconds(openTicks, BloodTimerRules.WorldAge(200, 15 * second), 15 * second, 15.0, 0.0), 0.0001)
        // A server stopped to lag sends nothing, and the guess between packets stops after 1.5s.
        assertEquals(11.5, BloodTimerRules.serverSeconds(openTicks, BloodTimerRules.WorldAge(200, 15 * second), 25 * second, 25.0, 0.0), 0.0001)
        // Catching up on ticks lost before blood opened can't put it ahead of real time.
        assertEquals(5.0, BloodTimerRules.serverSeconds(openTicks, BloodTimerRules.WorldAge(140, 5 * second), 5 * second, 5.0, 0.0), 0.0001)
    }

    @Test
    fun `server time never goes back, and real time stands in without time packets`() {
        // A packet behind the guess so far holds the timer where it was.
        assertEquals(4.2, BloodTimerRules.serverSeconds(0.0, BloodTimerRules.WorldAge(80, 4 * second), 4 * second, 4.3, 4.2), 0.0001)
        assertEquals(3.0, BloodTimerRules.serverSeconds(null, null, 3 * second, 3.0, 0.0), 0.0001)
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
