package com.orbitdlc.client.mixin.world;

import com.orbitdlc.client.module.visual.KillEffect;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
abstract class KillEffectWorldMixin {
    @Inject(method = "submitFeatures", at = @At("TAIL"))
    private void orbitdlc$submitKillModel(LevelRenderState level, SubmitNodeCollector collector,
                                          boolean outline, CallbackInfo callback) {
        KillEffect.INSTANCE.submit(level.cameraRenderState, collector);
    }
}