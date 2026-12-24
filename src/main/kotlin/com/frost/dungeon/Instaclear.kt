package com.frost.dungeon

import com.frost.config.ModConfig
import com.frost.gui.TextAlerts
import com.frost.party.PartyLeader
import com.frost.party.PartyLeaderRules
import com.frost.parsing.ChatParser
import com.frost.util.Sounds
import com.frost.util.TextUtils
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.minecraft.client.Minecraft
import net.minecraft.client.multiplayer.ClientLevel
import net.minecraft.network.chat.Component

/**
 * Instaclear Detection: when a blood rush room is instacleared (see [InstaclearRules]), shows a message in
 * the middle of the screen and can tell the party in chat. Auto Restart on IC then queues the
 * same floor again, once the 30 seconds Hypixel makes a party wait between runs have passed - or,
 * when someone else leads the party, asks them to in party chat, with "!m5" for M5.
 *
 * Goes by the in-game map, so it works without Dungeon Map on. Which rooms are on the blood rush,
 * and the room's name, come from [FunnyMap]'s world scan, which needs the room's chunk loaded.
 */
object Instaclear {
    private const val MILLIS_PER_SECOND = 1000L
    private const val ALERT_X = 0.5f
    private const val ALERT_Y = 0.45f
    private const val ALERT_SIZE = 300

    private var level: ClientLevel? = null
    private var mapLayout: DungeonMapReader.PixelLayout? = null

    // Null until the map has been read once, so a room already cleared when it's first seen isn't
    // taken for an instaclear.
    private var openedBefore: Set<GridPos>? = null
    private var floor: String? = null
    private var enteredAt = 0L
    private var joinedAt = 0L
    private var restartAt = 0L
    private var restartInstance: String? = null
    private var restartFloor: String? = null

    fun register() {
        ClientTickEvents.END_CLIENT_TICK.register(::onTick)
    }

    /** Fed the scoreboard's floor, like "M5" or "F7", by Frost's own polling. */
    fun onFloor(raw: String) {
        floor = raw
    }

    /** Fed every chat line by Frost's own listener. Kept from one level to the next, as it can come
     * just before the warp into the run. */
    fun onChat(text: String) {
        if (ChatParser.isDungeonEnteredMessage(text)) enteredAt = System.currentTimeMillis()
    }

    /** Fed the in-game map by Frost's own polling, whenever it has it. */
    fun onDungeonMap(colors: ByteArray) {
        if (!ModConfig.isInstaclearEnabled() || !FunnyMap.inCatacombs) return
        val layout = mapLayout ?: DungeonMapReader.findLayout(colors)?.also { mapLayout = it } ?: return
        val types = DungeonMapReader.roomTypes(colors, layout)
        val before = openedBefore
        openedBefore = types.keys
        if (before == null) return
        // Only a blood rush room matters: its key is what opens the way on.
        val tiles = InstaclearRules.instacleared(before, types.keys, DungeonMapReader.checkmarks(colors, layout), types)
            .filterTo(mutableSetOf(), FunnyMap::isOnBloodRush)
        // A room of several tiles turns over all at once, so this is one instaclear.
        if (tiles.isNotEmpty()) onInstaclear(tiles.firstNotNullOfOrNull(FunnyMap::roomAt)?.name)
    }

    private fun onInstaclear(roomName: String?) {
        showAlert()
        if (ModConfig.isInstaclearSoundEnabled()) playSound()
        if (ModConfig.isInstaclearChatEnabled()) {
            Minecraft.getInstance().player?.connection?.sendCommand("pc ${InstaclearRules.chatMessage(roomName)}")
        }
        if (ModConfig.isAutoRestartOnInstaclearEnabled()) scheduleRestart()
    }

    /** The on-screen message as it's set up now. Also the test button in the menu. */
    fun showAlert() = TextAlerts.show(
        this,
        ModConfig.getInstaclearMessage(),
        ModConfig.getInstaclearColor(),
        ALERT_X,
        ALERT_Y,
        ALERT_SIZE,
        ModConfig.getInstaclearSeconds() * MILLIS_PER_SECOND,
    )

    /** The chosen sound at its chosen volume and pitch. Also the test button in the menu. */
    fun playSound() = Sounds.play(ModConfig.getInstaclearSound(), ModConfig.getInstaclearSoundVolume(), ModConfig.getInstaclearSoundPitch())

    private fun scheduleRestart() {
        if (restartAt != 0L) return
        val instance = floor?.let(DungeonFloor::instanceName)
        if (instance == null) {
            tell("§cCouldn't tell which floor this is, so it can't be queued again.")
            return
        }
        val now = System.currentTimeMillis()
        restartAt = InstaclearRules.restartAt(enteredAt, joinedAt, now)
        restartInstance = instance
        restartFloor = floor
        val seconds = (restartAt - now + MILLIS_PER_SECOND - 1) / MILLIS_PER_SECOND
        if (PartyLeader.isSomeoneElse()) {
            tell("§7Asking the party leader to queue §f$floor §7again in §f${seconds}s§7.")
        } else {
            tell("§7Queueing §f$floor §7again in §f${seconds}s§7.")
        }
    }

    private fun onTick(client: Minecraft) {
        val current = client.level
        if (current !== level) {
            // A new level is a new run, or none - a restart still waiting is no longer wanted.
            level = current
            mapLayout = null
            openedBefore = null
            joinedAt = 0L
            restartAt = 0L
            restartInstance = null
            restartFloor = null
        }
        if (joinedAt == 0L && FunnyMap.inCatacombs) joinedAt = System.currentTimeMillis()
        if (restartAt == 0L || System.currentTimeMillis() < restartAt) return
        val instance = restartInstance
        val restart = restartFloor
        restartAt = 0L
        restartInstance = null
        restartFloor = null
        if (instance == null || restart == null || !ModConfig.isAutoRestartOnInstaclearEnabled()) return
        if (PartyLeader.isSomeoneElse()) {
            // Only the leader can queue: ask their mod to, the way a party member would by hand.
            client.player?.connection?.sendCommand("pc ${PartyLeaderRules.queueCommand(restart)}")
        } else {
            client.player?.connection?.sendCommand("joininstance $instance")
            RequeueWarp.arm()
        }
    }

    private fun tell(text: String) {
        Minecraft.getInstance().player?.sendSystemMessage(Component.literal(TextUtils.FROST_TAG + text))
    }
}
