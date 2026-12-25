package com.frost.mixin;

import com.frost.qol.ChatMath;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Math: just before a sign's text goes to the server, puts the answer in place of a sum on any line. */
@Mixin(AbstractSignEditScreen.class)
public abstract class AbstractSignEditScreenMixin {
    @Shadow @Final private String[] messages;

    @Inject(method = "removed", at = @At("HEAD"))
    private void frost$doMath(CallbackInfo ci) {
        for (int i = 0; i < messages.length; i++) messages[i] = ChatMath.signLine(messages[i]);
    }
}
