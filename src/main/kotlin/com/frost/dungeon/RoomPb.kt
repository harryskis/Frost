package com.frost.dungeon

import com.frost.config.ModConfig
import com.frost.parsing.ActionBarParser
import com.frost.util.TextUtils
import net.minecraft.client.Minecraft
import net.minecraft.client.multiplayer.ClientLevel
import net.minecraft.network.chat.Component

/**
 * Room PB: times how long you take to get every secret in a room, from the first secret to the
 * last (see [RoomPbRules]), and keeps your best for each room. Rooms with a single secret aren't
 * timed, and nor is a room a teammate was in as a secret was found - it may not have been yours.
 */
object RoomPb {
    private var level: ClientLevel? = null
    private val attempts = HashMap<String, RoomPbRules.Attempt>()

    /** Fed every action bar message. The bar shows the secrets of the room you're standing in. */
    fun onActionBar(text: String) {
        if (!ModConfig.isRoomPbEnabled() || !FunnyMap.inCatacombs) return
        val client = Minecraft.getInstance()
        val player = client.player ?: return
        if (client.level !== level) {
            level = client.level
            attempts.clear()
        }
        val (found, total) = ActionBarParser.parseRoomSecrets(text) ?: return
        val tile = GridPos(FunnyMapLayout.worldToTile(player.x), FunnyMapLayout.worldToTile(player.z))
        val room = FunnyMap.roomAt(tile) ?: return
        // The bar can lag a moment behind as you cross into a new room.
        if (room.secrets != total || total < RoomPbRules.MIN_SECRETS) return

        val attempt = attempts.getOrPut(room.name) { RoomPbRules.Attempt(found) }
        val time = attempt.onCount(found, total, System.currentTimeMillis(), teammateIn(room)) ?: return
        finish(room.name, time, attempt.assisted)
    }

    private fun teammateIn(room: RoomDatabase.RoomInfo): Boolean {
        val client = Minecraft.getInstance()
        val self = client.player ?: return false
        val level = client.level ?: return false
        // Only the living party: some dungeon mobs are players too, and a dead teammate's ghost
        // is invisible.
        return level.players().any { other ->
            other !== self && !other.isInvisible && other.gameProfile.name in FunnyMap.partyNames &&
                FunnyMap.roomAt(GridPos(FunnyMapLayout.worldToTile(other.x), FunnyMapLayout.worldToTile(other.z))) == room
        }
    }

    private fun finish(roomName: String, time: Long, assisted: Boolean) {
        val shown = RoomPbRules.formatTime(time)
        if (assisted) {
            tell("§b$roomName§7: §f$shown §8(a teammate was in the room - not counted)")
            return
        }
        val best = ModConfig.getRoomPb(roomName)
        when {
            best == null -> {
                ModConfig.setRoomPb(roomName, time)
                tell("§a§lNEW PB! §b$roomName§7: §f$shown")
            }
            time < best -> {
                ModConfig.setRoomPb(roomName, time)
                tell("§a§lNEW PB! §b$roomName§7: §f$shown §7(was ${RoomPbRules.formatTime(best)})")
            }
            else -> tell("§b$roomName§7: §f$shown §7(PB ${RoomPbRules.formatTime(best)})")
        }
    }

    /** What `/frost rpb <room>` says: your best for that room, matched by name in any case. */
    fun describe(query: String): String {
        val room = RoomDatabase.allRooms.firstOrNull { it.name.equals(query.trim(), ignoreCase = true) }
            ?: return "§cNo room called \"${query.trim()}\". Press Tab after /frost rpb to see the room names."
        if (room.secrets < RoomPbRules.MIN_SECRETS) {
            return "§b${room.name} §7has ${if (room.secrets == 1) "only 1 secret" else "no secrets"}, so it isn't timed."
        }
        val best = ModConfig.getRoomPb(room.name) ?: return "§7No PB yet for §b${room.name}§7."
        return "§b${room.name} §7PB: §f${RoomPbRules.formatTime(best)} §7for ${room.secrets} secrets."
    }

    /** The names `/frost rpb` suggests: every room that's timed. */
    fun roomNames(): List<String> = RoomDatabase.allRooms.filter { it.secrets >= RoomPbRules.MIN_SECRETS }.map { it.name }.distinct()

    private fun tell(text: String) {
        Minecraft.getInstance().player?.sendSystemMessage(Component.literal(TextUtils.FROST_TAG + text))
    }
}
