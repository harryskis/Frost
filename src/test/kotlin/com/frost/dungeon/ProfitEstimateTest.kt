package com.frost.dungeon

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ProfitEstimateTest {
    // Roughly the live prices when this was written.
    private object Prices : CroesusLoot.Prices {
        private val byName = mapOf(
            "Third Master Star" to 30_000_000.0, "Recombobulator 3000" to 9_900_000.0, "Master Skull - Tier 4" to 6_900_000.0,
            "Fuming Potato Book" to 1_300_000.0, "Shadow Assassin Leggings" to 2_900_000.0, "Livid Dagger" to 4_700_000.0,
            "Shadow Assassin Cloak" to 2_000_000.0, "Shadow Fury" to 13_000_000.0, "Shadow Assassin Chestplate" to 4_900_000.0,
            "Shadow Assassin Helmet" to 610_000.0, "Warped Stone" to 3_300_000.0, "Last Breath" to 5_800_000.0, "Livid Dye" to 45_000_000.0,
        )
        private val byId = mapOf("ESSENCE_WITHER" to 1_900.0, "ESSENCE_UNDEAD" to 500.0, "ENCHANTMENT_ULTIMATE_LEGION_1" to 1_850_000.0, "ENCHANTMENT_OVERLOAD_1" to 650_000.0, "DYE_LIVID" to 45_000_000.0)
        override fun value(id: String): Double? = byId[id] ?: byName.entries.firstOrNull { it.key == id }?.value
        override fun idForName(name: String): String? = name.takeIf { it in byName }
    }

    @Test
    fun `the estimate is a full M5 history, all in the past and opened`() {
        val now = 1_000_000_000_000L
        val runs = ProfitEstimate.runs(7747, now, "Steve", Prices, 400_000.0)
        assertEquals(7747, runs.size)
        assertTrue(runs.all { it.floor == "M5" && it.looted && it.id.startsWith(ProfitEstimate.ID_PREFIX) })
        assertTrue(runs.zipWithNext().all { (a, b) -> a.endedAt < b.enteredAt })
        assertTrue(runs.last().endedAt <= now - 48 * 3_600_000L)
        assertEquals(1, runs.sumOf { run -> run.chests.sumOf { chest -> chest.loot.count { it.plain == "Livid Dye" } } })
        assertEquals(0, runs.sumOf { it.kismets })
        // Chests are opened the way a player would, so the history makes money.
        val summary = ProfitTrackerRules.summarize(runs, runs, Prices, 400_000.0, null, emptySet())
        assertTrue(summary.profit > 0, "profit ${summary.profit}")
        assertTrue(runs.all { run -> run.chests.count { !it.key } == 1 })
        // The meter raises the star's chance up to 3x, so most drop on their own before it fills.
        val stars = runs.sumOf { run -> run.chests.sumOf { chest -> chest.loot.count { it.plain == "Third Master Star" } } }
        assertTrue(stars in 100..250, "$stars Third Master Stars")
        // Runs take a minute and a half on average.
        val average = summary.averageRunMillis ?: 0
        assertTrue(average in 88_000L..92_000L, "average run ${average}ms")
    }
}
