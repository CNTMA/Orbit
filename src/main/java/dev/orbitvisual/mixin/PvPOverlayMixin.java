package dev.orbitvisual.mixin;

import dev.orbitvisual.module.PvPTweaksModule;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import static dev.orbitvisual.module.PvPTweaksModule.Option.*;

@Mixin(ScreenEffectRenderer.class)
abstract class PvPOverlayMixin {
    @Inject(method = "submitFire", at = @At("HEAD"), cancellable = true)
    private static void orbitvisual$screenFire(CallbackInfo ci) {
        if (PvPTweaksModule.suppresses(FIRE)) ci.cancel();
    }

    @Inject(method = "submitBlockSprite", at = @At("HEAD"), cancellable = true)
    private static void orbitvisual$insideBlock(CallbackInfo ci) {
        if (PvPTweaksModule.suppresses(IN_BLOCK)) ci.cancel();
    }

    @Inject(method = "submitWater", at = @At("HEAD"), cancellable = true)
    private static void orbitvisual$underwaterFilter(CallbackInfo ci) {
        if (PvPTweaksModule.suppresses(WATER)) ci.cancel();
    }
}
