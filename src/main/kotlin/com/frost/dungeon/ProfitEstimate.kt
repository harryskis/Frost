package com.frost.dungeon

import com.frost.dungeon.ProfitTrackerRules.OpenedChest
import com.frost.dungeon.ProfitTrackerRules.TrackedRun
import kotlin.random.Random

/**
 * A made-up history of M5 runs for trying out the [ProfitTracker]'s look, from the wiki's Master Mode
 * Floor V loot tables (the chance of each drop at S+ with the most bonuses, and what it adds to the
 * chest's cost), with the RNG meter on Third Master Star and a max Pity shard, and exactly one Livid
 * Dye. Each run opens its chests the way you or Auto Croesus would, at the prices given: the most
 * profitable of its Wood, Obsidian and Bedrock chests (the free Wood one when neither of the others
 * pays), and the next too with a Dungeon Chest Key when it's worth more than the key. No Kismet Feathers: nobody uses them on M5. Runs take 4:30 to 6:00, about
 * a minute apart, in sessions of 30 to 60 with long breaks between, and the newest ended two days ago,
 * so they all show in All-time but not Session. Their IDs start with "estimate-", so they can be taken
 * out again without touching real runs.
 */
object ProfitEstimate {
    const val ID_PREFIX = "estimate-"

    /** A drop: its name, its color in a tooltip, its chance as a fraction, and the coins it adds to the chest. */
    private class Drop(val name: String, val color: String, val chance: Double, val addedCost: Long = 0)

    private const val BOOK = "§f"
    private const val ULTIMATE = "§d§l"

    private val BEDROCK = listOf(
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

    // The RNG meter, set to Third Master Star the whole time: an S+ run adds its score, 10% more with a
    // max Pity (Daemon) shard, and it takes 48,900. The star's chance rises with the meter, up to 3x when
    // full; a full meter guarantees it and keeps what's over, and a star dropping before then empties it.
    private const val STAR = "Third Master Star"
    private const val METER_REQUIRED = 48_900.0
    private const val RUN_SCORE = 305.0
    private const val PITY = 1.10

    // The one Livid Dye, in a run about 60% of the way through.
    private const val LIVID_DYE_AT = 0.6

    private const val SECOND = 1000L
    private const val MINUTE = 60 * SECOND
    private const val HOUR = 60 * MINUTE

    // How long a run takes from Mort: 1:30 on average.
    const val RUN_MIN_MILLIS = 80 * SECOND
    const val RUN_MAX_MILLIS = 100 * SECOND

    /** [count] made-up M5 runs, oldest first, the newest ending two days before [now]. */
    fun runs(count: Int, now: Long, player: String?, prices: CroesusLoot.Prices, keyPrice: Double?, random: Random = Random(5)): List<TrackedRun> {
        // The times first, newest back to oldest, then the chests oldest first, for the RNG meter.
        val runs = ArrayList<TrackedRun>(count)
        var cursor = now - 48 * HOUR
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
        val dyeAt = (count * LIVID_DYE_AT).toInt()
        return runs.mapIndexed { i, timed ->
            val run = TrackedRun("$ID_PREFIX$i", timed.floor, timed.players, timed.enteredAt, timed.startedAt, timed.endedAt)
            meter += RUN_SCORE * PITY
            val guaranteed = meter >= METER_REQUIRED
            val boost = 1 + minOf(2 * meter / METER_REQUIRED, 2.0)
            val bedrock = roll(BEDROCK, random) { if (it.name == STAR) it.chance * boost else it.chance }.toMutableList()
            if (guaranteed && bedrock.none { it.name == STAR }) bedrock += BEDROCK.first { it.name == STAR }
            if (i == dyeAt) bedrock += LIVID_DYE
            // Opened the way you or Auto Croesus would: the most profitable chest (the free Wood one when
            // nothing else pays), and the next with a Dungeon Chest Key when it's worth more than the key.
            val offered = listOf(
                chest("Wood", 0, rollWood(random), 20 + random.nextInt(4, 8), 26 + random.nextInt(1, 4)),
                chest("Obsidian", 1_000_000, roll(OBSIDIAN, random) { it.chance }, 85 + random.nextInt(0, 3), 65 + random.nextInt(2, 7)),
                chest("Bedrock", 2_000_000, bedrock, 100 + random.nextInt(4, 11), 80 + random.nextInt(0, 7)),
            ).sortedByDescending { if (i == dyeAt && it.name == "Bedrock") Double.MAX_VALUE else profit(it, prices) }
            run.chests += offered[0]
            val second = offered[1]
            if (profit(second, prices) > (keyPrice ?: Double.MAX_VALUE)) run.chests += OpenedChest(second.name, second.cost, true, second.loot)
            val star = run.chests.any { chest -> chest.loot.any { it.plain == STAR } }
            if (star) meter = if (meter >= METER_REQUIRED) meter - METER_REQUIRED else 0.0
            run
        }
    }

    private val LIVID_DYE = Drop("Livid Dye", "§6", 0.0)

    private fun roll(table: List<Drop>, random: Random, chance: (Drop) -> Double): List<Drop> = table.filter { random.nextDouble() < chance(it) }

    private fun rollWood(random: Random) = roll(WOOD, random) { it.chance }

    private fun profit(chest: OpenedChest, prices: CroesusLoot.Prices): Double = chest.loot.sumOf { CroesusLoot.lineValue(it, prices) ?: 0.0 } - chest.cost

    private fun chest(name: String, base: Long, drops: List<Drop>, undead: Int, wither: Int): OpenedChest {
        val loot = drops.map { CroesusLoot.LootLine(it.name, it.color + it.name) } + listOf(
            CroesusLoot.LootLine("Undead Essence x$undead", "§dUndead Essence §8x$undead"),
            CroesusLoot.LootLine("Wither Essence x$wither", "§dWither Essence §8x$wither"),
        )
        return OpenedChest(name, base + drops.sumOf { it.addedCost }, false, loot)
    }
}
