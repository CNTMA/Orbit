package com.orbitdlc.client.mixin.world;

import com.mojang.renderpearl.api.commands.RenderPass;
import com.orbitdlc.client.module.world.RealisticWeather;
import com.orbitdlc.client.module.world.Snow;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.state.level.WeatherRenderState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(WeatherEffectRenderer.class)
abstract class RealisticWeatherMixin {
    @Inject(method = "prepare", at = @At("HEAD"), cancellable = true)
    private void orbitdlc$prepare(Vec3 camera, WeatherRenderState state, CallbackInfo callback) {
        if (Snow.replacesWeather() || RealisticWeather.capture(state)) callback.cancel();
    }

    @Inject(method = "render(Lnet/minecraft/client/renderer/state/level/WeatherRenderState;Lcom/mojang/renderpearl/api/commands/RenderPass;)V",
            at = @At("HEAD"), cancellable = true)
    private void orbitdlc$render(WeatherRenderState state, RenderPass pass, CallbackInfo callback) {
        if (Snow.replacesWeather() || RealisticWeather.replaces(state)) callback.cancel();
    }

    @Inject(method = "renderOit", at = @At("HEAD"), cancellable = true)
    private void orbitdlc$renderOit(OitStage stage, WeatherRenderState state, RenderPass pass, CallbackInfo callback) {
        if (Snow.replacesWeather() || RealisticWeather.replaces(state)) callback.cancel();
    }
}
