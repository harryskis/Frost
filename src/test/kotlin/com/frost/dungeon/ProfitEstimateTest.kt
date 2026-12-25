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

    private fun count(runs: List<ProfitTrackerRules.TrackedRun>, drop: String) =
        runs.sumOf { run -> run.chests.sumOf { chest -> chest.loot.count { it.plain == drop } } }

    @Test
    fun `the estimate is a full M5 history, ending when asked and opened`() {
        val end = 1_000_000_000_000L
        val runs = ProfitEstimate.runs(7747, end, "Steve", Prices, 400_000.0)
        assertEquals(7747, runs.size)
        assertTrue(runs.all { it.floor == "M5" && it.looted && it.id.startsWith(ProfitEstimate.ID_PREFIX) })
        assertTrue(runs.zipWithNext().all { (a, b) -> a.endedAt < b.enteredAt })
        assertEquals(end, runs.last().endedAt)
        assertEquals(0, runs.sumOf { it.kismets })
        // Chests are opened the way a player would, so the history makes money.
        val summary = ProfitTrackerRules.summarize(runs, runs, Prices, 400_000.0, null, emptySet())
        assertTrue(summary.profit > 0, "profit ${summary.profit}")
        assertTrue(runs.all { run -> run.chests.count { !it.key } == 1 })
        // Runs take a minute and a half on average.
        val average = summary.averageRunMillis ?: 0
        assertTrue(average in 88_000L..92_000L, "average run ${average}ms")
    }

    @Test
    fun `the RNG meter makes its drop more common`() {
        val end = 1_000_000_000_000L
        val off = ProfitEstimate.runs(7747, end, "Steve", Prices, 400_000.0)
        val star = ProfitEstimate.Rng("Third Master Star", 48_900.0, ProfitEstimate.MAX_PITY)
        val onStar = ProfitEstimate.runs(7747, end, "Steve", Prices, 400_000.0, star)
        val legion = ProfitEstimate.Rng("Enchanted Book (Legion I)", 4_890.0)
        val onLegion = ProfitEstimate.runs(7747, end, "Steve", Prices, 400_000.0, legion)
        val stars = count(onStar, "Third Master Star")
        assertTrue(stars > count(off, "Third Master Star"), "$stars stars with the meter, ${count(off, "Third Master Star")} without")
        // At least one guaranteed every 48,900 / (305 * 1.1) runs.
        assertTrue(stars >= 7747 * 305 * 1.1 / 48_900, "$stars stars")
        assertTrue(count(onLegion, "Enchanted Book (Legion I)") > count(off, "Enchanted Book (Legion I)"))
    }

    @Test
    fun `rng names are read loosely`() {
        assertEquals("Third Master Star", ProfitEstimate.rngItem("star"))
        assertEquals("Enchanted Book (Legion I)", ProfitEstimate.rngItem("legion"))
        assertEquals("Enchanted Book (Legion I)", ProfitEstimate.rngItem("Legion1"))
        assertEquals("Enchanted Book (Bank III)", ProfitEstimate.rngItem("bank3"))
        assertEquals("Shadow Fury", ProfitEstimate.rngItem("shadowfury"))
        assertEquals("Shadow Fury", ProfitEstimate.rngItem("fury"))
        assertEquals(null, ProfitEstimate.rngItem("hyperion"))
        // Every meter item can actually drop.
        assertTrue(ProfitEstimate.RNG_REQUIRED.keys.all { ProfitEstimate.rngItem(it) == it })
    }
}
