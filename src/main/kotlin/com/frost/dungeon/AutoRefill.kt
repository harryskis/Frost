package com.frost.dungeon

import com.frost.config.ModConfig
import com.frost.parsing.ChatParser
import com.frost.util.TextUtils
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.fabricmc.loader.api.FabricLoader
import net.minecraft.client.Minecraft
import net.minecraft.client.multiplayer.ClientLevel
import net.minecraft.network.chat.Component

/**
 * Auto Refill: tops up your ender pearls and Superboom TNT from your sacks as you enter each
 * dungeon, with Odin's own `/od ep` and `/od sb` - two seconds apart, so the sack commands don't
 * trip over each other. Needs Odin installed; without it, says so instead.
 */
object AutoRefill {
    private const val ODIN_MOD_ID = "odin"
    private const val GAP_MILLIS = 2000L

    private var level: ClientLevel? = null
    private var doneThisDungeon = false
    private val queue = ArrayDeque<String>()
    private var nextAt = 0L

    fun register() {
        ClientTickEvents.END_CLIENT_TICK.register(::onTick)
    }

    /** Fed every chat line by Frost's own listener. */
    fun onChat(text: String) {
        syncLevel(Minecraft.getInstance())
        if (doneThisDungeon || !ChatParser.isDungeonEnteredMessage(text) || !ModConfig.isAutoRefillEnabled()) return
        doneThisDungeon = true
        val commands = buildList {
            if (ModConfig.isAutoRefillPearls()) add("od ep")
            if (ModConfig.isAutoRefillSuperboom()) add("od sb")
        }
        if (commands.isEmpty()) return
        if (!FabricLoader.getInstance().isModLoaded(ODIN_MOD_ID)) {
            tell("§cAuto Refill needs Odin installed - it uses Odin's /od ep and /od sb.")
            return
        }
        queue.clear()
        queue.addAll(commands)
        nextAt = System.currentTimeMillis()
    }

    private fun onTick(client: Minecraft) {
        syncLevel(client)
        if (queue.isEmpty() || System.currentTimeMillis() < nextAt) return
        val connection = client.player?.connection ?: return
        connection.sendCommand(queue.removeFirst())
        nextAt = System.currentTimeMillis() + GAP_MILLIS
    }

    /** A new level is a new dungeon, or none. Checked on chat too, in case the dungeon's entry line
     * comes in before a tick has seen the new level. */
    private fun syncLevel(client: Minecraft) {
        if (client.level === level) return
        level = client.level
        doneThisDungeon = false
        queue.clear()
    }

    private fun tell(text: String) {
        Minecraft.getInstance().player?.sendSystemMessage(Component.literal(TextUtils.FROST_TAG + text))
    }
}
