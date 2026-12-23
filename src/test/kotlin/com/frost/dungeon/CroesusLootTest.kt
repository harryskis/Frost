package com.frost.dungeon

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CroesusLootTest {
    private val prices = object : CroesusLoot.Prices {
        val values = mapOf(
            "ENCHANTMENT_ULTIMATE_WISE_1" to 100_000.0,
            "ENCHANTMENT_ULTIMATE_SOUL_EATER_1" to 300_000.0,
            "ENCHANTMENT_FEATHER_FALLING_6" to 50_000.0,
            "ESSENCE_WITHER" to 2_500.0,
            "SHARD_WITHER" to 380_000.0,
            "SHARD_BONZO" to 20_000.0,
            "RECOMBOBULATOR_3000" to 6_000_000.0,
            "LVL_1_LEGENDARY_SPIRIT" to 5_400_000.0,
            "LVL_1_EPIC_SPIRIT" to 4_900_000.0,
        )
        override fun value(id: String): Double? = values[id]
        override fun idForName(name: String): String? = mapOf("Recombobulator 3000" to "RECOMBOBULATOR_3000")[name]
    }

    private fun line(plain: String, formatted: String = plain) = CroesusLoot.LootLine(plain, formatted)

    @Test
    fun `reads a chest's contents, cost and key`() {
        val lore = listOf("Contents", "Recombobulator 3000", "Wither Essence x20", "", "Cost", "2,000,000 Coins", "Dungeon Chest Key", "", "Click to open!")
        val chest = assertNotNull(CroesusLoot.readChest(12, "Bedrock", lore, lore))
        assertEquals(listOf("Recombobulator 3000", "Wither Essence x20"), chest.loot.map { it.plain })
        assertEquals(2_000_000L, chest.cost)
        assertTrue(chest.needsKey)
    }

    @Test
    fun `a free chest costs nothing, and an opened one is marked`() {
        val free = listOf("Contents", "Wither Essence x5", "", "Cost", "FREE")
        assertEquals(0L, CroesusLoot.readChest(10, "Wood", free, free)?.cost)
        assertTrue(CroesusLoot.readChest(10, "Wood", listOf("Already opened!"), listOf("Already opened!"))!!.opened)
        assertNull(CroesusLoot.readChest(10, "Wood", listOf("Something else"), listOf("Something else")))
    }

    @Test
    fun `prices books, essence, shards, items and pets`() {
        assertEquals(100_000.0, CroesusLoot.lineValue(line("Enchanted Book (Ultimate Wise I)"), prices))
        assertEquals(300_000.0, CroesusLoot.lineValue(line("Enchanted Book (Soul Eater I)"), prices))
        assertEquals(50_000.0, CroesusLoot.lineValue(line("Enchanted Book (Feather Falling VI)"), prices))
        assertEquals(50_000.0, CroesusLoot.lineValue(line("Wither Essence x20"), prices))
        assertEquals(380_000.0, CroesusLoot.lineValue(line("Wither Shard"), prices))
        assertEquals(6_000_000.0, CroesusLoot.lineValue(line("Recombobulator 3000"), prices))
        assertEquals(5_400_000.0, CroesusLoot.lineValue(line("[Lvl 1] Spirit", "§7[Lvl 1] §6Spirit"), prices))
        assertEquals(4_900_000.0, CroesusLoot.lineValue(line("[Lvl 1] Spirit", "§7[Lvl 1] §5Spirit"), prices))
    }

    @Test
    fun `a line it can't price stops the whole chest`() {
        val chest = CroesusLoot.Chest(10, "Gold", listOf(line("Wither Essence x5"), line("Mystery Thing")), 0, needsKey = false, opened = false)
        val (priced, unpriced) = CroesusLoot.price(chest, prices)
        assertNull(priced)
        assertEquals("Mystery Thing", unpriced)
    }

    @Test
    fun `an ignored drop counts as nothing, and needn't have a price`() {
        val chest = CroesusLoot.Chest(10, "Gold", listOf(line("Recombobulator 3000"), line("Wither Essence x20"), line("Mystery Thing")), 0, needsKey = false, opened = false)
        val (priced, _) = CroesusLoot.price(chest, prices, ignored = setOf("Recombobulator 3000", "Mystery Thing"))
        assertEquals(50_000L, priced?.value)
        val (allIgnored, _) = CroesusLoot.price(chest, prices, ignored = setOf("Recombobulator 3000", "Wither Essence", "Mystery Thing"))
        assertEquals(0L, allIgnored?.value)
    }

    @Test
    fun `a drop goes by its name without the amount`() {
        assertEquals("Wither Essence", CroesusDrops.dropName("Wither Essence x20"))
        assertEquals("Enchanted Book (Legion I)", CroesusDrops.dropName("Enchanted Book (Legion I)"))
        assertEquals("[Lvl 1] Spirit", CroesusDrops.dropName("[Lvl 1] Spirit"))
    }

    @Test
    fun `any shard is priced by its SHARD_ ID, even one that isn't listed`() {
        assertEquals(20_000.0, CroesusLoot.lineValue(line("Bonzo Shard"), prices))
        assertEquals(40_000.0, CroesusLoot.lineValue(line("Bonzo Shard x2"), prices))
    }

    @Test
    fun `a pet drop goes by its rarity, so an Epic and a Legendary Spirit can be ignored apart`() {
        val legendary = line("[Lvl 1] Spirit", "§7[Lvl 1] §6Spirit")
        val epic = line("[Lvl 1] Spirit", "§7[Lvl 1] §5Spirit")
        assertEquals(CroesusDrops.SPIRIT_LEGENDARY, CroesusDrops.dropName(legendary))
        assertEquals(CroesusDrops.SPIRIT_EPIC, CroesusDrops.dropName(epic))
        assertEquals("Wither Essence", CroesusDrops.dropName(line("Wither Essence x20")))
        val chest = CroesusLoot.Chest(10, "Bedrock", listOf(legendary, epic), 0, needsKey = false, opened = false)
        assertEquals(4_900_000L, CroesusLoot.price(chest, prices, ignored = setOf(CroesusDrops.SPIRIT_LEGENDARY)).first?.value)
        // One saved before the split counts for both.
        assertEquals(0L, CroesusLoot.price(chest, prices, ignored = setOf(CroesusDrops.OLD_SPIRIT)).first?.value)
    }

    @Test
    fun `the drop list has the known, seen and ignored drops once each, and searches by name`() {
        val all = CroesusDrops.all(seen = listOf("Wither Essence", "Strange Rune"), ignored = listOf("Typed In"))
        assertEquals(all.distinct(), all)
        assertTrue("Enchanted Book (Legion I)" in all && "Strange Rune" in all && "Typed In" in all)
        assertEquals(listOf("Enchanted Book (Legion I)"), CroesusDrops.search(all, " legion "))
        assertEquals(all, CroesusDrops.search(all, ""))
    }

    private fun priced(slot: Int, value: Long, cost: Long, opened: Boolean = false) =
        CroesusLoot.PricedChest(CroesusLoot.Chest(slot, "Chest$slot", emptyList(), cost, needsKey = false, opened = opened), value)

    @Test
    fun `opens the most profitable chest first`() {
        val plan = assertNotNull(CroesusLoot.plan(listOf(priced(10, 50_000, 0), priced(14, 3_000_000, 2_000_000), priced(12, 400_000, 100_000)), null, useKey = false, keyExtra = 0))
        assertEquals(14, plan.first.chest.slot)
        assertNull(plan.withKey)
    }

    @Test
    fun `a key is used only when the second chest beats its price plus the threshold`() {
        val key = 320_000.0
        val chests = { secondProfit: Long -> listOf(priced(14, 3_000_000, 2_000_000), priced(12, secondProfit, 0)) }
        assertEquals(12, CroesusLoot.plan(chests(420_000), key, useKey = true, keyExtra = 100_000)?.withKey?.chest?.slot)
        assertNull(CroesusLoot.plan(chests(419_999), key, useKey = true, keyExtra = 100_000)?.withKey)
        assertNull(CroesusLoot.plan(chests(900_000), key, useKey = false, keyExtra = 100_000)?.withKey)
        assertNull(CroesusLoot.plan(chests(900_000), null, useKey = true, keyExtra = 100_000)?.withKey)
    }

    @Test
    fun `opened chests are left out, and nothing is opened at a loss`() {
        assertEquals(12, CroesusLoot.plan(listOf(priced(14, 9_000_000, 0, opened = true), priced(12, 10_000, 0)), null, false, 0)?.first?.chest?.slot)
        assertNull(CroesusLoot.plan(listOf(priced(14, 100_000, 2_000_000)), null, false, 0))
    }

    @Test
    fun `coins are written short`() {
        assertEquals("1.24M", CroesusLoot.formatCoins(1_240_000))
        assertEquals("520k", CroesusLoot.formatCoins(520_400))
        assertEquals("900", CroesusLoot.formatCoins(900))
    }

    @Test
    fun `runs are walked oldest first, right to left, bottom row up`() {
        val order = CroesusLoot.RUN_ORDER
        assertEquals(28, order.size)
        // Bottom row from its right end, then the row above from its right end again.
        assertEquals(listOf(43, 42, 41, 40, 39, 38, 37, 34), order.take(8))
        assertEquals(10, order.last())
    }

    @Test
    fun `the Croesus title gives the page and how many there are`() {
        assertEquals(2 to 3, CroesusLoot.croesusPage("(2/3) Croesus"))
        assertNull(CroesusLoot.croesusPage("Croesus"))
    }
}
