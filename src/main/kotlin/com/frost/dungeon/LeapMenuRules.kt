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

    /** Where the doorman goes in Blood Rush Helper's layout: the middle, under the cursor. */
    const val DOORMAN_SPOT = 2

    private val BLOOD_RUSHERS = setOf("Mage", "Archer")

    /** Whether Blood Rush Helper is for someone playing [ownClass]: Mage and Archer leap to the doorman. */
    fun rushesBlood(ownClass: String?): Boolean = ownClass in BLOOD_RUSHERS

    /**
     * Blood Rush Helper's layout of [arranged], the usual four corners: whoever plays [doorman]
     * goes in the middle ([DOORMAN_SPOT]), and everyone else keeps their order around them - top
     * left, top right, then below. Null when nobody in the menu plays [doorman].
     */
    fun withDoorman(arranged: List<Teammate?>, doorman: String): List<Teammate?>? {
        val man = arranged.firstOrNull { it?.dungeonClass == doorman } ?: return null
        val others = arranged.filterNotNull().filter { it != man }
        return listOf(others.getOrNull(0), others.getOrNull(1), man, others.getOrNull(2))
    }

    // How far from a wither door's middle the doorman can stand and be at it: pressed up against
    // its face is under 2 blocks, and a step back is still at it.
    private const val AT_DOOR_DISTANCE = 3.0
    private val AT_DOOR_HEIGHT = 67.0..74.0

    /** Whether a player at ([x], [y], [z]) is right next to the door whose middle column is
     * ([doorX], [doorZ]). */
    fun isAtDoor(x: Double, y: Double, z: Double, doorX: Int, doorZ: Int): Boolean {
        if (y !in AT_DOOR_HEIGHT) return false
        val dx = x - (doorX + 0.5)
        val dz = z - (doorZ + 0.5)
        return dx * dx + dz * dz <= AT_DOOR_DISTANCE * AT_DOOR_DISTANCE
    }
}
