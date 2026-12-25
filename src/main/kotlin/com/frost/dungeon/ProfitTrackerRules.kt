package com.frost.dungeon

import kotlin.math.roundToLong

/**
 * The parts of the [ProfitTracker] kept free of Minecraft types so they're unit-testable: the runs
 * it records, reading a run's tooltip in the Croesus menu, matching that to a recorded run, and
 * adding a floor's runs up into what the tracker shows.
 */
object ProfitTrackerRules {
    private const val MINUTE = 60_000L
    private const val HOUR = 60 * MINUTE
    private const val DAY = 24 * HOUR

    /** A finished run: its floor ("M5", "F7", "E"), who played it, when you entered the dungeon,
     * when Mort said "Good luck", and when it ended. [chests] are the Croesus chests opened from it,
     * and [kismets] the Kismet Feathers used on it. */
    class TrackedRun(
        val id: String,
        val floor: String,
        val players: List<String>,
        val enteredAt: Long,
        val startedAt: Long,
        val endedAt: Long,
        val chests: MutableList<OpenedChest> = mutableListOf(),
        var kismets: Int = 0,
        // Croesus says its chests were opened, but not with Frost watching, so what was in them is unknown.
        var openedElsewhere: Boolean = false,
    ) {
        val looted: Boolean get() = chests.isNotEmpty()
    }

    /** A chest opened at Croesus: its name, the coins it cost, whether it took a Dungeon Chest Key,
     * what was in it, as its tooltip listed it, and when it was opened (0 if that isn't known). */
    class OpenedChest(val name: String, val cost: Long, val key: Boolean, val loot: List<CroesusLoot.LootLine>, val openedAt: Long = 0)

    /** How long Hypixel keeps a run's chests at Croesus, so a run left unopened past it is dropped. */
    const val CHEST_LIFETIME_MILLIS = 3 * DAY

    // A run's item in the Croesus menu: "Master Mode The Catacombs" or "The Catacombs", with lore like
    //   Floor V
    //   Players:
    //    Bdlt: Archer (47)
    //   Completed: 5 hours ago
    //   Opened Chest: Bedrock        (or "No chests opened yet!")
    private val PLAYER = Regex("^\\s*(\\w{1,16}): \\w+ \\(\\d+\\)$")
    private val COMPLETED = Regex("^Completed: (.+) ago$")
    private val AGO = Regex("^(a|an|one|\\d+)(?: few)? (second|minute|hour|day)s?$")
    private val OPENED = Regex("^Opened Chest: (\\w+)$")
    private val FLOOR = Regex("^Floor ([IVX]+)$")
    private const val NOT_OPENED = "No chests opened yet!"

    /** What a run's Croesus tooltip says: its floor, its players, roughly how long ago it was
     * finished (as a range, since it's only to the unit), and which chest was opened, if one was. */
    data class CroesusRun(val floor: String, val players: List<String>, val ago: LongRange?, val openedChest: String?)

    /** A run's tooltip, from its item's [name] and plain [lore], or null if it isn't one. */
    fun readCroesusRun(name: String, lore: List<String>): CroesusRun? {
        if (!name.endsWith("The Catacombs")) return null
        val master = name.startsWith("Master")
        val numeral = lore.firstNotNullOfOrNull { FLOOR.matchEntire(it.trim())?.groupValues?.get(1) }
        val floor = when {
            numeral != null -> (if (master) "M" else "F") + (romanNumber(numeral) ?: return null)
            lore.any { it.trim() == "Entrance" } -> "E"
            else -> return null
        }
        val players = lore.mapNotNull { PLAYER.matchEntire(it)?.groupValues?.get(1) }
        val ago = lore.firstNotNullOfOrNull { COMPLETED.matchEntire(it.trim())?.groupValues?.get(1) }?.let(::agoRange)
        val opened = lore.firstNotNullOfOrNull { OPENED.matchEntire(it.trim())?.groupValues?.get(1) }
        if (opened == null && lore.none { it.trim() == NOT_OPENED } && players.isEmpty()) return null
        return CroesusRun(floor, players, ago, opened)
    }

    /** "5 hours" as how long ago that can be, in millis: from 5 hours to just under 6, give or take a
     * little, since it's not known whether Hypixel rounds. "a few seconds" is under a minute. */
    fun agoRange(text: String): LongRange? {
        val match = AGO.matchEntire(text.trim().lowercase()) ?: return null
        val count = match.groupValues[1].toLongOrNull() ?: 1L
        val unit = when (match.groupValues[2]) {
            "second" -> return 0L..MINUTE
            "minute" -> MINUTE
            "hour" -> HOUR
            else -> DAY
        }
        val slack = unit / 2 + MINUTE
        return (count * unit - slack).coerceAtLeast(0)..(count + 1) * unit + slack
    }

    /** Whether two lists of players are the same party, allowing one name to differ - someone the
     * tab list missed, or who left before the end. */
    fun sameParty(a: List<String>, b: List<String>): Boolean {
        if (a.isEmpty() || b.isEmpty()) return true
        val left = a.map { it.lowercase() }.toSet()
        val common = b.count { it.lowercase() in left }
        return common >= minOf(left.size, b.size) - 1 && common >= 1
    }

    /** Whether recorded [run] could be the one Croesus shows as [shown], [now]. */
    fun couldBe(run: TrackedRun, shown: CroesusRun, now: Long): Boolean {
        if (run.floor != shown.floor || !sameParty(run.players, shown.players)) return false
        val ago = shown.ago ?: return true
        return now - run.endedAt in ago
    }

    /** Whether recorded [run]'s chests fit what Croesus says was opened from it: nothing yet, or a
     * chest it has (or none, if that was opened without Frost). */
    fun chestsFit(run: TrackedRun, shown: CroesusRun): Boolean = when (val opened = shown.openedChest) {
        null -> !run.looted
        else -> !run.looted || run.chests.any { it.name == opened }
    }

    /**
     * Which recorded run each of Croesus's runs is, [now]. [shown] is the menu's runs newest first,
     * across its pages, with null for anything that isn't one. Both lists go newest to oldest, so each
     * is paired with the newest recorded run that's still unpaired, older than the last one paired, and
     * fits it - same floor and party, finished about as long ago as it says, its chests as it says. A
     * run Frost didn't record pairs with nothing, so it can't throw the rest out of step.
     */
    fun assign(runs: List<TrackedRun>, shown: List<CroesusRun?>, now: Long): List<TrackedRun?> {
        val recorded = runs.sortedByDescending { it.endedAt }
        var next = 0
        return shown.map { croesus ->
            if (croesus == null) return@map null
            val at = (next until recorded.size).firstOrNull { couldBe(recorded[it], croesus, now) && chestsFit(recorded[it], croesus) }
                ?: return@map null
            next = at + 1
            recorded[at]
        }
    }

    /**
     * The recorded runs no longer waiting at Croesus, though Frost saw none of their chests opened: ones
     * Croesus, listing [shown], says have had a chest opened - and once [shown] is every run it has
     * ([complete]), any it doesn't list as still to open.
     */
    fun openedElsewhere(runs: List<TrackedRun>, shown: List<CroesusRun?>, now: Long, complete: Boolean = false): List<TrackedRun> {
        val pairs = shown.zip(assign(runs, shown, now))
        val unaccounted = runs.filter { !it.looted && !it.openedElsewhere }
        if (complete) {
            val waiting = pairs.mapNotNullTo(HashSet()) { (croesus, run) -> run?.takeIf { croesus?.openedChest == null } }
            return unaccounted.filter { it !in waiting }
        }
        return pairs.mapNotNull { (croesus, run) -> run?.takeIf { croesus?.openedChest != null && it in unaccounted } }
    }

    /** One drop's total across the runs: how many, and what they're worth (null if any can't be priced). */
    data class ItemTotal(val name: String, val formatted: String, val amount: Long, val value: Long?)

    /** [items] with the ones named in [order] first, in that order, and the rest after as they were. */
    fun ordered(items: List<ItemTotal>, order: List<String>): List<ItemTotal> {
        val rank = order.withIndex().associate { it.value to it.index }
        return items.sortedBy { rank[it.name] ?: Int.MAX_VALUE }
    }

    /** What the tracker shows for some runs. */
    data class Summary(
        val items: List<ItemTotal>,
        val chestCost: Long,
        val keys: Int,
        val keyCost: Long,
        val kismets: Int,
        val kismetCost: Long,
        val looted: Int,
        val unopened: Int,
        val profit: Long,
        val runMillis: Long,
        val realMillis: Long,
    ) {
        fun perHour(millis: Long): Long? = if (millis <= 0) null else (profit * HOUR.toDouble() / millis).roundToLong()
        val perRun: Long? get() = if (looted == 0) null else profit / looted
        val averageRunMillis: Long? get() = if (looted == 0) null else runMillis / looted
    }

    // A gap between runs longer than this is a break, not queueing.
    const val MAX_DOWNTIME_MILLIS = 5 * MINUTE

    /**
     * Adds up [runs]. [timeline] is every recorded run, of any floor, for the time between one run
     * and the next. Only runs with a chest opened count towards the totals and the time, since the
     * rest have nothing in them yet. [hidden] drops are left out of the profit.
     *
     * A run's time is from Mort's "Good luck" to its end. Its real time is from entering the dungeon
     * to entering the next one: queueing and warping count, a break longer than [MAX_DOWNTIME_MILLIS]
     * doesn't. The last run, or one before a break, gets the average downtime of the others.
     */
    fun summarize(
        runs: List<TrackedRun>,
        timeline: List<TrackedRun>,
        prices: CroesusLoot.Prices,
        keyPrice: Double?,
        kismetPrice: Double?,
        hidden: Set<String>,
    ): Summary {
        val looted = runs.filter { it.looted }
        val totals = LinkedHashMap<String, MutableTotal>()
        var chestCost = 0L
        var keys = 0
        for (run in looted) for (chest in run.chests) {
            chestCost += chest.cost
            if (chest.key) keys++
            for (line in chest.loot) {
                val name = CroesusDrops.dropName(line)
                val total = totals.getOrPut(name) { MutableTotal(name, line.formatted) }
                total.amount += amountOf(line.plain)
                val value = CroesusLoot.lineValue(line, prices)
                if (value == null) total.priced = false else total.value += value
            }
        }
        val items = totals.values
            .map { ItemTotal(it.name, it.formatted, it.amount, if (it.priced) it.value.roundToLong() else null) }
            .sortedWith(compareByDescending<ItemTotal> { it.value ?: -1L }.thenBy { it.name })
        val kismets = looted.sumOf { it.kismets }
        val keyCost = ((keyPrice ?: 0.0) * keys).roundToLong()
        val kismetCost = ((kismetPrice ?: 0.0) * kismets).roundToLong()
        val value = items.filter { it.name !in hidden }.sumOf { it.value ?: 0 }

        val downtimes = downtimes(timeline)
        val known = downtimes.values.filterNotNull()
        val usualDowntime = if (known.isEmpty()) 0L else known.sum() / known.size
        val runMillis = looted.sumOf { (it.endedAt - it.startedAt).coerceAtLeast(0) }
        val realMillis = looted.sumOf { run -> (run.endedAt - run.enteredAt).coerceAtLeast(0) + (downtimes[run.id] ?: usualDowntime) }
        return Summary(
            items, chestCost, keys, keyCost, kismets, kismetCost, looted.size, runs.count { !it.looted && !it.openedElsewhere },
            value - chestCost - keyCost - kismetCost, runMillis, realMillis,
        )
    }

    /** Each run's time from its end to entering the next, or null when it's the last or that was a break. */
    fun downtimes(timeline: List<TrackedRun>): Map<String, Long?> {
        val sorted = timeline.sortedBy { it.enteredAt }
        return sorted.indices.associate { i ->
            val gap = sorted.getOrNull(i + 1)?.let { it.enteredAt - sorted[i].endedAt }
            sorted[i].id to gap?.takeIf { it in 0..MAX_DOWNTIME_MILLIS }
        }
    }

    private class MutableTotal(val name: String, val formatted: String) {
        var amount = 0L
        var value = 0.0
        var priced = true
    }

    private val AMOUNT = Regex("^.+ x([\\d,]+)$")

    /** How many a loot line is: "Undead Essence x87" is 87, anything else 1. */
    fun amountOf(plain: String): Long = AMOUNT.matchEntire(plain.trim())?.groupValues?.get(1)?.replace(",", "")?.toLongOrNull() ?: 1L

    // Skyblock's rarity colors.
    private val RARITY_COLORS = mapOf(
        "COMMON" to "§f", "UNCOMMON" to "§a", "RARE" to "§9", "EPIC" to "§5", "LEGENDARY" to "§6",
        "MYTHIC" to "§d", "DIVINE" to "§b", "SPECIAL" to "§c", "VERY_SPECIAL" to "§c", "ULTIMATE" to "§4",
    )

    // Ultimate enchantments, whose books show pink. Wise and Jerry are named "Ultimate Wise" and "Ultimate Jerry".
    private val ULTIMATE_ENCHANTS = setOf(
        "Bank", "Bobbin' Time", "Chimera", "Combo", "Duplex", "Fatal Tempo", "Flash", "Flowstate", "Habanero Tactics",
        "Inferno", "Last Stand", "Legion", "No Pain No Gain", "One For All", "Refrigerate", "Rend", "Soul Eater",
        "Swarm", "The One", "Wisdom",
    )
    private val BOOK_NAME = Regex("""^Enchanted Book \((.+?)(?: [IVXLC]+)?\)$""")

    /** The color a drop called [name] is shown in: pink and bold for an ultimate enchantment's book, else its
     * rarity's color by [tier] (like "EPIC"), else the color it came in, [formatted], else white. */
    fun dropColor(name: String, formatted: String, tier: String?): String {
        BOOK_NAME.matchEntire(name)?.groupValues?.get(1)?.let { enchant ->
            if (enchant in ULTIMATE_ENCHANTS || enchant.startsWith("Ultimate ")) return "§d§l"
        }
        return tier?.let(RARITY_COLORS::get) ?: leadingColor(formatted).ifEmpty { "§f" }
    }

    /** The color codes a loot line starts with, like "§9" or "§6§l", for showing its name the same way. */
    fun leadingColor(formatted: String): String = Regex("^(?:§.)+").find(formatted)?.value.orEmpty()

    /** A duration as "5:12", or "1:05:12" past an hour. */
    fun formatDuration(millis: Long): String {
        val seconds = (millis / 1000).coerceAtLeast(0)
        val (h, m, s) = Triple(seconds / 3600, seconds / 60 % 60, seconds % 60)
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
    }

    /** Coins in short, like "1.25M", "340k" or "-2.1M". */
    fun formatCoins(coins: Long): String {
        val abs = kotlin.math.abs(coins)
        val sign = if (coins < 0) "-" else ""
        return sign + when {
            abs >= 1_000_000_000 -> "%.2fB".format(abs / 1e9)
            abs >= 1_000_000 -> "%.2fM".format(abs / 1e6)
            abs >= 10_000 -> "${abs / 1000}k"
            abs >= 1_000 -> "%.1fk".format(abs / 1e3)
            else -> "$abs"
        }
    }

    private fun romanNumber(text: String): Int? = mapOf("I" to 1, "II" to 2, "III" to 3, "IV" to 4, "V" to 5, "VI" to 6, "VII" to 7)[text]
}
