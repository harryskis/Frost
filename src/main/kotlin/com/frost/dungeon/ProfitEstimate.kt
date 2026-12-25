package com.frost.dungeon

import com.frost.dungeon.ProfitTrackerRules.OpenedChest
import com.frost.dungeon.ProfitTrackerRules.TrackedRun
import kotlin.random.Random

/**
 * A made-up history of M5 runs, for /ft tracker sync, from the wiki's Master Mode Floor V loot tables
 * (the chance of each drop at S+ with the most bonuses, and what it adds to the chest's cost), with the
 * RNG meter set to one drop the whole time, or off. Each run opens its chests the way you or Auto Croesus
 * would, at the prices given: the most profitable of its Wood, Obsidian and Bedrock chests (the free Wood
 * one when neither of the others pays), and the next too with a Dungeon Chest Key when it's worth more than
 * the key. No Kismet Feathers: nobody uses them on M5. Runs take about a minute and a half, a few seconds
 * apart, in sessions of 30 to 60 with long breaks between. Their IDs start with "estimate-", so they can be
 * told from real runs.
 */
object ProfitEstimate {
    const val ID_PREFIX = "estimate-"

    /** A drop: its name, its color in a tooltip, its chance as a fraction, and the coins it adds to the chest. */
    private class Drop(val name: String, val color: String, val chance: Double, val addedCost: Long = 0)

    private const val BOOK = "§f"
    private const val ULTIMATE = "§d§l"

    private val BEDROCK = listOf(
        Drop("Livid Dye", "§6", 0.0002),
        Drop("Shadow Fury", "§6", 0.004702, 13_000_000),
        Drop("Last Breath", "§6", 0.004704, 5_000_000),
        Drop("Shadow Assassin Chestplate", "§5", 0.010445, 4_000_000),
        Drop("Livid Dagger", "§6", 0.023356, 5_000_000),
        Drop("Third Master Star", "§5", 0.011678, 5_000_000),
        Drop("Shadow Assassin Cloak", "§5", 0.033889, 500_000),
        Drop("Shadow Assassin Leggings", "§5", 0.033889, 2_000_000),
        Drop("Warped Stone", "§5", 0.013556, 3_000_000),
        Drop("Recombobulator 3000", "§6", 0.041417, 4_000_000),
        Drop("Master Skull - Tier 4", "§a", 0.034514, 6_000_000),
        Drop("Shadow Assassin Helmet", "§5", 0.074665),
        Drop("Shadow Assassin Boots", "§5", 0.125377),
        Drop("Fuming Potato Book", "§5", 0.177685),
        Drop("Enchanted Book (Legion I)", BOOK, 0.177685),
        Drop("Enchanted Book (Overload I)", BOOK, 0.177685),
        Drop("Dark Orb", "§9", 0.268019),
        Drop("Enchanted Book (Lethality VI)", BOOK, 0.185666),
        Drop("Enchanted Book (Combo II)", ULTIMATE, 0.179082),
        Drop("Enchanted Book (No Pain No Gain II)", ULTIMATE, 0.179082),
        Drop("Enchanted Book (Last Stand II)", ULTIMATE, 0.389471),
        Drop("Enchanted Book (Rejuvenate III)", BOOK, 0.389471),
        Drop("Enchanted Book (Ultimate Wise II)", ULTIMATE, 0.34671),
        Drop("Enchanted Book (Wisdom II)", ULTIMATE, 0.157079),
        Drop("Enchanted Book (Bank III)", ULTIMATE, 0.132529),
        Drop("Enchanted Book (Ultimate Jerry III)", ULTIMATE, 0.054921),
    )

    private val WOOD = listOf(
        Drop("Enchanted Book (Bank I)", ULTIMATE, 0.367142),
        Drop("Enchanted Book (Ultimate Jerry I)", ULTIMATE, 0.018357),
        Drop("Enchanted Book (Feather Falling VI)", BOOK, 0.578929),
        Drop("Enchanted Book (Infinite Quiver VI)", BOOK, 0.517762),
        Drop("Enchanted Book (Rejuvenate I)", BOOK, 0.517762),
    )

    private val OBSIDIAN = listOf(
        Drop("Livid Dagger", "§6", 0.00495, 6_000_000),
        Drop("Third Master Star", "§5", 0.00495),
        Drop("Shadow Assassin Cloak", "§5", 0.021471, 1_500_000),
        Drop("Shadow Assassin Leggings", "§5", 0.021471, 3_000_000),
        Drop("Warped Stone", "§5", 0.005668, 4_000_000),
        Drop("Recombobulator 3000", "§6", 0.03401, 5_000_000),
        Drop("Master Skull - Tier 3", "§a", 0.022673, 1_000_000),
        Drop("Shadow Assassin Helmet", "§5", 0.053542, 1_000_000),
        Drop("Fuming Potato Book", "§5", 0.064716),
        Drop("Shadow Assassin Boots", "§5", 0.086948, 500_000),
        Drop("Enchanted Book (Legion I)", BOOK, 0.130954),
        Drop("Enchanted Book (Overload I)", BOOK, 0.130954),
        Drop("Hot Potato Book", "§5", 0.165359),
        Drop("Enchanted Book (Lethality VI)", BOOK, 0.134094),
        Drop("Dark Orb", "§9", 0.085424),
        Drop("Enchanted Book (Combo I)", ULTIMATE, 0.201325),
        Drop("Enchanted Book (No Pain No Gain I)", ULTIMATE, 0.201325),
        Drop("Enchanted Book (Last Stand I)", ULTIMATE, 0.374824),
        Drop("Enchanted Book (Rejuvenate II)", BOOK, 0.374824),
        Drop("Enchanted Book (Bank II)", ULTIMATE, 0.298216),
        Drop("Enchanted Book (Ultimate Wise I)", ULTIMATE, 0.298216),
        Drop("Enchanted Book (Wisdom I)", ULTIMATE, 0.298216),
        Drop("Enchanted Book (Ultimate Jerry II)", ULTIMATE, 0.034536),
    )

    /**
     * The RNG meter, set to [item] for every run: an S+ run adds its score, times [pity] with a Pity
     * (Daemon) shard (1.10 at most), and the item takes [required]. Its chance rises with the meter, up
     * to 3x when full; a full meter guarantees it and keeps what's over, and it dropping before then
     * empties the meter.
     */
    data class Rng(val item: String, val required: Double, val pity: Double = 1.0)

    /** A max Pity shard: the meter fills 10% faster. */
    const val MAX_PITY = 1.10

    private const val RUN_SCORE = 305.0

    // What each M5 drop the RNG meter can be set to takes to fill it, from the wiki.
    val RNG_REQUIRED: Map<String, Double> = mapOf(
        "Enchanted Book (Rejuvenate III)" to 2_794.0,
        "Enchanted Book (Last Stand II)" to 2_794.0,
        "Dark Orb" to 3_260.0,
        "Enchanted Book (Ultimate Wise II)" to 3_260.0,
        "Fuming Potato Book" to 4_890.0,
        "Enchanted Book (Overload I)" to 4_890.0,
        "Enchanted Book (Legion I)" to 4_890.0,
        "Enchanted Book (Lethality VI)" to 4_890.0,
        "Shadow Assassin Boots" to 6_520.0,
        "Enchanted Book (Combo II)" to 6_520.0,
        "Enchanted Book (No Pain No Gain II)" to 6_520.0,
        "Enchanted Book (Wisdom II)" to 8_150.0,
        "Shadow Assassin Helmet" to 9_780.0,
        "Enchanted Book (Bank III)" to 9_780.0,
        "Recombobulator 3000" to 16_300.0,
        "Shadow Assassin Leggings" to 19_560.0,
        "Shadow Assassin Cloak" to 19_560.0,
        "Master Skull - Tier 4" to 19_560.0,
        "Livid Dagger" to 24_450.0,
        "Enchanted Book (Ultimate Jerry III)" to 24_450.0,
        "Shadow Assassin Chestplate" to 48_900.0,
        "Third Master Star" to 48_900.0,
        "Warped Stone" to 48_900.0,
        "Shadow Fury" to 97_800.0,
        "Last Breath" to 97_800.0,
        "Livid Dye" to 1_000_000.0,
    )

    // Short names for rng:<name>, beyond the drops' own names.
    private val RNG_ALIASES = mapOf(
        "star" to "Third Master Star", "masterstar" to "Third Master Star", "3rdstar" to "Third Master Star",
        "fury" to "Shadow Fury", "breath" to "Last Breath", "dagger" to "Livid Dagger", "dye" to "Livid Dye",
        "chestplate" to "Shadow Assassin Chestplate", "chest" to "Shadow Assassin Chestplate",
        "helmet" to "Shadow Assassin Helmet", "leggings" to "Shadow Assassin Leggings", "boots" to "Shadow Assassin Boots",
        "cloak" to "Shadow Assassin Cloak", "recomb" to "Recombobulator 3000", "skull" to "Master Skull - Tier 4",
        "warped" to "Warped Stone", "fuming" to "Fuming Potato Book", "orb" to "Dark Orb",
        "wise" to "Enchanted Book (Ultimate Wise II)", "jerry" to "Enchanted Book (Ultimate Jerry III)",
        "npng" to "Enchanted Book (No Pain No Gain II)",
    )

    private fun simplify(text: String) = text.lowercase().filter { it.isLetterOrDigit() }

    /** The M5 drop rng:[name] means - "star", "legion", "Shadow Fury" - or null if none. */
    fun rngItem(name: String): String? {
        val key = simplify(name)
        RNG_ALIASES[key]?.let { return it }
        RNG_REQUIRED.keys.firstOrNull { simplify(it) == key }?.let { return it }
        // A book by its enchantment, with or without its level: "legion", "legioni", "bank3".
        return RNG_REQUIRED.keys.firstOrNull { item ->
            val book = Regex("""^Enchanted Book \((.+?) ([IVX]+)\)$""").matchEntire(item) ?: return@firstOrNull false
            val enchant = simplify(book.groupValues[1])
            key == enchant || key == enchant + book.groupValues[2].lowercase() || key == enchant + romanValue(book.groupValues[2])
        }
    }

    private fun romanValue(roman: String): Int = roman.fold(0 to 0) { (total, last), c ->
        val v = mapOf('I' to 1, 'V' to 5, 'X' to 10)[c] ?: 0
        (total + v - if (last in 1 until v) 2 * last else 0) to v
    }.first

    private const val SECOND = 1000L
    private const val MINUTE = 60 * SECOND
    private const val HOUR = 60 * MINUTE

    // How long a run takes from Mort: 1:30 on average.
    const val RUN_MIN_MILLIS = 80 * SECOND
    const val RUN_MAX_MILLIS = 100 * SECOND

    /**
     * [count] made-up M5 runs, oldest first, the newest ending at [newestEnd] - before any real ones -
     * with the RNG meter as [rng] says, or off.
     */
    fun runs(
        count: Int,
        newestEnd: Long,
        player: String?,
        prices: CroesusLoot.Prices,
        keyPrice: Double?,
        rng: Rng? = null,
        random: Random = Random(5),
    ): List<TrackedRun> {
        // The times first, newest back to oldest, then the chests oldest first, for the RNG meter.
        val runs = ArrayList<TrackedRun>(count)
        var cursor = newestEnd
        var untilBreak = random.nextInt(30, 61)
        repeat(count) {
            val ended = cursor
            // Like real M5 runs: about a minute and a half from Mort, ten seconds before him, and a few
            // seconds between runs - now and then a minute or two.
            val started = ended - random.nextLong(RUN_MIN_MILLIS, RUN_MAX_MILLIS + 1)
            val entered = started - random.nextLong(9 * SECOND, 14 * SECOND)
            runs += TrackedRun("", "M5", listOfNotNull(player), entered, started, ended)
            cursor = entered - if (random.nextInt(8) == 0) random.nextLong(30 * SECOND, 120 * SECOND) else random.nextLong(3 * SECOND, 7 * SECOND)
            if (--untilBreak == 0) {
                cursor -= random.nextLong(4 * HOUR, 30 * HOUR)
                untilBreak = random.nextInt(30, 61)
            }
        }
        runs.reverse()
        var meter = 0.0
        return runs.mapIndexed { i, timed ->
            val run = TrackedRun("$ID_PREFIX$i", timed.floor, timed.players, timed.enteredAt, timed.startedAt, timed.endedAt)
            // The meter's item is likelier the fuller it is, wherever it can drop.
            val boost = if (rng == null) 1.0 else {
                meter += RUN_SCORE * rng.pity
                1 + minOf(2 * meter / rng.required, 2.0)
            }
            val chance = { drop: Drop -> if (drop.name == rng?.item) drop.chance * boost else drop.chance }
            val bedrock = roll(BEDROCK, random, chance).toMutableList()
            if (rng != null && meter >= rng.required && bedrock.none { it.name == rng.item }) {
                BEDROCK.firstOrNull { it.name == rng.item }?.let { bedrock += it }
            }
            // Opened the way you or Auto Croesus would: the most profitable chest (the free Wood one when
            // nothing else pays), and the next with a Dungeon Chest Key when it's worth more than the key.
            val offered = listOf(
                chest("Wood", 0, roll(WOOD, random, chance), 20 + random.nextInt(4, 8), 26 + random.nextInt(1, 4)),
                chest("Obsidian", 1_000_000, roll(OBSIDIAN, random, chance), 85 + random.nextInt(0, 3), 65 + random.nextInt(2, 7)),
                chest("Bedrock", 2_000_000, bedrock, 100 + random.nextInt(4, 11), 80 + random.nextInt(0, 7)),
            ).sortedByDescending { profit(it, prices) }
            run.chests += offered[0]
            val second = offered[1]
            if (profit(second, prices) > (keyPrice ?: Double.MAX_VALUE)) run.chests += OpenedChest(second.name, second.cost, true, second.loot)
            if (rng != null && run.chests.any { chest -> chest.loot.any { it.plain == rng.item } }) {
                meter = if (meter >= rng.required) meter - rng.required else 0.0
            }
            run
        }
    }

    private fun roll(table: List<Drop>, random: Random, chance: (Drop) -> Double): List<Drop> = table.filter { random.nextDouble() < chance(it) }


    private fun profit(chest: OpenedChest, prices: CroesusLoot.Prices): Double = chest.loot.sumOf { CroesusLoot.lineValue(it, prices) ?: 0.0 } - chest.cost

    private fun chest(name: String, base: Long, drops: List<Drop>, undead: Int, wither: Int): OpenedChest {
        val loot = drops.map { CroesusLoot.LootLine(it.name, it.color + it.name) } + listOf(
            CroesusLoot.LootLine("Undead Essence x$undead", "§dUndead Essence §8x$undead"),
            CroesusLoot.LootLine("Wither Essence x$wither", "§dWither Essence §8x$wither"),
        )
        return OpenedChest(name, base + drops.sumOf { it.addedCost }, false, loot)
    }
}
