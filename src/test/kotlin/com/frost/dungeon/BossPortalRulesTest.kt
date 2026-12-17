package com.frost.dungeon

import com.frost.dungeon.BossPortalRules.Facing
import kotlin.test.Test
import kotlin.test.assertEquals

class BossPortalRulesTest {
    /** Odin's getRealCoords: the room-relative position turned by the room's facing, then moved
     * to its blue terracotta corner. */
    private fun odinReal(x: Int, z: Int, centerX: Int, centerZ: Int, facing: Facing): Pair<Int, Int> {
        val (rx, rz) = when (facing) {
            Facing.NORTH -> -x to -z
            Facing.WEST -> -z to x
            Facing.SOUTH -> x to z
            Facing.EAST -> z to -x
        }
        return (rx + centerX + facing.cornerX) to (rz + centerZ + facing.cornerZ)
    }

    @Test
    fun `the portal is where Odin puts it, whichever way the room faces`() {
        val centerX = -153
        val centerZ = -89
        for (facing in Facing.entries) {
            val (x1, z1) = odinReal(16, 29, centerX, centerZ, facing)
            val (x2, z2) = odinReal(14, 29, centerX, centerZ, facing)
            val expected = BossPortalRules.Box(
                minOf(x1, x2).toDouble(), 65.0, minOf(z1, z2).toDouble(),
                maxOf(x1, x2) + 1.0, 75.0, maxOf(z1, z2) + 1.0,
            )
            assertEquals(expected, BossPortalRules.portalBox(centerX, centerZ, facing), facing.name)
        }
    }
}
