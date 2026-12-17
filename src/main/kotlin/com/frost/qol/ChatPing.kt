package com.frost.qol

import com.frost.config.ModConfig
import com.frost.util.Sounds
import net.minecraft.client.Minecraft

/**
 * Chat Ping: plays a sound when someone writes @ and your name in chat, like "@Steve".
 */
object ChatPing {
    /** Fed every chat line, color codes already stripped. */
    fun onChat(text: String) {
        if (!ModConfig.isChatPingEnabled()) return
        val name = Minecraft.getInstance().user.name
        if (ChatPingRules.pings(text, name)) playSound()
    }

    fun playSound() = Sounds.play(ModConfig.getChatPingSound(), ModConfig.getChatPingSoundVolume(), ModConfig.getChatPingSoundPitch())
}

/** Whether a chat line pings a player - kept free of Minecraft so it's unit-testable. */
object ChatPingRules {
    // The name of whoever sent a line is the last word before its first ": " - "Party > [MVP+] Steve: hi",
    // or before a guild rank - "Guild > Steve [Member]: hi".
    private val SENDER = Regex("""(\w{1,16})(?: \[[^\]]+])?: """)

    /** True if [line] has "@name" - any case, and not as part of a longer name like "@Steve2" -
     * and wasn't sent by that player themself. */
    fun pings(line: String, name: String): Boolean {
        if (name.isBlank()) return false
        val mention = Regex("""(?<![\w@])@${Regex.escape(name)}(?!\w)""", RegexOption.IGNORE_CASE)
        val match = mention.find(line) ?: return false
        val sender = SENDER.find(line)?.takeIf { it.range.first < match.range.first }?.groupValues?.get(1)
        return !sender.equals(name, ignoreCase = true)
    }
}
