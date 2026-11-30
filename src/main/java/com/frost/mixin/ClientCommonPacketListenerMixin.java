package com.frost.mixin;

import com.frost.dungeon.BloodTimer;
import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.network.protocol.common.ClientboundPingPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Hypixel sends a ping packet every server tick, so counting them counts the server's ticks -
 * what Odin's tick timers go by. Hooked past the hand-off to the main thread, so each ping is
 * counted once, there.
 */
@Mixin(ClientCommonPacketListenerImpl.class)
public abstract class ClientCommonPacketListenerMixin {
    @Inject(
        method = "handlePing",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/network/PacketProcessor;)V",
            shift = At.Shift.AFTER
        )
    )
    private void frost$onPing(ClientboundPingPacket packet, CallbackInfo ci) {
        // A ping with id 0 isn't one of the per-tick ones.
        if (packet.getId() != 0) BloodTimer.onServerTick();
    }
}
