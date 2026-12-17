package com.frost.dungeon

import com.frost.party.PartyClassRules

/**
 * Where each teammate goes in the custom leap menu's 2x2 grid, like NoammAddons' (CC0): top-left,
 * top-right, bottom-left, bottom-right. Kept free of Minecraft types so it's unit-testable.
 */
object LeapMenuRules {
    enum class Sort(val label: String) {
        CLASS("A-Z Class"),
        NAME("A-Z Name"),
        ODIN("Odin Sorting"),
        NONE("No Sorting"),
    }

    const val CORNERS = 4

    /** A head in Hypixel's leap menu: who, their class as remembered, and which slot it's in. */
    data class Teammate(val name: String, val dungeonClass: String?, val slot: Int)

    // Odin's order, by your own class: where everyone else goes.
    private val ODIN_ORDER = mapOf(
        "Archer" to listOf("Mage", "Berserk", "Healer", "Tank"),
        "Mage" to listOf("Archer", "Berserk", "Healer", "Tank"),
        "Berserk" to listOf("Archer", "Mage", "Healer", "Tank"),
        "Healer" to listOf("Archer", "Berserk", "Mage", "Tank"),
        "Tank" to listOf("Archer", "Berserk", "Healer", "Mage"),
    )

    private fun classRank(dungeonClass: String?): Int =
        PartyClassRules.CLASSES.indexOf(dungeonClass).let { if (it < 0) PartyClassRules.CLASSES.size else it }

    private val byClass = compareBy<Teammate>({ classRank(it.dungeonClass) }, { it.name.lowercase() })

    /** The four corners in order, null where nobody goes. */
    fun arrange(teammates: List<Teammate>, sort: Sort, ownClass: String?): List<Teammate?> {
        val sorted = when (sort) {
            Sort.CLASS -> teammates.sortedWith(byClass)
            Sort.NAME -> teammates.sortedBy { it.name.lowercase() }
            Sort.NONE -> teammates.sortedBy { it.slot }
            Sort.ODIN -> return odin(teammates, ownClass)
        }
        return pad(sorted)
    }

    /** Each corner is a class, by your own; anyone left over fills the corners nobody took. */
    private fun odin(teammates: List<Teammate>, ownClass: String?): List<Teammate?> {
        val order = ODIN_ORDER[ownClass] ?: return pad(teammates.sortedWith(byClass))
        val left = teammates.sortedWith(byClass).toMutableList()
        val corners = order.map { dungeonClass -> left.firstOrNull { it.dungeonClass == dungeonClass }?.also(left::remove) }.toMutableList()
        for (index in corners.indices) {
            if (corners[index] == null) corners[index] = left.removeFirstOrNull()
        }
        return corners
    }

    private fun pad(teammates: List<Teammate>): List<Teammate?> = (teammates + List(CORNERS) { null }).take(CORNERS)
}
