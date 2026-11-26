package com.orbitdlc.client.mixin.server;

import com.mojang.blaze3d.vertex.PoseStack;
import com.orbitdlc.client.module.utility.reallyworld.RWHelperRender;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
abstract class RWHelperRenderMixin {
    @Unique private final RWHelperRender orbitdlc$rwHelperRender = new RWHelperRender();

    @Inject(method = "submitBlockEntities", at = @At("HEAD"))
    private void orbitdlc$submitItemRanges(PoseStack pose, LevelRenderState state, SubmitNodeCollector collector,
                                          CallbackInfo callback) {
        orbitdlc$rwHelperRender.submit(pose, state.cameraRenderState.pos, collector);
    }
}
