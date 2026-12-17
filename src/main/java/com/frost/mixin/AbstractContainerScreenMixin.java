package com.frost.mixin;

import com.frost.dungeon.LeapMenu;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Sends clicks and the 1-4 keys in Hypixel's leap menu to Frost's Leap Menu instead. */
@Mixin(AbstractContainerScreen.class)
public abstract class AbstractContainerScreenMixin {
    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void frost$leapMenuClick(MouseButtonEvent event, boolean doubleClick, CallbackInfoReturnable<Boolean> cir) {
        if (LeapMenu.mouseClicked((Screen) (Object) this, event.x(), event.y(), event.button())) cir.setReturnValue(true);
    }

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void frost$leapMenuKey(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
        if (LeapMenu.keyPressed((Screen) (Object) this, event.key())) cir.setReturnValue(true);
    }
}
