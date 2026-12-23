package com.frost.dungeon

import com.frost.util.PartyChat
import com.frost.Frost
import com.frost.config.ModConfig
import com.frost.gui.BigAlert
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry
import net.minecraft.client.Minecraft
import net.minecraft.resources.Identifier

/**
 * Map Cycle Helper's blood rush checks. Warns when the dungeon has a short blood rush, of the kinds
 * toggled (2 Room, Possible 2 Room, 3 Room, Possible 3 Room), which also stops [MapCycle] queueing
 * again; and with Announce Blood Rush, tells the party which rooms it goes through.
 *
 * Fed by [FunnyMap]'s scan for as long as everyone's still in the starting room, so a short rush
 * that only shows once more of the map has loaded - from walking around - is still caught. Chunks
 * arrive in bursts, so nothing is judged until the layout has stopped changing for a moment;
 * otherwise every dungeon would look like a possible short rush for the first second, with
 * nothing loaded. Each alert and announcement only comes once per dungeon, and none at all once
 * the run has started.
 */
object BloodRushAlert {
    private val HUD_ID = Identifier.fromNamespaceAndPath(Frost.MOD_ID, "blood_rush_alert")

    private const val ALERT_MILLIS = 5000L
    private const val SETTLE_MILLIS = 2000L

    // The last dungeon's sidebar can linger for a moment on arriving in a new one. Shorter than
    // SETTLE_MILLIS, so joining a run already in progress still can't get an alert in first.
    private const val STALE_SIDEBAR_MILLIS = 1500L

    private val RED = 0xFFFF2020.toInt()
    private val YELLOW = 0xFFFFE14D.toInt()

    private val alerted = mutableSetOf<String>()
    private val announced = mutableSetOf<String>()
    private var layoutSize = -1
    private var settledAt = 0L
    private var text = ""
    private var color = 0
    private var showUntil = 0L
    private var runStarted = false
    private var resetAt = 0L

    fun register() {
        HudElementRegistry.addLast(HUD_ID) { context, _ ->
            if (System.currentTimeMillis() < showUntil) BigAlert.draw(context, text, color)
        }
    }

    fun reset() {
        alerted.clear()
        announced.clear()
        layoutSize = -1
        showUntil = 0
        runStarted = false
        resetAt = System.currentTimeMillis()
    }

    /** Fed by Frost's own scoreboard polling and chat listener. Clears anything still on screen. */
    fun onRunStarted() {
        if (System.currentTimeMillis() - resetAt < STALE_SIDEBAR_MILLIS) return
        // Solo there's nobody to leave behind, so a started run can still be cycled away from: the
        // alerts keep checking the map, and Map Cycle keeps queueing until one stops it.
        if (FunnyMap.isSolo()) return
        runStarted = true
        showUntil = 0
        MapCycle.onRunStarted()
    }

    /** [unknownGaps] are the gaps that haven't loaded yet, which could still hold a door. */
    fun update(rooms: Map<GridPos, RoomDatabase.RoomInfo>, doors: Map<MapGap, DoorKind>, unknownGaps: Set<MapGap>) {
        if (runStarted) return
        val now = System.currentTimeMillis()
        val size = rooms.size + doors.size + unknownGaps.size
        if (size != layoutSize) {
            layoutSize = size
            settledAt = now + SETTLE_MILLIS
        }
        if (now < settledAt) return

        val known = FunnyMapLayout.bloodRushRoomCount(rooms, doors, unknownGaps)
        val possible = if (known == null) FunnyMapLayout.possibleBloodRushRoomCount(rooms, doors, unknownGaps) else null
        val count = known ?: possible ?: return
        val isPossible = known == null

        MapCycleRules.alertFor(count, isPossible, wanted())?.let(::alert)
        if (ModConfig.isAnnounceBloodRushEnabled() && MapCycleRules.isWorthAnnouncing(count, isPossible)) {
            val path = FunnyMapLayout.bloodRushPath(rooms, doors, unknownGaps) ?: return
            announce(MapCycleRules.announcement(FunnyMapLayout.roomNamesOn(path, rooms), count, isPossible))
        }
    }

    private fun wanted() = MapCycleRules.Wanted(
        twoRoom = ModConfig.isMapCycleTwoRoom(),
        possibleTwoRoom = ModConfig.isMapCyclePossibleTwoRoom(),
        threeRoom = ModConfig.isMapCycleThreeRoom(),
        possibleThreeRoom = ModConfig.isMapCyclePossibleThreeRoom(),
    )

    private fun alert(found: MapCycleRules.Alert) {
        MapCycle.pause(found.text)
        if (!alerted.add(found.text)) return
        text = found.text
        color = if (found.short) RED else YELLOW
        showUntil = System.currentTimeMillis() + ALERT_MILLIS
    }

    private fun announce(line: String) {
        if (!announced.add(line)) return
        Minecraft.getInstance().player?.connection?.sendCommand("pc ${PartyChat.safe(line)}")
    }
}
