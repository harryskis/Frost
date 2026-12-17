package com.frost.dungeon

/**
 * Where the blood room's portal to the boss is, so it can be lit up at 300 score. Taken from
 * Odin's Highlight Portal: every blood room is the same 1x1 room, turned one of four ways. Which
 * way is marked by a blue terracotta block in one corner, 15 blocks out from the center each way,
 * and the portal stands against
 * one wall, 14 blocks out from the center, three blocks wide, from y 65 to 74.
 */
object BossPortalRules {
    /** The four ways a room can face, by the corner its blue terracotta is in, from the center. */
    enum class Facing(val cornerX: Int, val cornerZ: Int) {
        NORTH(15, 15),
        SOUTH(-15, -15),
        WEST(15, -15),
        EAST(-15, 15),
    }

    data class Box(val minX: Double, val minY: Double, val minZ: Double, val maxX: Double, val maxY: Double, val maxZ: Double)

    private const val WALL_OFFSET = 14
    private const val HALF_WIDTH = 1
    private const val BOTTOM_Y = 65.0
    private const val TOP_Y = 75.0

    /** The portal's box in the blood room whose center block is ([centerX], [centerZ]). */
    fun portalBox(centerX: Int, centerZ: Int, facing: Facing): Box {
        val (minX, maxX, minZ, maxZ) = when (facing) {
            Facing.NORTH -> listOf(centerX - HALF_WIDTH, centerX + HALF_WIDTH, centerZ - WALL_OFFSET, centerZ - WALL_OFFSET)
            Facing.SOUTH -> listOf(centerX - HALF_WIDTH, centerX + HALF_WIDTH, centerZ + WALL_OFFSET, centerZ + WALL_OFFSET)
            Facing.WEST -> listOf(centerX - WALL_OFFSET, centerX - WALL_OFFSET, centerZ - HALF_WIDTH, centerZ + HALF_WIDTH)
            Facing.EAST -> listOf(centerX + WALL_OFFSET, centerX + WALL_OFFSET, centerZ - HALF_WIDTH, centerZ + HALF_WIDTH)
        }
        return Box(minX.toDouble(), BOTTOM_Y, minZ.toDouble(), maxX + 1.0, TOP_Y, maxZ + 1.0)
    }
}
