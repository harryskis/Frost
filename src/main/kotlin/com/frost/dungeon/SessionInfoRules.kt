package com.frost.dungeon

import com.frost.party.PartyClassRules
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

/** The pure parts of Session Info: reading XP from a run's summary, and how its numbers are written. */
object SessionInfoRules {
    const val CATACOMBS = "Catacombs"
    val CLASSES = listOf("Archer", "Berserk", "Healer", "Mage", "Tank")

    // "+62,123 Catacombs Experience" or "+50,123 Mage Experience" in a run's summary. It has to be the
    // whole line, so a player can't fake one: their name would come first.
    private val XP_LINE = Regex("^\\+([\\d,]+(?:\\.\\d+)?) (Catacombs|Archer|Berserk|Healer|Mage|Tank) (?:Experience|Exp|XP)\\b.*$")


    // A party member asking for downtime after this run, the way Odin's !dt works: "!dt", maybe with a reason.
    private val DOWNTIME_REQUEST = Regex("^Party > (?:\\[[^]]+] )*\\w{1,16}(?: [^\\w\\s:]{1,2})?: !dt(?:\\s.*)?$", RegexOption.IGNORE_CASE)

    /** Whether [rawText] is someone in party chat typing "!dt", like "!dt food". */
    fun isDowntimeRequest(rawText: String): Boolean = DOWNTIME_REQUEST.matches(rawText.trim())

    // You leaving the party (or being kicked from it), and the party being disbanded.
    private val PARTY_GONE = listOf(
        Regex("^You left the party\\.$"),
        Regex("^You have been kicked from the party by .+$"),
        Regex("^The party was disbanded because .+$"),
        Regex("^(?:\\[[^]]+] )?\\w{1,16} has disbanded the party!$"),
    )

    /**
     * Whether [rawText] makes the gap after this run downtime: someone typing "!dt", someone leaving
     * the party (left, removed, or kicked for being offline), you leaving it or being kicked, or the
     * party being disbanded - each means waiting before the next run.
     */
    fun startsDowntime(rawText: String): Boolean {
        val text = rawText.trim()
        return isDowntimeRequest(text) || PartyClassRules.parse(text, null) is PartyClassRules.Event.Left || PARTY_GONE.any { it.matches(text) }
    }

    data class Xp(val skill: String, val amount: Double)

    /** The XP a summary line gives, or null if it isn't one. */
    fun parseXp(line: String): Xp? {
        val match = XP_LINE.matchEntire(line.trim()) ?: return null
        val amount = match.groupValues[1].replace(",", "").toDoubleOrNull() ?: return null
        return Xp(match.groupValues[2], amount)
    }

    /** The color each class is known by - Archer orange, Berserk dark red, Healer pink, Mage aqua, Tank
     * green - and Catacombs dark aqua. */
    fun color(skill: String): String = when (skill) {
        "Archer" -> "§6"
        "Berserk" -> "§4"
        "Healer" -> "§d"
        "Mage" -> "§b"
        "Tank" -> "§2"
        else -> "§3"
    }

    private val UNITS = listOf("", "k", "m", "b", "t")

    /** A number in 3 digits: 999, 6.65k, 66.5k, 665k, 8.41m. */
    fun compact(value: Double): String {
        val sign = if (value < 0) "-" else ""
        val size = abs(value)
        if (size < 999.5) return sign + size.roundToLong()
        var scaled = size
        var unit = 0
        while (unit < UNITS.lastIndex && scaled >= 999.5) {
            scaled /= 1000
            unit++
        }
        val pattern = when {
            scaled < 9.995 -> "%.2f"
            scaled < 99.95 -> "%.1f"
            else -> "%.0f"
        }
        return sign + pattern.format(Locale.US, scaled) + UNITS[unit]
    }

    /** Downtime like "41s", "3m 41s" or "1h 3m 41s". */
    fun formatDowntime(millis: Long): String {
        val seconds = (millis / 1000).coerceAtLeast(0)
        val (h, m, s) = Triple(seconds / 3600, seconds / 60 % 60, seconds % 60)
        return when {
            h > 0 -> "${h}h ${m}m ${s}s"
            m > 0 -> "${m}m ${s}s"
            else -> "${s}s"
        }
    }


    /** Session Info's lines, by id, in their usual order, and what each is called in its settings. */
    val LINES = linkedMapOf(
        "runs" to "Runs Completed",
        "time" to "Avg. Time",
        "profit" to "Profit",
        "xp" to "XP Gain",
        "downtime" to "Total Downtime",
    )

    /** The line ids to show: in [order] (any it leaves out go at the end, in their usual place),
     * without the [hidden] ones. */
    fun shownLines(order: List<String>, hidden: Set<String>): List<String> =
        (order.filter { it in LINES } + LINES.keys.filter { it !in order }).distinct().filter { it !in hidden }

    /** How many runs an hour at an average of [averageMillis] each: an hour over the average. */
    fun runsPerHour(averageMillis: Long): Double? = if (averageMillis <= 0) null else 3_600_000.0 / averageMillis

    /** About how long the next dungeon takes to load between runs. */
    const val LOAD_MILLIS = 8_000L

    /** Profit an hour at [perRun] a run, each run taking [averageMillis] plus [LOAD_MILLIS] to load the next. */
    fun profitPerHour(perRun: Double, averageMillis: Long): Double? = runsPerHour(averageMillis + LOAD_MILLIS)?.let { perRun * it }

    /** The session's length in the heading: "1h 45m", "12m 5s" or "40s". */
    fun formatSessionTime(millis: Long): String {
        val seconds = (millis / 1000).coerceAtLeast(0)
        val (h, m, s) = Triple(seconds / 3600, seconds / 60 % 60, seconds % 60)
        return when {
            h > 0 -> "${h}h ${m}m"
            m > 0 -> "${m}m ${s}s"
            else -> "${s}s"
        }
    }

    /**
     * When a session has been running, from [start]: it can be paused and resumed, and only what
     * happens while it's running counts - runs that end then, and the time.
     */
    class SessionClock(val start: Long) {
        // Finished stretches of running, each from its first millisecond to the one after its last.
        private val stretches = mutableListOf<Pair<Long, Long>>()
        private var runningSince: Long? = start

        val paused: Boolean get() = runningSince == null

        fun pause(now: Long) {
            val since = runningSince ?: return
            stretches += since to now.coerceAtLeast(since)
            runningSince = null
        }

        fun resume(now: Long) {
            if (runningSince == null) runningSince = now
        }

        /** Whether the session was running at [time]. */
        fun runningAt(time: Long): Boolean =
            stretches.any { (from, to) -> time in from until to } || runningSince?.let { time >= it } == true

        /** How much of the time from [from] to [to] the session was running for. */
        fun runningMillis(from: Long, to: Long): Long {
            if (to <= from) return 0
            val all = stretches + listOfNotNull(runningSince?.let { it to Long.MAX_VALUE })
            return all.sumOf { (start, end) -> (minOf(end, to) - maxOf(start, from)).coerceAtLeast(0) }
        }
    }
    /** How many of something per hour, over [millis]. */
    fun perHour(amount: Double, millis: Long): Double? = if (millis <= 0) null else amount * 3_600_000.0 / millis

    /** The session's profit: what each run with its chests opened really made, and a rough guess for
     * the rest - their floor's usual profit per run. [estimated] is whether any of it is a guess. */
    data class Profit(val coins: Long, val estimated: Boolean, val known: Boolean)

    fun <R> profit(runs: List<R>, real: (R) -> Long?, usual: (R) -> Long?): Profit {
        var coins = 0L
        var estimated = false
        var known = false
        for (run in runs) {
            val made = real(run)
            if (made != null) {
                coins += made
                known = true
                continue
            }
            val guess = usual(run) ?: continue
            coins += guess
            estimated = true
            known = true
        }
        return Profit(coins, estimated, known)
    }

    // ---- When it shows ----

    const val SHOW_ALWAYS = "always"
    const val SHOW_INVENTORY = "inventory"
    const val SHOW_BOSS = "boss"

    /** The choices for the Dungeon Hub, which are one or the other (or neither), and for runs, any of. */
    val HUB_SHOW = linkedMapOf(SHOW_ALWAYS to "Always", SHOW_INVENTORY to "Inventory")
    val RUN_SHOW = linkedMapOf(SHOW_ALWAYS to "Always", SHOW_INVENTORY to "Inventory", SHOW_BOSS to "Bossfight")
    val DEFAULT_SHOW = listOf(SHOW_ALWAYS)

    enum class Place { HUB, RUN, ELSEWHERE }

    /**
     * Whether Session Info shows at [place] with [chosen] picked for it: when any of them holds -
     * always, with your [inventory] open, or (in a run) [inBoss].
     */
    fun shows(place: Place, chosen: Set<String>, inventory: Boolean, inBoss: Boolean): Boolean = when (place) {
        Place.ELSEWHERE -> false
        Place.HUB -> SHOW_ALWAYS in chosen || (inventory && SHOW_INVENTORY in chosen)
        Place.RUN -> SHOW_ALWAYS in chosen || (inventory && SHOW_INVENTORY in chosen) || (inBoss && SHOW_BOSS in chosen)
    }

}
