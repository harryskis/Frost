package com.frost.mixin;

import com.frost.dungeon.LeapFix;
import com.frost.dungeon.ProfitTracker;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells Leap Fix and the Profit Tracker which slot was clicked in a menu, before the click goes to the server. */
@Mixin(MultiPlayerGameMode.class)
public abstract class MultiPlayerGameModeMixin {
    @Inject(method = "handleContainerInput", at = @At("HEAD"))
    private void frost$onContainerInput(int containerId, int slotId, int button, ContainerInput input, Player player, CallbackInfo ci) {
        LeapFix.onContainerClick(containerId, slotId);
        ProfitTracker.onContainerClick(containerId, slotId);
    }
}
