package com.frost.dungeon

import com.frost.parsing.PuzzleStatus
import com.frost.parsing.PuzzleStatusUpdate
import com.google.gson.JsonParser

/** One puzzle on the Map Info's puzzles line. [name] is null while it's still "???". */
data class PuzzleSlot(val name: String?, val status: PuzzleStatus = PuzzleStatus.INCOMPLETE)

/**
 * What the Map Info under the dungeon map shows. [totalSecrets] is [totalCertain] once it's been
 * confirmed, and otherwise only what the rooms on the map add up to so far. [mimic] is null on
 * floors without one.
 */
data class MapInfoData(
    val foundSecrets: Int,
    val secretsUntil300: Int,
    val totalSecrets: Int,
    val totalCertain: Boolean,
    val score: Int,
    val mimic: Boolean?,
    val prince: Boolean,
    val bats: Int,
    val crypts: Int,
    val deaths: Int,
    val floorNumber: Int,
    val puzzles: List<PuzzleSlot>,
)

/**
 * The Map Info's rules, kept free of Minecraft types so they're unit-testable: the dungeon's
 * secret total, the puzzles line, and the lines themselves, in Minecraft's color codes.
 */
object MapInfoRules {
    private const val MAX_CRYPTS = 5
    private const val ENOUGH_CRYPTS = 5
    private const val SOME_CRYPTS = 3
    private const val S_PLUS = 300
    private const val S = 270
    private const val LATE_FLOOR = 6
    private const val UNKNOWN = "???"

    /** Each puzzle's short name, by its tab list or room name. */
    private val ABBREVIATIONS = mapOf(
        "higher or lower" to "BLZ",
        "higher blaze" to "BLZ",
        "lower blaze" to "BLZ",
        "quiz" to "QZ",
        "tic tac toe" to "TTT",
        "boulder" to "BDR",
        "ice path" to "IPT",
        "ice fill" to "IFL",
        "three weirdos" to "TWD",
        "teleport maze" to "TPM",
        "water board" to "WBD",
        "creeper beams" to "CRB",
    )

    // What players call the puzzles in party chat, on top of their full names and short names.
    private val CHAT_NAMES = mapOf(
        "blaze" to "BLZ", "blazes" to "BLZ", "higher" to "BLZ", "lower" to "BLZ",
        "trivia" to "QZ",
        "ttt" to "TTT", "tictactoe" to "TTT", "tic-tac-toe" to "TTT",
        "boulders" to "BDR",
        "icepath" to "IPT", "silverfish" to "IPT",
        "icefill" to "IFL",
        "weirdos" to "TWD", "3 weirdos" to "TWD",
        "tp maze" to "TPM", "tpmaze" to "TPM", "teleport" to "TPM",
        "water" to "WBD", "waterboard" to "WBD", "wb" to "WBD",
        "creeper" to "CRB", "beams" to "CRB", "creeper beam" to "CRB",
    )
    private val SHORT_NAMES = ABBREVIATIONS.values.toSet()
    private val DONE_WORDS = setOf("done", "solved", "completed", "complete", "finished", "cleared")
    private val PARTY_MESSAGE = Regex("^Party > (?:\\[[^]]+] )*\\w{1,16}(?: [^\\w\\s:]{1,2})?: (.+)\$")
    private val LEADING_TAG = Regex("^(?:\\[[^]]*]|\\([^)]*\\))\\s*")
    private val TRAILING_PUNCTUATION = Regex("[!.]+\$")
    private val SPACES = Regex("\\s+")

    /**
     * The short name of the puzzle a party member says is done - "Tic Tac Toe Done!", "ttt done",
     * "[Odin] Water Board Solved" - or null. Like the Mimic and prince messages, it has to be just
     * that, so "is ttt done?" doesn't count.
     */
    fun puzzleDoneInParty(rawText: String): String? {
        val said = PARTY_MESSAGE.find(rawText.trim())?.groupValues?.get(1)?.trim()?.lowercase()
            ?.replace(LEADING_TAG, "")?.replace(TRAILING_PUNCTUATION, "")?.replace(SPACES, " ") ?: return null
        val words = said.split(" ")
        if (words.size < 2 || words.last() !in DONE_WORDS) return null
        val puzzle = words.dropLast(1).joinToString(" ").removeSuffix(" puzzle")
        return ABBREVIATIONS[puzzle] ?: CHAT_NAMES[puzzle] ?: puzzle.uppercase().takeIf { it in SHORT_NAMES }
    }

    fun abbreviation(name: String): String =
        ABBREVIATIONS[name.trim().lowercase()] ?: name.filter(Char::isLetter).take(3).uppercase()

    /**
     * The dungeon's total secrets, and whether it's certain. The tab list's percent wins once it
     * can only mean one total. Otherwise it's what the [rooms] on the map add up to, certain only
     * once [allRoomsKnown].
     */
    fun secretTotal(fromPercent: SecretTotal?, rooms: Collection<RoomDatabase.RoomInfo>, allRoomsKnown: Boolean): Pair<Int, Boolean> {
        if (fromPercent != null && fromPercent.exact) return fromPercent.count to true
        return rooms.distinct().sumOf { it.secrets } to allRoomsKnown
    }

    /**
     * The puzzles line's slots: one per puzzle the tab list counts, in its order. A puzzle the tab
     * list hasn't named yet is "???", unless the world scan has found it ([scanned], Funny only).
     * [chatDone] are puzzles the chat has said are done, by short name: they count as done before
     * the tab list catches up, and fill in a "???" the tab list hasn't named yet.
     */
    fun puzzleSlots(count: Int, tab: List<PuzzleStatusUpdate>, scanned: List<String>, chatDone: Set<String>): List<PuzzleSlot> {
        val named = tab.filter { it.puzzleName != UNKNOWN }
        val seen = named.map { abbreviation(it.puzzleName) }.toMutableSet()
        val extra = (scanned.map(::abbreviation) + chatDone).filter(seen::add).toMutableList()
        val slots = tab.map { entry ->
            if (entry.puzzleName == UNKNOWN) PuzzleSlot(extra.removeFirstOrNull(), PuzzleStatus.INCOMPLETE)
            else PuzzleSlot(abbreviation(entry.puzzleName), entry.status)
        }.toMutableList()
        while (slots.size < count) slots += PuzzleSlot(extra.removeFirstOrNull())
        return slots.take(count.coerceAtLeast(tab.size)).map {
            if (it.name in chatDone && it.status != PuzzleStatus.FAILED) it.copy(status = PuzzleStatus.COMPLETED) else it
        }
    }

    private const val PAUL_PERK = "EZPZ"

    /** Whether the mayor, or the minister, has Paul's EZPZ perk, from Hypixel's election data. */
    fun hasPaulPerk(json: String): Boolean = runCatching {
        val mayor = JsonParser.parseString(json).asJsonObject.getAsJsonObject("mayor") ?: return false
        val perks = mayor.getAsJsonArray("perks")?.map { it.asJsonObject.get("name")?.asString }.orEmpty()
        val minister = mayor.getAsJsonObject("minister")?.getAsJsonObject("perk")?.get("name")?.asString
        PAUL_PERK in perks || minister == PAUL_PERK
    }.getOrDefault(false)

    /** Puzzles that still cost score: anything not completed, the ones not found yet included. */
    fun unfinishedPuzzles(slots: List<PuzzleSlot>): Int = slots.count { it.status != PuzzleStatus.COMPLETED }

    /** The Map Info's lines, each as the text to the left and the text to the right. */
    fun lines(info: MapInfoData, puzzles: Boolean): List<Pair<String, String>> {
        val total = "${info.totalSecrets}${if (info.totalCertain) "" else "?"}"
        val secrets = "§7Secrets: §c${info.foundSecrets} §7- §e${info.secretsUntil300} §7- §9$total"
        val score = "§7Score: ${scoreColor(info.score)}${info.score}"
        val bonus = buildList {
            info.mimic?.let { add("${found(it)}M") }
            add("${found(info.prince)}P")
            add("${found(info.bats > 0)}${info.bats}B")
            add(crypts(info.crypts))
        }.joinToString(" §8| ", prefix = "§7Bonus: ")
        val deaths = "§7Deaths: ${deathColor(info.deaths, info.floorNumber)}${info.deaths}"
        val lines = mutableListOf(secrets to score, bonus to deaths)
        if (puzzles) lines += puzzleLine(info.puzzles) to ""
        return lines
    }

    fun puzzleLine(slots: List<PuzzleSlot>): String {
        if (slots.isEmpty()) return "§7Puzzles: §8None"
        return slots.joinToString(" ", prefix = "§7Puzzles: ") { slot ->
            val color = if (slot.status == PuzzleStatus.COMPLETED) "§a" else "§c"
            color + (slot.name ?: UNKNOWN)
        }
    }

    private fun found(done: Boolean) = if (done) "§a" else "§c"

    private fun crypts(count: Int): String {
        val shown = count.coerceAtMost(MAX_CRYPTS)
        val color = when {
            shown >= ENOUGH_CRYPTS -> "§a"
            shown >= SOME_CRYPTS -> "§e"
            else -> "§c"
        }
        return "$color${shown}C"
    }

    private fun scoreColor(score: Int) = when {
        score >= S_PLUS -> "§a"
        score >= S -> "§e"
        else -> "§c"
    }

    /** As Odin colors deaths: green for none, then yellow, red and dark red as they cost more. */
    private fun deathColor(deaths: Int, floor: Int): String {
        val late = floor >= LATE_FLOOR
        return when {
            deaths == 0 -> "§a"
            deaths <= if (late) 3 else 2 -> "§e"
            deaths == if (late) 4 else 3 -> "§c"
            else -> "§4"
        }
    }
}
