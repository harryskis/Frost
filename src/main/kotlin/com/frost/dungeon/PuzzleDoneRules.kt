package com.frost.dungeon

/**
 * The decisions behind [PuzzleDone], kept free of Minecraft types so they're unit-testable:
 * which puzzle a chat line is about, when a puzzle has just been finished, and whether the party's
 * already been told.
 */
object PuzzleDoneRules {
    /**
     * A puzzle with a done message. [rooms] are its rooms' names, [chatWords] what Hypixel's
     * "PUZZLE SOLVED!" and "PUZZLE FAIL!" lines say about it, and [said] the party messages -
     * Frost's own and other mods' - that mean it's been announced.
     */
    enum class Puzzle(val message: String, val rooms: Set<String>, val chatWords: String, val said: Set<String>) {
        BLAZE("Blaze Done!", setOf("Higher Blaze", "Lower Blaze"), "Blaze", setOf("blaze done", "blaze puzzle solved")),
        TIC_TAC_TOE("Tic Tac Toe Done!", setOf("Tic Tac Toe"), "Tic Tac Toe", setOf("tic tac toe done", "ttt done")),
        CREEPER_BEAMS("Creeper Beams Done!", setOf("Creeper Beams"), "Creeper", setOf("creeper beams done", "beams done", "creeper done")),
        ;

        companion object {
            fun byRoom(name: String?): Puzzle? = name?.let { room -> entries.firstOrNull { room in it.rooms } }
        }
    }

    // "PUZZLE SOLVED! Bdlt tied Tic Tac Toe! Good job!", "PUZZLE FAIL! Bdlt killed a Blaze in the wrong order!"
    private val SOLVED = Regex("""^PUZZLE SOLVED! (\w{1,16}) (.+)$""")
    private val FAILED = Regex("""^PUZZLE FAIL! (\w{1,16}) (.+)$""")

    /** Who Hypixel's "PUZZLE SOLVED!" line credits, and for which of these puzzles, or null. */
    fun solvedInChat(text: String): Pair<Puzzle, String>? = puzzleLine(SOLVED, text)

    /** Which of these puzzles Hypixel's "PUZZLE FAIL!" line is about, or null. */
    fun failedInChat(text: String): Puzzle? = puzzleLine(FAILED, text)?.first

    private fun puzzleLine(regex: Regex, text: String): Pair<Puzzle, String>? {
        val match = regex.find(text.trim()) ?: return null
        val (name, rest) = match.destructured
        val puzzle = Puzzle.entries.firstOrNull { rest.contains(it.chatWords, ignoreCase = true) } ?: return null
        return puzzle to name
    }

    // "Party > [MVP+] Bdlt: Blaze Done!"
    private val PARTY = Regex("""^Party > (?:\[[^\]]+] )*\w{1,16}: (.+)$""")

    /** Which puzzle a party chat line says is done, or null - so it's never announced twice. */
    fun announcedInParty(text: String): Puzzle? {
        val said = PARTY.find(text.trim())?.groupValues?.get(1)?.trim()?.lowercase()?.trimEnd('!', '.') ?: return null
        return Puzzle.entries.firstOrNull { said in it.said }
    }

    /** The Blaze puzzle is finished the moment the last of its blazes dies: there were some in the
     * room as last seen, [previous], and now there are none. Null if you weren't in the room. */
    fun lastBlazeKilled(previous: Int?, now: Int): Boolean = previous != null && previous > 0 && now == 0

    /** After a failed Blaze, whether its blazes have been cleared away or brought back by an Architect's First
     * Draft since last seen, [previous] - null if you weren't in the room: there are none now, or more. */
    fun blazesReset(previous: Int?, now: Int): Boolean = previous != null && (now == 0 || now > previous)

    /** Creeper Beams is finished the moment its reward chest appears: there are more chests in the
     * room than as last seen, [previous] - null if you weren't in the room. */
    fun chestAppeared(previous: Int?, now: Int): Boolean = previous != null && now > previous

    /** Creeper Beams is finished the moment its last beam connects, when the creeper starts to
     * ignite: it wasn't as last seen, [previous] - null if you weren't in the room. */
    fun creeperIgnited(previous: Boolean?, now: Boolean): Boolean = previous == false && now

    /** One mark on the Tic Tac Toe board: where its item frame hangs - [across] the wall and
     * [height] up it, in blocks - and [mark], 'X' or 'O'. */
    data class Mark(val across: Int, val height: Int, val mark: Char)

    private const val BOARD = 3
    private const val LAST_PLAYER_MOVE = BOARD * BOARD - 1

    /**
     * The board's 3 by 3 cells from its [marks], null for an empty one - or null if they don't
     * make a board. Which way round it's read doesn't matter, as a mirrored board has the same
     * lines. Needs a mark in every row and column, which there always is with 8 of 9 cells filled.
     */
    fun board(marks: List<Mark>): List<List<Char?>>? {
        val columns = marks.map { it.across }.distinct().sorted()
        val rows = marks.map { it.height }.distinct().sortedDescending()
        if (columns.size != BOARD || rows.size != BOARD) return null
        val cells = List(BOARD) { MutableList<Char?>(BOARD) { null } }
        for (mark in marks) cells[rows.indexOf(mark.height)][columns.indexOf(mark.across)] = mark.mark
        return cells
    }

    /** The bot moves first, so its mark is the one there's more of while it's your turn. */
    fun botMark(marks: List<Mark>): Char? {
        if (marks.size % 2 == 0) return null
        return marks.groupingBy { it.mark }.eachCount().maxByOrNull { it.value }?.key
    }

    /**
     * Whether you've just made the last move of a game the bot can only tie: 8 cells filled -
     * the bot goes first, so the 8th is yours - and its last move, into the one empty cell, can't
     * win it. Hypixel takes a few seconds to make that move and call it solved, but it's done.
     */
    fun tieLocked(board: List<List<Char?>>, bot: Char): Boolean {
        val empty = board.flatMapIndexed { row, cells -> cells.indices.filter { cells[it] == null }.map { row to it } }
        if (empty.size != 1 || board.flatten().count { it != null } != LAST_PLAYER_MOVE) return false
        val (row, column) = empty.single()
        val after = board.mapIndexed { r, cells -> cells.mapIndexed { c, cell -> if (r == row && c == column) bot else cell } }
        return lines(after).none { line -> line.all { it == bot } }
    }

    private fun lines(board: List<List<Char?>>): List<List<Char?>> {
        val range = 0 until BOARD
        return board +
            range.map { c -> range.map { board[it][c] } } +
            listOf(range.map { board[it][it] }, range.map { board[it][BOARD - 1 - it] })
    }
}
