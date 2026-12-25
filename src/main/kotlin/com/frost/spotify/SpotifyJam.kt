package com.frost.spotify

import com.frost.config.ModConfig
import com.frost.util.PartyChat
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents
import net.minecraft.client.Minecraft

/** When anyone in the party, you included, says "!jam" in party chat, posts your saved Spotify
 * Jam link there so they can join it. */
object SpotifyJam {
    // Hypixel won't let you say the same thing twice in a row quickly, and a few people asking
    // at once only needs one answer.
    private const val COOLDOWN_MILLIS = 5_000L
    private var lastSentAt = 0L

    fun register() {
        ClientReceiveMessageEvents.GAME.register { message, overlay -> if (!overlay) onMessage(message.string) }
    }

    private fun onMessage(text: String) {
        if (!ModConfig.isSpotifyLinkEnabled() || !ModConfig.isSpotifyJamReplyEnabled()) return
        val link = ModConfig.get().spotifyJamLink?.takeIf { it.isNotBlank() } ?: return
        if (!SpotifyJamRules.isRequest(text)) return
        val now = System.currentTimeMillis()
        if (now - lastSentAt < COOLDOWN_MILLIS) return
        lastSentAt = now
        Minecraft.getInstance().player?.connection?.sendCommand("pc ${PartyChat.safe(link)}")
    }
}
