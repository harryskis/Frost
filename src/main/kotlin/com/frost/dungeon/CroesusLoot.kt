package com.frost.dungeon

import kotlin.math.roundToLong

/**
 * Reading a run's reward chests in the Croesus menu and choosing which to open, kept free of
 * Minecraft types so it's unit-testable. Each chest's tooltip lists its contents and its cost:
 *
 *     Contents
 *     Enchanted Book (Ultimate Wise I)
 *     Wither Essence x20
 *
 *     Cost
 *     250,000 Coins            (or FREE)
 *     Dungeon Chest Key        (once another chest in the run has been opened)
 *
 * The layout and the names that don't match an item's are from UnclaimedBloom6's AutoCroesus.
 */
object CroesusLoot {
    val CHEST_NAMES = setOf("Wood", "Gold", "Diamond", "Emerald", "Obsidian", "Bedrock")

    /** The Croesus menu's run slots, oldest run first. Runs are listed newest first, left to right
     * and top to bottom in rows 1-4, columns 1-7, so this starts at the bottom right and goes left,
     * then up a row and from its right end again. */
    val RUN_ORDER: List<Int> = (4 downTo 1).flatMap { row -> (row * 9 + 7 downTo row * 9 + 1) }

    private val CROESUS_PAGE = Regex("^\\((\\d+)/(\\d+)\\) Croesus$")

    /** The page showing and how many there are, from a title like "(2/3) Croesus". Null when the
     * title doesn't say, as it doesn't with only one page. */
    fun croesusPage(title: String): Pair<Int, Int>? =
        CROESUS_PAGE.matchEntire(title)?.let { it.groupValues[1].toInt() to it.groupValues[2].toInt() }

    private val COINS = Regex("^([\\d,]+) Coins$")
    private val BOOK = Regex("^Enchanted Book \\((.+) ([IVX]+|\\d+)\\)$")
    private val ESSENCE = Regex("^(\\w+) Essence x([\\d,]+)$")
    private val PET = Regex("^\\[Lvl (\\d+)] (.+)$")
    private val QUANTITY = Regex("^(.+) x(\\d+)$")
    private val SHARD = Regex("^(.+) Shard$")
    private val ROMAN = mapOf('I' to 1, 'V' to 5, 'X' to 10)
    private val COLOR_CODE = Regex("§([0-9a-f])")

    // The color before a pet's name gives its rarity.
    private val PET_TIERS = mapOf('f' to "COMMON", 'a' to "UNCOMMON", '9' to "RARE", '5' to "EPIC", '6' to "LEGENDARY", 'd' to "MYTHIC")

    // Loot whose name doesn't match its item's.
    private val RENAMED = mapOf(
        "Shiny Wither Boots" to "WITHER_BOOTS",
        "Shiny Wither Leggings" to "WITHER_LEGGINGS",
        "Shiny Wither Chestplate" to "WITHER_CHESTPLATE",
        "Shiny Wither Helmet" to "WITHER_HELMET",
        "Shiny Necron's Handle" to "NECRON_HANDLE",
        "Wither Shard" to "SHARD_WITHER",
        "Thorn Shard" to "SHARD_THORN",
        "Apex Dragon Shard" to "SHARD_APEX_DRAGON",
        "Power Dragon Shard" to "SHARD_POWER_DRAGON",
        "Scarf Shard" to "SHARD_SCARF",
        "Necron Dye" to "DYE_NECRON",
        "Livid Dye" to "DYE_LIVID",
    )

    /** One line of a chest's contents, with and without its § color codes. */
    data class LootLine(val plain: String, val formatted: String)

    data class Chest(val slot: Int, val name: String, val loot: List<LootLine>, val cost: Long, val needsKey: Boolean, val opened: Boolean)

    /** Where prices come from - [com.frost.api.SkyblockPrices] in game. */
    interface Prices {
        fun value(id: String): Double?
        fun idForName(name: String): String?
    }

    /** A chest with its contents priced. Its profit leaves out any key it needs. */
    data class PricedChest(val chest: Chest, val value: Long) {
        val profit: Long get() = value - chest.cost
    }

    /** Which chest to open first, and which to open after it with a Dungeon Chest Key, if any. */
    data class Plan(val first: PricedChest, val withKey: PricedChest?)

    /** A chest from its tooltip's lines, or null if they aren't laid out as one. */
    fun readChest(slot: Int, name: String, plain: List<String>, formatted: List<String>): Chest? {
        if (plain.any { it == "Already opened!" }) return Chest(slot, name, emptyList(), 0, needsKey = false, opened = true)
        val start = plain.indexOf("Contents").takeIf { it >= 0 } ?: return null
        val costAt = plain.indexOf("Cost").takeIf { it > start } ?: return null
        val costLine = plain.getOrNull(costAt + 1) ?: return null
        val cost = if (costLine == "FREE") 0L else COINS.matchEntire(costLine)?.groupValues?.get(1)?.replace(",", "")?.toLongOrNull() ?: return null
        val loot = (start + 1 until costAt)
            .filter { plain[it].isNotBlank() }
            .map { LootLine(plain[it], formatted.getOrElse(it) { plain[it] }) }
        val needsKey = plain.getOrNull(costAt + 2) == "Dungeon Chest Key"
        return Chest(slot, name, loot, cost, needsKey, opened = false)
    }

    /** The chest's contents priced, or the first line that couldn't be. */
    fun price(chest: Chest, prices: Prices, ignored: Set<String> = emptySet()): Pair<PricedChest?, String?> {
        var total = 0.0
        for (line in chest.loot) {
            // An ignored drop is worth nothing, and needn't have a price at all.
            // A pet goes by its rarity too. One saved before that, with none, still counts for every rarity.
            if (CroesusDrops.dropName(line) in ignored || CroesusDrops.dropName(line.plain) in ignored) continue
            total += lineValue(line, prices) ?: return null to line.plain
        }
        return PricedChest(chest, total.roundToLong()) to null
    }

    /** What one line of loot is worth, or null if it can't be told. */
    fun lineValue(line: LootLine, prices: Prices): Double? {
        val text = line.plain.trim()
        BOOK.matchEntire(text)?.let { match ->
            val tier = tierNumber(match.groupValues[2]) ?: return null
            val name = idPart(match.groupValues[1])
            val ids = if (name.startsWith("ULTIMATE_")) listOf("ENCHANTMENT_${name}_$tier") else listOf("ENCHANTMENT_${name}_$tier", "ENCHANTMENT_ULTIMATE_${name}_$tier")
            return ids.firstNotNullOfOrNull(prices::value)
        }
        ESSENCE.matchEntire(text)?.let { match ->
            val amount = match.groupValues[2].replace(",", "").toIntOrNull() ?: return null
            return prices.value("ESSENCE_${match.groupValues[1].uppercase()}")?.times(amount)
        }
        PET.matchEntire(text)?.let { match ->
            val tier = petTier(line) ?: return null
            return prices.value("LVL_${match.groupValues[1]}_${tier}_${idPart(match.groupValues[2])}")
        }
        itemValue(text, prices)?.let { return it }
        QUANTITY.matchEntire(text)?.let { match ->
            val amount = match.groupValues[2].toIntOrNull() ?: return null
            return itemValue(match.groupValues[1], prices)?.times(amount)
        }
        return null
    }

    /** A pet's rarity, like EPIC, from the color before its name. Null for anything that isn't a pet. */
    fun petTier(line: LootLine): String? {
        val name = PET.matchEntire(line.plain.trim())?.groupValues?.get(2) ?: return null
        val before = line.formatted.substring(0, line.formatted.lastIndexOf(name).coerceAtLeast(0))
        val code = COLOR_CODE.findAll(before).lastOrNull()?.groupValues?.get(1)?.single()
        return PET_TIERS[code]
    }

    /** A shard's item isn't named after it, but its ID always is: Bonzo Shard is SHARD_BONZO. */
    private fun itemValue(name: String, prices: Prices): Double? {
        val id = RENAMED[name] ?: SHARD.matchEntire(name)?.let { "SHARD_" + idPart(it.groupValues[1]) } ?: prices.idForName(name) ?: return null
        return prices.value(id)
    }

    /**
     * The most profitable chest goes first. The next most profitable is opened as well with a
     * Dungeon Chest Key when it beats the key's own price by at least [keyExtra] - so the key
     * pays for itself and then some. Nothing is planned if even the best would lose coins.
     */
    fun plan(chests: List<PricedChest>, keyPrice: Double?, useKey: Boolean, keyExtra: Long): Plan? {
        val sorted = chests.filterNot { it.chest.opened }.sortedByDescending { it.profit }
        val first = sorted.firstOrNull()?.takeIf { it.profit >= 0 } ?: return null
        val second = sorted.getOrNull(1)
        val withKey = second?.takeIf { useKey && keyPrice != null && it.profit >= keyPrice + keyExtra }
        return Plan(first, withKey)
    }

    /** Coins written short, like 1.24M or 520k. */
    fun formatCoins(coins: Long): String = when {
        coins >= 1_000_000 || coins <= -1_000_000 -> "%.2fM".format(coins / 1_000_000.0)
        coins >= 1_000 || coins <= -1_000 -> "${coins / 1_000}k"
        else -> "$coins"
    }

    private fun idPart(name: String): String =
        name.uppercase().replace("'", "").replace(Regex("[^A-Z0-9]+"), "_").trim('_')

    private fun tierNumber(text: String): Int? {
        text.toIntOrNull()?.let { return it }
        var total = 0
        for ((index, char) in text.withIndex()) {
            val value = ROMAN[char] ?: return null
            val next = text.getOrNull(index + 1)?.let { ROMAN[it] } ?: 0
            total += if (value < next) -value else value
        }
        return total
    }
}
