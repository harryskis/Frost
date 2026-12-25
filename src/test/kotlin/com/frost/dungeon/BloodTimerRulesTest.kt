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

    @Test
    fun `the kill alert waits for the Watcher's line to come and go`() {
        // On time: the line came and went before 20s.
        val quick = BloodTimerRules.WatcherLine()
        quick.said(15.0)
        quick.overHead(true)
        quick.overHead(false)
        assertFalse(BloodTimerRules.killDue(19.9, 20, quick))
        assertTrue(BloodTimerRules.killDue(20.0, 20, quick))

        // A slow Watcher: at 20s his line is still over his head, so the alert waits for it to go.
        val slow = BloodTimerRules.WatcherLine()
        slow.said(18.0)
        slow.overHead(true)
        assertFalse(BloodTimerRules.killDue(20.0, 20, slow))
        assertFalse(BloodTimerRules.killDue(22.5, 20, slow))
        slow.overHead(false)
        assertTrue(BloodTimerRules.killDue(22.55, 20, slow))

        // Not said yet at 20s: wait.
        val late = BloodTimerRules.WatcherLine()
        late.overHead(false)
        assertFalse(BloodTimerRules.killDue(21.0, 20, late))
    }

    @Test
    fun `away from blood the kill alert goes by chat, and never waits forever`() {
        // Said in chat, but his head is too far away to see: counts as gone a moment later.
        val away = BloodTimerRules.WatcherLine()
        away.said(17.0)
        away.overHead(false)
        assertFalse(BloodTimerRules.killDue(19.9, 20, away))
        assertTrue(BloodTimerRules.killDue(20.0, 20, away))

        // Never said or seen at all: it fires anyway, a while past the usual time.
        val never = BloodTimerRules.WatcherLine()
        assertFalse(BloodTimerRules.killDue(34.9, 20, never))
        assertTrue(BloodTimerRules.killDue(20 + BloodTimerRules.GIVE_UP_SECONDS, 20, never))
    }
}
