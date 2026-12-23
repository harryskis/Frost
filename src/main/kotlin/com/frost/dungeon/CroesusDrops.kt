package com.frost.dungeon

/**
 * The drops Auto Croesus can be told to ignore - counted as worth nothing, so a chest is only
 * opened for the rest of what's in it. Ironman players can't sell what they get, so a book like
 * Legion I may be worth nothing to them however much it sells for.
 *
 * Drops go by the name a chest's tooltip shows for them, without any amount. There's no full
 * list of what Croesus can hold, so the menu offers these well-known ones, every drop Auto
 * Croesus has seen in a chest since, and anything typed in.
 */
object CroesusDrops {
    private val AMOUNT = Regex("^(.+) x[\\d,]+$")

    // The Spirit pet as it was listed before it was split by rarity, and the two it became.
    const val OLD_SPIRIT = "[Lvl 1] Spirit"
    const val SPIRIT_EPIC = "[Lvl 1] Spirit (Epic)"
    const val SPIRIT_LEGENDARY = "[Lvl 1] Spirit (Legendary)"

    private fun book(name: String) = "Enchanted Book ($name)"

    val KNOWN: List<String> = listOf(
        book("Ultimate Wise I"), book("Wisdom I"), book("Combo I"), book("Bank I"), book("Last Stand I"),
        book("Legion I"), book("No Pain No Gain I"), book("Rend I"), book("Swarm I"), book("Ultimate Jerry I"),
        book("Soul Eater I"), book("One For All I"), book("Feather Falling VI"), book("Infinite Quiver VI"),
        book("Overload I"), book("Lethality VI"), book("Rejuvenate I"), book("Thunderlord VII"),
        "Wither Essence", "Undead Essence",
        "Recombobulator 3000", "Hot Potato Book", "Fuming Potato Book", "Necromancer's Brooch",
        "First Master Star", "Second Master Star", "Third Master Star", "Fourth Master Star", "Fifth Master Star",
        "Bonzo's Staff", "Bonzo's Mask", "Red Nose",
        "Scarf's Studies",
        "Adaptive Blade", "Adaptive Helmet", "Adaptive Chestplate", "Adaptive Leggings", "Adaptive Boots",
        SPIRIT_EPIC, SPIRIT_LEGENDARY, "Spirit Wing", "Spirit Bone", "Spirit Sword",
        "Shadow Assassin Helmet", "Shadow Assassin Chestplate", "Shadow Assassin Leggings", "Shadow Assassin Boots",
        "Shadow Fury", "Last Breath", "Livid Dagger", "Warped Stone", "Dark Orb", "Livid Dye",
        "Giant's Sword", "Precursor Eye", "Ancient Rose", "Summoning Ring", "Fel Skull", "Necromancer Sword", "Giant Tooth",
        "Necromancer Lord Helmet", "Necromancer Lord Chestplate", "Necromancer Lord Leggings", "Necromancer Lord Boots",
        "Necron's Handle", "Shiny Necron's Handle", "Implosion", "Wither Shield", "Shadow Warp", "Auto Recombobulator",
        "Wither Blood", "Wither Catalyst", "Precursor Gear", "Wither Cloak Sword", "Necron Dye",
        "Wither Helmet", "Wither Chestplate", "Wither Leggings", "Wither Boots",
        "Shiny Wither Helmet", "Shiny Wither Chestplate", "Shiny Wither Leggings", "Shiny Wither Boots",
        "Wither Shard", "Thorn Shard", "Scarf Shard", "Bonzo Shard", "Apex Dragon Shard", "Power Dragon Shard",
    )

    /** A loot line's drop name. A pet has its rarity after it, like "[Lvl 1] Spirit (Legendary)", since
     * an Epic and a Legendary one sell for different amounts. */
    fun dropName(line: CroesusLoot.LootLine): String {
        val name = dropName(line.plain)
        val tier = CroesusLoot.petTier(line) ?: return name
        return "$name (${tier.lowercase().replaceFirstChar(Char::uppercase)})"
    }

    /** A loot line's drop name, without the amount some show, like "Wither Essence x20". */
    fun dropName(line: String): String {
        val text = line.trim()
        return AMOUNT.matchEntire(text)?.groupValues?.get(1) ?: text
    }

    /** Every drop to list: the known ones, those seen and those ignored, each once, sorted. */
    fun all(seen: Collection<String>, ignored: Collection<String>): List<String> =
        (KNOWN + seen + ignored).distinct().sortedBy { it.lowercase() }

    /** [drops] whose name has [query] in it, ignoring case. */
    fun search(drops: List<String>, query: String): List<String> {
        val trimmed = query.trim()
        return if (trimmed.isEmpty()) drops else drops.filter { it.contains(trimmed, ignoreCase = true) }
    }
}
