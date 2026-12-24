package com.frost.dungeon

import com.frost.dungeon.PuzzleDoneRules.Puzzle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PuzzleDoneRulesTest {
    @Test
    fun `puzzle rooms are matched to their puzzle`() {
        assertEquals(Puzzle.BLAZE, Puzzle.byRoom("Higher Blaze"))
        assertEquals(Puzzle.BLAZE, Puzzle.byRoom("Lower Blaze"))
        assertEquals(Puzzle.CREEPER_BEAMS, Puzzle.byRoom("Creeper Beams"))
        assertNull(Puzzle.byRoom("Water Board"))
        assertNull(Puzzle.byRoom(null))
    }

    @Test
    fun `Hypixel's solved and failed lines name the puzzle`() {
        assertEquals(Puzzle.TIC_TAC_TOE to "Bdlt", PuzzleDoneRules.solvedInChat("PUZZLE SOLVED! Bdlt tied Tic Tac Toe! Good job!"))
        assertNull(PuzzleDoneRules.solvedInChat("PUZZLE SOLVED! Bdlt wasn't fooled by Melrose! Good job!"))
        assertEquals(Puzzle.BLAZE, PuzzleDoneRules.failedInChat("PUZZLE FAIL! Bdlt killed a Blaze in the wrong order! Yikes!"))
    }

    @Test
    fun `a done message from anyone in the party counts, Frost's or another mod's`() {
        assertEquals(Puzzle.BLAZE, PuzzleDoneRules.announcedInParty("Party > [MVP+] guans: Blaze Done!"))
        assertEquals(Puzzle.BLAZE, PuzzleDoneRules.announcedInParty("Party > noon: Blaze puzzle solved!"))
        assertEquals(Puzzle.CREEPER_BEAMS, PuzzleDoneRules.announcedInParty("Party > noon: Creeper Beams Done!"))
        assertEquals(Puzzle.TIC_TAC_TOE, PuzzleDoneRules.announcedInParty("Party > noon: tic tac toe done"))
        assertNull(PuzzleDoneRules.announcedInParty("Party > noon: is blaze done yet?"))
        assertNull(PuzzleDoneRules.announcedInParty("Blaze Done!"))
    }

    @Test
    fun `blaze is done the tick the last one dies in front of you`() {
        assertTrue(PuzzleDoneRules.lastBlazeKilled(1, 0))
        assertFalse(PuzzleDoneRules.lastBlazeKilled(3, 2))
        // Walking in after it's done, or with none loaded yet.
        assertFalse(PuzzleDoneRules.lastBlazeKilled(null, 0))
        assertFalse(PuzzleDoneRules.lastBlazeKilled(0, 0))
    }

    /** A board from rows of text, top row first: "XO.", with '.' for an empty cell. */
    private fun marks(vararg rows: String): List<PuzzleDoneRules.Mark> = rows.flatMapIndexed { row, cells ->
        cells.mapIndexedNotNull { column, cell -> if (cell == '.') null else PuzzleDoneRules.Mark(10 + column, 72 - row, cell) }
    }

    @Test
    fun `tic tac toe is done on your last move, when the bot can only tie`() {
        // Bot is O and went first; your 8th mark leaves it one cell that can't win.
        val tied = marks("OXO", "XXO", "O.X")
        assertEquals(true, PuzzleDoneRules.tieLocked(PuzzleDoneRules.board(tied)!!, 'O'))
        // A blunder: the bot's last move completes its column.
        val lost = marks("OXX", "OX.", "OOX").let { PuzzleDoneRules.board(it)!! }
        assertFalse(PuzzleDoneRules.tieLocked(lost, 'O'))
        // Not the last move yet.
        assertFalse(PuzzleDoneRules.tieLocked(PuzzleDoneRules.board(marks("OX.", "XO.", "O.X"))!!, 'O'))
    }

    @Test
    fun `the bot's mark is the one there's more of on your turn`() {
        assertEquals('O', PuzzleDoneRules.botMark(marks("O..", "...", "...")))
        assertEquals('X', PuzzleDoneRules.botMark(marks("XOX", ".X.", "O..")))
        assertNull(PuzzleDoneRules.botMark(marks("XO.", "...", "...")))
    }

    @Test
    fun `creeper beams is done the tick its chest appears in front of you`() {
        assertTrue(PuzzleDoneRules.chestAppeared(0, 1))
        assertTrue(PuzzleDoneRules.chestAppeared(1, 2))
        // Walking in after it's done.
        assertFalse(PuzzleDoneRules.chestAppeared(null, 1))
        assertFalse(PuzzleDoneRules.chestAppeared(1, 1))
    }

    @Test
    fun `creeper beams is done the tick the creeper starts to ignite`() {
        assertTrue(PuzzleDoneRules.creeperIgnited(false, true))
        assertFalse(PuzzleDoneRules.creeperIgnited(null, true))
        assertFalse(PuzzleDoneRules.creeperIgnited(true, true))
        assertFalse(PuzzleDoneRules.creeperIgnited(false, false))
    }

    @Test
    fun `a failed Blaze is reset once its blazes vanish or come back`() {
        // Failing clears them away, and a First Draft brings them back.
        assertTrue(PuzzleDoneRules.blazesReset(previous = 6, now = 0))
        assertTrue(PuzzleDoneRules.blazesReset(previous = 0, now = 10))
        assertTrue(PuzzleDoneRules.blazesReset(previous = 3, now = 10))
        // Still the old ones, or just walked in.
        assertFalse(PuzzleDoneRules.blazesReset(previous = 6, now = 5))
        assertFalse(PuzzleDoneRules.blazesReset(previous = null, now = 10))
        // Hypixel's fail line names the puzzle.
        assertEquals(Puzzle.BLAZE, PuzzleDoneRules.failedInChat("PUZZLE FAIL! Steve killed a Blaze in the wrong order! Yikes!"))
    }
}
