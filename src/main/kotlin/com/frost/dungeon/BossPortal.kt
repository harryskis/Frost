package com.frost.dungeon

import com.frost.config.ModConfig
import com.frost.gui.FrostTheme
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents
import net.minecraft.client.Minecraft
import net.minecraft.client.multiplayer.ClientLevel
import net.minecraft.core.BlockPos
import net.minecraft.gizmos.GizmoStyle
import net.minecraft.gizmos.Gizmos
import net.minecraft.world.item.DyeColor
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.phys.AABB

/**
 * 300 Score Portal: lights the blood room's portal to the boss up in Frost blue the moment the
 * run reaches 300 score, by the same score the Map Info shows - so you know it's safe to go in.
 * Like Odin's Highlight Portal. Where the portal is comes from [BossPortalRules], once the blood
 * room has loaded and its blue terracotta corner shows which way it faces.
 */
object BossPortal {
    private const val STROKE_WIDTH = 2f
    private const val S_PLUS = 300
    private const val FILL_ALPHA = 0x60
    // How far down and up the corner column the blue terracotta is looked for.
    private const val SCAN_BOTTOM_Y = 60
    private const val SCAN_TOP_Y = 160

    private var level: ClientLevel? = null
    private var portal: AABB? = null
    private var lit = false

    fun register() {
        ClientTickEvents.END_CLIENT_TICK.register { client -> onTick(client) }
        LevelRenderEvents.START_MAIN.register { onFrame() }
    }

    private fun onTick(client: Minecraft) {
        val current = client.level
        if (current !== level) {
            // A new level is a new run.
            level = current
            portal = null
            lit = false
        }
        if (current == null || !FunnyMap.inCatacombs || !ModConfig.isBossPortalEnabled()) {
            lit = false
            return
        }
        if (portal == null) portal = findPortal(current)
        lit = portal != null && (FunnyMap.currentScore() ?: 0) >= S_PLUS
    }

    /** The blood room's portal, or null until the room's loaded far enough to tell which way it faces. */
    private fun findPortal(level: ClientLevel): AABB? {
        val tile = FunnyMap.bloodRoomTile() ?: return null
        val centerX = FunnyMapLayout.tileToWorld(tile.x.toDouble()).toInt()
        val centerZ = FunnyMapLayout.tileToWorld(tile.z.toDouble()).toInt()
        val blueTerracotta = Blocks.DYED_TERRACOTTA.pick(DyeColor.BLUE)
        val facing = BossPortalRules.Facing.entries.firstOrNull { facing ->
            (SCAN_BOTTOM_Y..SCAN_TOP_Y).any { y ->
                level.getBlockState(BlockPos(centerX + facing.cornerX, y, centerZ + facing.cornerZ)).block === blueTerracotta
            }
        } ?: return null
        val box = BossPortalRules.portalBox(centerX, centerZ, facing)
        return AABB(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ)
    }

    private fun onFrame() {
        val box = portal
        if (!lit || box == null) return
        val color = FrostTheme.ACCENT
        val style = GizmoStyle.strokeAndFill(color, STROKE_WIDTH, (color and 0xFFFFFF) or (FILL_ALPHA shl 24))
        // See AimAssist for why this is explicitly scoped to the renderer's per-frame collector.
        Minecraft.getInstance().levelRenderer.collectPerFrameRenderThreadGizmos().use {
            Gizmos.cuboid(box, style)
        }
    }
}
