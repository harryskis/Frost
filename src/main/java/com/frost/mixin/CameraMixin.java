package com.frost.mixin;

import com.frost.config.ModConfig;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Custom FOV: swaps the FOV from Video Settings for Frost's own, which can go past its 110 cap.
 * Only the base value is replaced, so sprinting, speed and water still change it as normal - and
 * chunk culling uses it too, so the wider edges of the view aren't left unrendered.
 */
@Mixin(Camera.class)
public abstract class CameraMixin {
    @ModifyExpressionValue(
        method = {"calculateFov", "createProjectionMatrixForCulling"},
        at = @At(value = "INVOKE", target = "Ljava/lang/Integer;intValue()I")
    )
    private int frost$customFov(int fov) {
        return ModConfig.INSTANCE.isCustomFovEnabled() ? ModConfig.INSTANCE.getCustomFov() : fov;
    }
}
