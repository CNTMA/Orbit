package com.orbitdlc.client.mixin.combat;

import com.orbitdlc.client.module.visual.KillCorpseState;
import com.orbitdlc.client.module.visual.KillEffect;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityRenderer.class)
abstract class KillCorpseExtractMixin {
    @Inject(method = "extractRenderState", at = @At("HEAD"))
    private void orbitdlc$markReplacedModel(Entity entity, EntityRenderState state, float partial, CallbackInfo callback) {
        ((KillCorpseState) state).orbitdlc$setKillCorpse(KillEffect.INSTANCE.replacesCorpse(entity.getId()));
    }
}