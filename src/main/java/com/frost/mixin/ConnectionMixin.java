package com.frost.mixin;

import com.frost.util.ServerTicks;
import io.netty.channel.ChannelHandlerContext;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Hands every packet to ServerTicks as it arrives, once, on the network thread - where Odin and
 * NoammAddons read packets for their server tick counts too.
 */
@Mixin(Connection.class)
public abstract class ConnectionMixin {
    @Inject(method = "channelRead0(Lio/netty/channel/ChannelHandlerContext;Lnet/minecraft/network/protocol/Packet;)V", at = @At("HEAD"))
    private void frost$onPacket(ChannelHandlerContext context, Packet<?> packet, CallbackInfo ci) {
        ServerTicks.onPacket(packet);
    }
}
