package com.frost.party

import com.frost.party.PartyClassRules.Event
import net.minecraft.client.Minecraft

/**
 * The party's classes as Frost remembers them, for the leap menu - see [PartyClassMemory]. Kept
 * for the whole session, across runs and lobbies, and fed every chat line and the dungeon's tab
 * list by Frost's own listeners.
 */
object PartyClasses {
    private val memory = PartyClassMemory()

    private fun self(): String? = Minecraft.getInstance().player?.gameProfile?.name

    fun classOf(name: String): String? = memory.classOf(name)

    fun all(): Map<String, String> = memory.all()

    fun onChat(text: String) {
        when (val event = PartyClassRules.parse(text, self())) {
            is Event.Selected -> memory.selected(event.name, event.dungeonClass)
            is Event.Joined -> if (!event.name.equals(self(), ignoreCase = true)) memory.joined(event.name, event.dungeonClass)
            is Event.Left -> memory.left(event.name)
            Event.NewParty -> memory.clear()
            null -> {}
        }
    }

    /** A party member's class on the dungeon's tab list - only used for someone not known yet. */
    fun onTabClass(name: String, dungeonClass: String) = memory.seen(name, dungeonClass)

    /** /ft class <name> <class>: set by hand, for when it's got someone wrong. */
    fun set(name: String, dungeonClass: String) = memory.selected(name, dungeonClass)

    /** /ft class reset: forget everyone, and go back to the tab list. */
    fun reset() = memory.clear()
}
