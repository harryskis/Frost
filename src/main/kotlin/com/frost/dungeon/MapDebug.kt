package com.frost.dungeon

import com.frost.util.TextUtils
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.minecraft.client.Minecraft
import net.minecraft.network.chat.Component
import net.minecraft.world.level.saveddata.maps.MapDecoration
import net.minecraft.world.level.saveddata.maps.MapDecorationTypes
import org.slf4j.LoggerFactory

/**
 * `/ft debug map`: for 10 seconds, writes to the game log every tick where each teammate's head
 * on the dungeon map gets its place and direction from - the loaded player (with the head turn
 * the game has for them) or the in-game map's markers, which teammate each marker went to, and
 * any second player entity going by the same name. For tracking down heads that spin.
 */
object MapDebug {
    private val logger = LoggerFactory.getLogger("frost.mapdebug")
    private const val CAPTURE_TICKS = 200
    private var ticksLeft = 0
    private var tick = 0
    private var lastMarkers = ""

    fun register() {
        ClientTickEvents.END_CLIENT_TICK.register { onTick(it) }
    }

    fun start() {
        ticksLeft = CAPTURE_TICKS
        tick = 0
        lastMarkers = ""
        logger.info("[MapDebug] capture started")
    }

    /** The map's markers as they came, and which teammate each was given, logged when they change. */
    fun onMarkers(decorations: Iterable<MapDecoration>, order: List<String>, matched: Map<String, DungeonMapReader.Marker>) {
        if (ticksLeft <= 0) return
        val raw = decorations.joinToString(" ") { d ->
            val kind = if (d.type().value() == MapDecorationTypes.FRAME.value()) "self" else "other"
            "$kind(${d.x()},${d.y()},rot=${d.rot()})"
        }
        val given = matched.entries.joinToString(" ") { (name, m) -> "$name@(%.1f,%.1f,yaw=%.1f)".format(m.worldX, m.worldZ, m.yaw) }
        val line = "markers: $raw | order: $order | given: $given"
        if (line == lastMarkers) return
        lastMarkers = line
        logger.info("[MapDebug] t=$tick $line")
    }

    private fun onTick(client: Minecraft) {
        if (ticksLeft <= 0) return
        ticksLeft--
        tick++
        val level = client.level ?: return
        val self = client.player ?: return
        for (name in FunnyMap.partyNames) {
            if (name == self.gameProfile.name) continue
            val entities = level.players().filter { it.gameProfile.name.equals(name, ignoreCase = true) }
            val seen = if (entities.isEmpty()) {
                "not loaded (drawn from its marker)"
            } else {
                entities.joinToString(" | ") { e ->
                    "id=${e.id} name=${e.gameProfile.name} ticking=${level.isTickingEntity(e)} at=(%.1f,%.1f) dist=%.0f headO=%.1f head=%.1f yRot=%.1f"
                        .format(e.x, e.z, e.distanceTo(self), e.yHeadRotO, e.yHeadRot, e.yRot)
                }
            }
            logger.info("[MapDebug] t=$tick $name: $seen")
        }
        if (ticksLeft == 0) {
            logger.info("[MapDebug] capture finished")
            self.sendSystemMessage(Component.literal("${TextUtils.FROST_TAG}§aMap debug capture done. Send your latest.log (logs folder)."))
        }
    }
}
