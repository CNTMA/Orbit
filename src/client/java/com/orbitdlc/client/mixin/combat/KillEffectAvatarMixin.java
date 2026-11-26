package com.orbitdlc.client.mixin.combat;

import com.mojang.blaze3d.vertex.PoseStack;
import com.orbitdlc.client.module.visual.KillCorpseState;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntityRenderer.class)
abstract class KillEffectAvatarMixin {
    @Inject(method = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
            at = @At("HEAD"), cancellable = true)
    private void orbitdlc$replaceDeathAnimation(LivingEntityRenderState state, PoseStack pose, SubmitNodeCollector collector,
                                                 CameraRenderState camera, CallbackInfo callback) {
        if (((KillCorpseState) state).orbitdlc$isKillCorpse()) {
            callback.cancel();
        }
    }
}