package dev.orbitvisual.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import dev.orbitvisual.OrbitVisual;
import dev.orbitvisual.module.ShaderSkyModule;
import dev.orbitvisual.module.ShaderSkyRenderer;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.client.renderer.state.level.SkyRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LevelRenderer.class)
abstract class LevelSkyMixin {
    @Shadow @Final private GameRenderer gameRenderer;
    @Shadow @Final private LevelRenderState levelRenderState;

    @WrapOperation(method = "lambda$addSkyPass$0", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/SkyRenderer;render(Lcom/mojang/renderpearl/api/buffers/GpuBufferSlice;Lnet/minecraft/client/renderer/state/level/SkyRenderState;)V"))
    private void orbitvisual$drawSky(SkyRenderer vanilla, GpuBufferSlice fog, SkyRenderState sky, Operation<Void> original) {
        if (!ShaderSkyRenderer.active(levelRenderState)) {
            original.call(vanilla, fog, sky);
            return;
        }
        if (OrbitVisual.shaderSky().value(ShaderSkyModule.Slider.STRENGTH) < 100) original.call(vanilla, fog, sky);
        else RenderSystem.setShaderFog(fog);
        ShaderSkyRenderer.draw(gameRenderer.mainRenderTarget(), levelRenderState);
    }

    // Both classic and order-independent transparency prepare clouds from this option.
    @ModifyExpressionValue(method = {"addMainPass", "prepareTranslucents", "executeClassicTransparency", "executeOit"},
            at = @At(value = "FIELD", target = "Lnet/minecraft/client/renderer/state/OptionsRenderState;cloudStatus:Lnet/minecraft/client/CloudStatus;"))
    private CloudStatus orbitvisual$omitVanillaClouds(CloudStatus vanilla) {
        return ShaderSkyRenderer.active(levelRenderState) ? CloudStatus.OFF : vanilla;
    }
}
