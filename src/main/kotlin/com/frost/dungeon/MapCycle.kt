package com.frost.dungeon

import com.frost.config.ModConfig
import com.frost.parsing.ChatParser
import com.frost.util.TextUtils
import com.mojang.blaze3d.platform.InputConstants
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.minecraft.client.Minecraft
import net.minecraft.client.multiplayer.ClientLevel
import net.minecraft.network.chat.Component

/**
 * Map Cycle Helper's queueing and partying.
 *
 * Map Cycle queues the same floor again as soon as Hypixel's 30 seconds between runs have
 * passed, over and over, until [BloodRushAlert] finds a blood rush short enough to stop for and
 * calls [pause] - which it can do at any point before then, as walking around the starting room
 * loads more of the map. A run that's started is never left, unless you're in it solo.
 *
 * Auto Party keeps the last full party seen in a dungeon. Its key invites them all with one /p
 * (or the command typed into the menu instead), waits for every one of them to join, then
 * warps the party in two seconds later.
 */
object MapCycle {
    private const val FULL_PARTY = 5
    private const val WARP_DELAY_MILLIS = 2000L

    // How long Hypixel keeps a party invite open.
    private const val INVITE_MILLIS = 60_000L

    private var level: ClientLevel? = null
    private var floor: String? = null
    private var enteredAt = 0L
    private var joinedAt = 0L

    // Whether this dungeon has stopped Map Cycle: a short blood rush, a started run, or it's queued.
    private var paused = false

    private var partyKeyHeld = false
    private val waitingFor = LinkedHashSet<String>()
    private var invitedAt = 0L
    private var warpAt = 0L

    fun register() {
        ClientTickEvents.END_CLIENT_TICK.register(::onTick)
    }

    /** Fed the scoreboard's floor, like "M5" or "F7", by Frost's own polling. */
    fun onFloor(raw: String) {
        floor = raw
    }

    /** Fed every chat line by Frost's own listener. */
    fun onChat(text: String) {
        if (ChatParser.isDungeonEnteredMessage(text)) enteredAt = System.currentTimeMillis()
        val joined = MapCycleRules.joinedPartyName(text) ?: return
        if (waitingFor.remove(joined.lowercase()) && waitingFor.isEmpty() && invitedAt != 0L) {
            invitedAt = 0L
            warpAt = System.currentTimeMillis() + WARP_DELAY_MILLIS
        }
    }

    /** A blood rush worth stopping for, like "3 ROOMS": this dungeon is the one. */
    fun pause(reason: String) {
        if (paused) return
        paused = true
        if (isCycling()) tell("§aMap Cycle stopped: §f$reason")
    }

    /** The run's begun, so it mustn't be queued away. */
    fun onRunStarted() {
        paused = true
    }

    private fun isCycling() = ModConfig.isMapCycleHelperEnabled() && ModConfig.isMapCycleEnabled()

    private fun onTick(client: Minecraft) {
        if (client.level !== level) {
            level = client.level
            joinedAt = 0L
            paused = false
        }
        val now = System.currentTimeMillis()
        if (FunnyMap.inCatacombs) {
            if (joinedAt == 0L) joinedAt = now
            saveParty(client)
            requeueIfDue(client, now)
        }
        checkPartyKey(client)
        updateInvite(client, now)
    }

    private fun requeueIfDue(client: Minecraft, now: Long) {
        if (paused || !isCycling()) return
        if (now < InstaclearRules.restartAt(enteredAt, joinedAt, now)) return
        paused = true
        val instance = floor?.let(DungeonFloor::instanceName)
        if (instance == null) {
            tell("§cCouldn't tell which floor this is, so Map Cycle can't queue it again.")
            return
        }
        client.player?.connection?.sendCommand("joininstance $instance")
        RequeueWarp.arm()
    }

    /** Keeps the dungeon's party for Auto Party whenever it's a full one that's changed. */
    private fun saveParty(client: Minecraft) {
        val names = FunnyMap.partyNames.toList()
        if (names.size != FULL_PARTY || client.player == null) return
        if (names.map(String::lowercase).toSet() == ModConfig.getAutoPartyNames().map(String::lowercase).toSet()) return
        ModConfig.setAutoPartyNames(names)
    }

    /** Skipped while a screen is open, so typing or binding the key can't also fire it. */
    private fun checkPartyKey(client: Minecraft) {
        val key = ModConfig.getAutoPartyKey()
        val down = key >= 0 && client.gui.screen() == null && InputConstants.isKeyDown(key)
        if (down && !partyKeyHeld && ModConfig.isAutoPartyActive()) invite(client)
        partyKeyHeld = down
    }

    private fun invite(client: Minecraft) {
        val player = client.player ?: return
        val command = MapCycleRules.inviteCommand(ModConfig.getAutoPartyCommand(), ModConfig.getAutoPartyNames(), player.gameProfile.name)
        if (command == null) {
            tell("§cNo party saved yet - play a run with a full party first, or type a Party Command in the menu.")
            return
        }
        player.connection.sendCommand(command)
        waitingFor.clear()
        waitingFor += MapCycleRules.invitedNames(command)
        invitedAt = if (waitingFor.isEmpty()) 0L else System.currentTimeMillis()
        warpAt = 0L
    }

    private fun updateInvite(client: Minecraft, now: Long) {
        if (invitedAt != 0L && now - invitedAt > INVITE_MILLIS) {
            tell("§cNot everyone joined, so the party wasn't warped: §f${waitingFor.joinToString(", ")}")
            invitedAt = 0L
            waitingFor.clear()
        }
        if (warpAt != 0L && now >= warpAt) {
            warpAt = 0L
            client.player?.connection?.sendCommand("p warp")
        }
    }

    private fun tell(text: String) {
        Minecraft.getInstance().player?.sendSystemMessage(Component.literal(TextUtils.FROST_TAG + text))
    }

    /** The saved party, for the menu's Show Saved Party. */
    fun showSavedParty() {
        val names = ModConfig.getAutoPartyNames()
        tell(if (names.isEmpty()) "§7No party saved yet." else "§7Saved party: §f${names.joinToString(", ")}")
    }
}
