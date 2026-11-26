package com.orbitdlc.client.mixin.world;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.orbitdlc.client.module.world.Nebula;
import com.orbitdlc.client.module.world.RealisticSky;
import com.orbitdlc.client.module.world.ShaderSky;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.client.renderer.state.level.SkyRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SkyRenderer.class)
abstract class ShaderSkyMixin {
    @Shadow @Final private RenderTarget renderTarget;

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void orbitdlc$renderSky(GpuBufferSlice fog, SkyRenderState state, CallbackInfo callback) {
        if (RealisticSky.render(state, renderTarget) || ShaderSky.render(state, renderTarget)) {
            Nebula.INSTANCE.render(state, renderTarget);
            callback.cancel();
        }
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void orbitdlc$renderAurora(GpuBufferSlice fog, SkyRenderState state, CallbackInfo callback) {
        Nebula.INSTANCE.render(state, renderTarget);
    }
}

