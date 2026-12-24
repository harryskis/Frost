package com.frost.util

import net.minecraft.client.Minecraft
import net.minecraft.network.protocol.Packet
import net.minecraft.network.protocol.common.ClientboundKeepAlivePacket
import net.minecraft.network.protocol.common.ClientboundPingPacket
import net.minecraft.network.protocol.game.ClientboundLoginPacket
import net.minecraft.network.protocol.game.ClientboundRespawnPacket
import net.minecraft.network.protocol.game.ClientboundSetTimePacket
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket
import net.minecraft.network.protocol.ping.ClientboundPongResponsePacket
import org.slf4j.LoggerFactory

/**
 * The server's ticks, counted as NoammAddons counts them: see [ServerTickCounter]. Every packet is
 * fed in as it arrives, off the main thread (ConnectionMixin), and the ticks it stands for are
 * added on the main thread, in order with the packets handled there - so a chat line, like the
 * blood door opening, sees every tick that came before it and none after.
 */
object ServerTicks {
    private val logger = LoggerFactory.getLogger("frost.ticks")
    private val counter = ServerTickCounter()

    /** Server ticks counted since the game started. Read on the main thread. */
    var ticks = 0L
        private set

    /** Every packet received, from the network thread. */
    @JvmStatic
    fun onPacket(packet: Packet<*>) {
        val kind = when (packet) {
            is ClientboundKeepAlivePacket, is ClientboundSystemChatPacket, is ClientboundPongResponsePacket -> ServerTickCounter.Packet.Ignored
            is ClientboundLoginPacket, is ClientboundRespawnPacket -> ServerTickCounter.Packet.NewWorld
            is ClientboundPingPacket -> ServerTickCounter.Packet.Ping(packet.id)
            is ClientboundSetTimePacket -> ServerTickCounter.Packet.SetTime(packet.gameTime())
            else -> ServerTickCounter.Packet.Other
        }
        val wasBursts = counter.usingBursts
        val new = counter.onPacket(kind, System.nanoTime())
        if (!wasBursts && counter.usingBursts) logger.info("No tick pings in this world - counting server ticks from packet bursts and time packets")
        if (new > 0) Minecraft.getInstance().execute { ticks += new }
    }
}
