package dev.orbitvisual.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import dev.orbitvisual.OrbitVisual;
import dev.orbitvisual.module.RainRenderer;
import dev.orbitvisual.module.SnowRenderer;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import net.minecraft.client.renderer.state.level.WeatherRenderState;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(WeatherEffectRenderer.class)
abstract class WeatherRendererMixin {
    @Unique private boolean orbitvisual$skipVanillaMesh;

    @Inject(method = "prepare", at = @At("HEAD"), cancellable = true)
    private void orbitvisual$prepareVisibleWeather(Vec3 eye, WeatherRenderState weather, CallbackInfo ci) {
        orbitvisual$skipVanillaMesh = OrbitVisual.fastGraphics()
                && (weather.rainColumns.isEmpty() || RainRenderer.enabled())
                && (weather.snowColumns.isEmpty() || SnowRenderer.replacesVanillaSnow());
        if (orbitvisual$skipVanillaMesh) ci.cancel();
    }

    @Inject(method = "render(Lnet/minecraft/client/renderer/state/level/WeatherRenderState;Lcom/mojang/renderpearl/api/commands/RenderPass;Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;)V",
            at = @At("HEAD"), cancellable = true)
    private void orbitvisual$drawPreparedWeather(WeatherRenderState weather, RenderPass pass, RenderPipeline pipeline, CallbackInfo ci) {
        if (orbitvisual$skipVanillaMesh) ci.cancel();
    }

    @WrapWithCondition(method = "render(Lnet/minecraft/client/renderer/state/level/WeatherRenderState;Lcom/mojang/renderpearl/api/commands/RenderPass;Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/WeatherEffectRenderer;renderWeather(Lcom/mojang/renderpearl/api/commands/RenderPass;Lnet/minecraft/client/renderer/texture/AbstractTexture;II)V", ordinal = 0))
    private boolean orbitvisual$vanillaRain(WeatherEffectRenderer renderer, RenderPass pass, AbstractTexture texture, int start, int count) {
        return !RainRenderer.enabled();
    }

    @WrapWithCondition(method = "render(Lnet/minecraft/client/renderer/state/level/WeatherRenderState;Lcom/mojang/renderpearl/api/commands/RenderPass;Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/WeatherEffectRenderer;renderWeather(Lcom/mojang/renderpearl/api/commands/RenderPass;Lnet/minecraft/client/renderer/texture/AbstractTexture;II)V", ordinal = 1))
    private boolean orbitvisual$vanillaSnow(WeatherEffectRenderer renderer, RenderPass pass, AbstractTexture texture, int start, int count) {
        return !SnowRenderer.replacesVanillaSnow();
    }
}
