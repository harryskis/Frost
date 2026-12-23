package com.frost.dungeon

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class InstaclearRulesTest {
    private val room = GridPos(2, 3)
    private val other = GridPos(3, 3)

    private fun instacleared(
        before: Set<GridPos>,
        now: Set<GridPos>,
        checkmarks: Map<GridPos, MapCheckmark>,
        type: RoomType = RoomType.NORMAL,
    ) = InstaclearRules.instacleared(before, now, checkmarks, now.associateWith { type })

    @Test
    fun `a room going from unopened straight to cleared is an instaclear`() {
        assertEquals(setOf(room), instacleared(emptySet(), setOf(room), mapOf(room to MapCheckmark.WHITE)))
        assertEquals(setOf(room), instacleared(emptySet(), setOf(room), mapOf(room to MapCheckmark.GREEN)))
    }

    @Test
    fun `a room cleared after it was already seen open isn't`() {
        assertTrue(instacleared(setOf(room), setOf(room), mapOf(room to MapCheckmark.WHITE)).isEmpty())
    }

    @Test
    fun `a room opened without a checkmark isn't`() {
        assertTrue(instacleared(emptySet(), setOf(room), emptyMap()).isEmpty())
        assertTrue(instacleared(emptySet(), setOf(room), mapOf(room to MapCheckmark.RED)).isEmpty())
    }

    @Test
    fun `rooms without mobs to spawn aren't`() {
        for (type in listOf(RoomType.FAIRY, RoomType.ENTRANCE, RoomType.PUZZLE, RoomType.BLOOD)) {
            assertTrue(instacleared(emptySet(), setOf(room), mapOf(room to MapCheckmark.WHITE), type).isEmpty(), type.name)
        }
        for (type in listOf(RoomType.CHAMPION, RoomType.TRAP)) {
            assertEquals(setOf(room), instacleared(emptySet(), setOf(room), mapOf(room to MapCheckmark.WHITE), type), type.name)
        }
    }

    @Test
    fun `every tile of an instacleared room is found, and only those`() {
        val result = instacleared(setOf(other), setOf(room, other, GridPos(2, 4)), mapOf(room to MapCheckmark.WHITE, GridPos(2, 4) to MapCheckmark.WHITE, other to MapCheckmark.WHITE))
        assertEquals(setOf(room, GridPos(2, 4)), result)
    }

    @Test
    fun `the chat message names the room, or says it's unknown`() {
        assertEquals("[Frost] Crypt Instacleared", InstaclearRules.chatMessage("Crypt"))
        assertEquals("[Frost] Unknown Room Instacleared", InstaclearRules.chatMessage(null))
    }

    @Test
    fun `a restart comes 30 seconds after the entered message, or after loading in without one`() {
        val entered = 100_000L
        // The message before loading in, or after it: either way 30 seconds from the message.
        assertEquals(entered + 30_000L, InstaclearRules.restartAt(entered, entered + 3_000L, entered + 20_000L))
        assertEquals(entered + 30_000L, InstaclearRules.restartAt(entered, entered - 3_000L, entered + 20_000L))
        // Never in the past.
        assertEquals(entered + 45_000L, InstaclearRules.restartAt(entered, entered, entered + 45_000L))
        // A message from the run before is ignored, as is none at all.
        val joined = entered + 300_000L
        assertEquals(joined + 30_000L, InstaclearRules.restartAt(entered, joined, joined))
        assertEquals(joined + 30_000L, InstaclearRules.restartAt(0L, joined, joined))
    }
}
