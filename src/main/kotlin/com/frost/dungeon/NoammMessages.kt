package com.frost.dungeon

import com.google.gson.JsonObject
import com.google.gson.JsonParser

/**
 * Reads the dungeon messages NoammAddons' websocket delivers - see [NoammBridge] - into Frost's
 * own terms, kept free of Minecraft types so it's unit-testable.
 *
 * NoammAddons lays the dungeon out on an 11 by 11 grid: rooms on the even columns and rows,
 * and the gaps between them - doors, or the joins inside a multi-tile room - on the odd ones.
 */
object NoammMessages {
    sealed class Message {
        /** The room [name] fills [tile]. */
        data class Room(val tile: GridPos, val name: String) : Message()

        /** A door of [kind] in [gap]. */
        data class Door(val gap: MapGap, val kind: DoorKind) : Message()

        /** Someone in the party has found [found] secrets in the room [room]. */
        data class Secrets(val room: String, val found: Int) : Message()

        /** A party member's mods saw the Mimic die. */
        data object MimicKilled : Message()

        /** A party member's mods saw a prince die. */
        data object PrinceKilled : Message()

        /** The player [uuid] killed a bat. */
        data class BatKilled(val uuid: String) : Message()
    }

    /** [json], one websocket message, as one of Frost's [Message]s - or null for anything else. */
    fun parse(json: String): Message? {
        val obj = runCatching { JsonParser.parseString(json).asJsonObject }.getOrNull() ?: return null
        return when (string(obj, "type")) {
            "dungeonroom" -> room(obj)
            "dungeondoor" -> door(obj)
            "dungeonmimic" -> Message.MimicKilled
            "dungeonprince" -> Message.PrinceKilled
            "dungeonbat" -> string(obj, "uuid")?.takeIf { it.isNotBlank() }?.let { Message.BatKilled(it) }
            "dungeonroomsecrets" -> {
                val room = string(obj, "room") ?: return null
                val found = int(obj, "secrets") ?: return null
                Message.Secrets(room, found)
            }
            else -> null
        }
    }

    private fun room(obj: JsonObject): Message.Room? {
        val name = string(obj, "name")?.takeIf { it.isNotBlank() } ?: return null
        val col = int(obj, "col") ?: return null
        val row = int(obj, "row") ?: return null
        // A join inside a room says nothing its tiles' own messages don't.
        if (col % 2 != 0 || row % 2 != 0) return null
        val tile = GridPos(col / 2, row / 2)
        return if (tile in FunnyMapLayout.tiles) Message.Room(tile, name) else null
    }

    private fun door(obj: JsonObject): Message.Door? {
        val col = int(obj, "col") ?: return null
        val row = int(obj, "row") ?: return null
        val gap = when {
            col % 2 != 0 && row % 2 == 0 -> MapGap(GridPos(col / 2, row / 2), horizontal = true)
            col % 2 == 0 && row % 2 != 0 -> MapGap(GridPos(col / 2, row / 2), horizontal = false)
            else -> return null
        }
        if (gap !in FunnyMapLayout.gaps) return null
        val kind = when (string(obj, "doorType")?.uppercase()) {
            "WITHER" -> DoorKind.WITHER
            "BLOOD" -> DoorKind.BLOOD
            else -> DoorKind.NORMAL
        }
        return Message.Door(gap, kind)
    }

    private fun string(obj: JsonObject, key: String): String? =
        obj.get(key)?.takeIf { it.isJsonPrimitive }?.asString

    private fun int(obj: JsonObject, key: String): Int? =
        obj.get(key)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }?.asInt
}
