package com.frost.dungeon

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RoomPbRulesTest {
    @Test
    fun `the time runs from the first secret to the last`() {
        val attempt = RoomPbRules.Attempt(0)
        // Standing in the room clearing mobs, or leaving and coming back, doesn't start it.
        assertNull(attempt.onCount(0, 3, 1_000, false))
        assertNull(attempt.onCount(1, 3, 20_000, false))
        assertNull(attempt.onCount(2, 3, 25_000, false))
        assertEquals(12_500, attempt.onCount(3, 3, 32_500, false))
        assertFalse(attempt.assisted)
    }

    @Test
    fun `a room someone already started isn't timed`() {
        val attempt = RoomPbRules.Attempt(1)
        assertNull(attempt.onCount(2, 3, 5_000, false))
        assertNull(attempt.onCount(3, 3, 9_000, false))
    }

    @Test
    fun `a teammate in the room as a secret is found marks it assisted`() {
        val attempt = RoomPbRules.Attempt(0)
        attempt.onCount(1, 2, 1_000, false)
        assertEquals(4_000, attempt.onCount(2, 2, 5_000, true))
        assertTrue(attempt.assisted)
    }

    @Test
    fun `a lower count from the bar lagging is ignored, and a finished room stays finished`() {
        val attempt = RoomPbRules.Attempt(0)
        attempt.onCount(1, 2, 1_000, false)
        assertNull(attempt.onCount(0, 2, 2_000, false))
        assertEquals(2_000, attempt.onCount(2, 2, 3_000, false))
        assertNull(attempt.onCount(3, 2, 4_000, false))
    }

    @Test
    fun `times read as seconds, then minutes`() {
        assertEquals("14.2s", RoomPbRules.formatTime(14_250))
        assertEquals("0.9s", RoomPbRules.formatTime(999))
        assertEquals("1:04.3", RoomPbRules.formatTime(64_300))
    }
}
