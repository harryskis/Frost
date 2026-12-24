package com.frost.party

import net.minecraft.client.Minecraft

/** Who leads the party you're in, as [PartyLeaderRules] reads it from chat. Null when you're in no
 * party, or it isn't known - as when Frost started with you already in one. */
object PartyLeader {
    var leader: String? = null
        private set

    /** Fed every chat line by Frost's own listener. */
    fun onChat(text: String) {
        val self = Minecraft.getInstance().player?.gameProfile?.name ?: return
        PartyLeaderRules.change(text, leader, self)?.let { leader = it.leader }
    }

    /** Whether someone else is known to lead your party. */
    fun isSomeoneElse(): Boolean {
        val self = Minecraft.getInstance().player?.gameProfile?.name ?: return false
        return leader?.equals(self, ignoreCase = true) == false
    }
}
