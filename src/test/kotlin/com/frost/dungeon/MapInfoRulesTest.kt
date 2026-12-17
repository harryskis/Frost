package com.frost.dungeon

import com.frost.parsing.PuzzleStatus
import com.frost.parsing.PuzzleStatusUpdate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MapInfoRulesTest {
    private fun room(name: String, secrets: Int) = RoomDatabase.RoomInfo(name, "NORMAL", "1x1", secrets = secrets)

    private fun tab(name: String, status: PuzzleStatus = PuzzleStatus.INCOMPLETE) = PuzzleStatusUpdate(name, status, null)

    private val info = MapInfoData(
        foundSecrets = 12,
        secretsUntil300 = 22,
        totalSecrets = 46,
        totalCertain = false,
        score = 254,
        mimic = null,
        prince = true,
        bats = 2,
        crypts = 7,
        deaths = 0,
        floorNumber = 5,
        puzzles = listOf(PuzzleSlot("TTT", PuzzleStatus.COMPLETED), PuzzleSlot(null)),
    )

    @Test
    fun `puzzles go by their short names, blaze either way up`() {
        assertEquals("BLZ", MapInfoRules.abbreviation("Higher Or Lower"))
        assertEquals("BLZ", MapInfoRules.abbreviation("Lower Blaze"))
        assertEquals("QZ", MapInfoRules.abbreviation("Quiz"))
        assertEquals("TPM", MapInfoRules.abbreviation("Teleport Maze"))
        assertEquals("CRB", MapInfoRules.abbreviation("Creeper Beams"))
    }

    @Test
    fun `the secret total is the percent's once it's certain, and the rooms' until then`() {
        val rooms = listOf(room("A", 5), room("B", 7), room("A", 5))
        assertEquals(48 to true, MapInfoRules.secretTotal(SecretTotal(48, exact = true), rooms, allRoomsKnown = false))
        assertEquals(12 to false, MapInfoRules.secretTotal(SecretTotal(50, exact = false), rooms, allRoomsKnown = false))
        assertEquals(12 to true, MapInfoRules.secretTotal(null, rooms, allRoomsKnown = true))
    }

    @Test
    fun `legit puzzles stay hidden until the tab list names them`() {
        val slots = MapInfoRules.puzzleSlots(3, listOf(tab("Quiz", PuzzleStatus.COMPLETED), tab("???")), emptyList(), chatDone = emptySet())
        assertEquals(listOf(PuzzleSlot("QZ", PuzzleStatus.COMPLETED), PuzzleSlot(null), PuzzleSlot(null)), slots)
        assertEquals(2, MapInfoRules.unfinishedPuzzles(slots))
    }

    @Test
    fun `funny fills in the puzzles the world scan has found`() {
        val slots = MapInfoRules.puzzleSlots(3, listOf(tab("Quiz"), tab("???"), tab("???")), listOf("Quiz", "Higher Blaze"), chatDone = setOf("BLZ"))
        assertEquals(listOf(PuzzleSlot("QZ"), PuzzleSlot("BLZ", PuzzleStatus.COMPLETED), PuzzleSlot(null)), slots)
    }

    @Test
    fun `party chat says which puzzles are done, ahead of the tab list`() {
        assertEquals("TTT", MapInfoRules.puzzleDoneInParty("Party > [MVP+] Steve: Tic Tac Toe Done!"))
        assertEquals("TTT", MapInfoRules.puzzleDoneInParty("Party > Steve: ttt done"))
        assertEquals("WBD", MapInfoRules.puzzleDoneInParty("Party > Alex: [Odin] Water Board Solved"))
        assertEquals("BLZ", MapInfoRules.puzzleDoneInParty("Party > Alex: Blaze Done!"))
        assertEquals("CRB", MapInfoRules.puzzleDoneInParty("Party > Alex: Creeper Beams Done!"))
        assertEquals("IFL", MapInfoRules.puzzleDoneInParty("Party > Alex: ifl done"))
        assertEquals("TWD", MapInfoRules.puzzleDoneInParty("Party > Alex: three weirdos puzzle completed"))
        assertNull(MapInfoRules.puzzleDoneInParty("Party > Steve: is ttt done?"))
        assertNull(MapInfoRules.puzzleDoneInParty("Party > Steve: done"))
        assertNull(MapInfoRules.puzzleDoneInParty("Steve: ttt done"))
        // Done in chat turns a named puzzle green, and names one the tab list hasn't yet.
        val slots = MapInfoRules.puzzleSlots(3, listOf(tab("Tic Tac Toe"), tab("???"), tab("???")), emptyList(), chatDone = setOf("TTT", "WBD"))
        assertEquals(listOf(PuzzleSlot("TTT", PuzzleStatus.COMPLETED), PuzzleSlot("WBD", PuzzleStatus.COMPLETED), PuzzleSlot(null)), slots)
    }

    @Test
    fun `the lines read like Odin's Map Info, in the colors asked for`() {
        val lines = MapInfoRules.lines(info, puzzles = true)
        assertEquals("§7Secrets: §c12 §7- §e22 §7- §946?" to "§7Score: §c254", lines[0])
        // No Mimic on floor 5, crypts stop at 5, and bats count each player.
        assertEquals("§7Bonus: §aP §8| §a2B §8| §a5C" to "§7Deaths: §a0", lines[1])
        assertEquals("§7Puzzles: §aTTT §c???" to "", lines[2])
        assertEquals(2, MapInfoRules.lines(info, puzzles = false).size)
    }

    @Test
    fun `crypts go red, yellow, then green at 5`() {
        val bonus = { crypts: Int -> MapInfoRules.lines(info.copy(crypts = crypts, mimic = false), puzzles = false)[1].first }
        assertTrue(bonus(2).endsWith("§c2C"))
        assertTrue(bonus(4).endsWith("§e4C"))
        assertTrue(bonus(5).startsWith("§7Bonus: §cM"))
    }

    @Test
    fun `Paul counts as mayor or as minister`() {
        assertTrue(MapInfoRules.hasPaulPerk("""{"mayor":{"name":"Paul","perks":[{"name":"EZPZ"}]}}"""))
        assertTrue(MapInfoRules.hasPaulPerk("""{"mayor":{"name":"Diana","perks":[],"minister":{"name":"Paul","perk":{"name":"EZPZ"}}}}"""))
        assertFalse(MapInfoRules.hasPaulPerk("""{"mayor":{"name":"Diana","perks":[{"name":"Lucky!"}]}}"""))
        assertFalse(MapInfoRules.hasPaulPerk("not json"))
    }
}
