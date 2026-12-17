package com.frost.dungeon

import com.frost.parsing.BatKill
import com.frost.parsing.DungeonDeath
import com.frost.parsing.ScoreboardParser
import com.frost.parsing.TabListParser
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What the Map Info reads from the tab list, sidebar, chat and NoammAddons' websocket. */
class MapInfoInputsTest {
    @Test
    fun `crypts and completed rooms come from the tab list`() {
        assertEquals(4, TabListParser.parseCrypts(" Crypts: 4"))
        assertEquals(17, TabListParser.parseCompletedRooms(" Completed Rooms: 17"))
        assertNull(TabListParser.parseCrypts(" Deaths: 2"))
    }

    @Test
    fun `the run's time comes from the sidebar, however much of it there is`() {
        assertEquals(45, ScoreboardParser.parseSecondsElapsed(" Time Elapsed: 45s"))
        assertEquals(65, ScoreboardParser.parseSecondsElapsed(" Time Elapsed: 01m 05s"))
        assertEquals(3727, ScoreboardParser.parseSecondsElapsed("Time Elapsed: 1h 02m 07s"))
        assertNull(ScoreboardParser.parseSecondsElapsed("Cleared: 40% (12)"))
    }

    @Test
    fun `deaths count, but reconnecting and the boss line don't`() {
        assertTrue(DungeonDeath.isDeath(" ☠ You were killed by Lost Adventurer and became a ghost."))
        assertTrue(DungeonDeath.isDeath(" ☠ Steve disconnected from the Dungeon and became a ghost."))
        assertFalse(DungeonDeath.isDeath(" ☠ Steve reconnected."))
        assertFalse(DungeonDeath.isDeath("☠ Defeated Livid in 02m 17s"))
    }

    @Test
    fun `party members announcing a bat are counted by name`() {
        assertEquals("Alex", BatKill.partyKiller("Party > [MVP+] Alex: Bat Killed!"))
        assertEquals("Alex", BatKill.partyKiller("Party > Alex: bat dead"))
        assertNull(BatKill.partyKiller("Party > Alex: Prince Killed!"))
    }

    @Test
    fun `NoammAddons shares the Mimic, princes and bats`() {
        assertEquals(NoammMessages.Message.MimicKilled, NoammMessages.parse("""{"type":"dungeonmimic"}"""))
        assertEquals(NoammMessages.Message.PrinceKilled, NoammMessages.parse("""{"type":"dungeonprince"}"""))
        assertEquals(NoammMessages.Message.BatKilled("abc"), NoammMessages.parse("""{"type":"dungeonbat","uuid":"abc"}"""))
        assertNull(NoammMessages.parse("""{"type":"dungeonbat"}"""))
    }

    @Test
    fun `the whole dungeon is known once nothing leads anywhere unseen`() {
        val a = RoomDatabase.RoomInfo("A", "NORMAL", "1x1")
        val b = RoomDatabase.RoomInfo("B", "NORMAL", "1x1")
        val rooms = mapOf(GridPos(0, 0) to a, GridPos(1, 0) to b)
        val door = MapGap(GridPos(0, 0), horizontal = true)
        val everything = FunnyMapLayout.gaps.toSet()
        assertTrue(FunnyMapLayout.allRoomsKnown(rooms, mapOf(door to DoorKind.NORMAL), everything))
        // A door out to a room nobody's seen.
        val outward = MapGap(GridPos(1, 0), horizontal = true)
        assertFalse(FunnyMapLayout.allRoomsKnown(rooms, mapOf(door to DoorKind.NORMAL, outward to DoorKind.NORMAL), everything))
        // A side that hasn't loaded could still have a door.
        assertFalse(FunnyMapLayout.allRoomsKnown(rooms, mapOf(door to DoorKind.NORMAL), everything - MapGap(GridPos(0, 0), horizontal = false)))
        assertFalse(FunnyMapLayout.allRoomsKnown(emptyMap(), emptyMap(), everything))
    }
}
