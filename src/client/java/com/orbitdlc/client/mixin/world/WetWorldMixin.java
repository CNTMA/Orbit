package com.orbitdlc.client.mixin.world;

import com.orbitdlc.client.module.combat.TargetHudFire;
import com.orbitdlc.client.module.movement.JumpCircles;
import com.orbitdlc.client.module.movement.Trail;
import com.orbitdlc.client.module.visual.Beautiful;
import com.orbitdlc.client.module.visual.Bloom;
import com.orbitdlc.client.module.visual.MaceSmash;
import com.orbitdlc.client.module.visual.KillEffect;
import com.orbitdlc.client.module.visual.MotionBlur;
import com.orbitdlc.client.module.visual.ShaderCrystal;
import com.orbitdlc.client.module.visual.WetReflections;
import com.orbitdlc.client.module.world.BlockOverlay;
import com.orbitdlc.client.module.world.Clouds;
import com.orbitdlc.client.module.world.CustomFog;
import com.orbitdlc.client.module.world.RealisticWeather;
import com.orbitdlc.client.module.world.Snow;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
abstract class WetWorldMixin {
    @Inject(method = "renderLevel", at = @At("HEAD"))
    private void orbitdlc$beginCrystals(CallbackInfo callback) {
        ShaderCrystal.beginFrame();
        RealisticWeather.beginFrame();
    }

    @Inject(method = "renderLevel", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/client/renderer/LevelRenderer;render(Lcom/mojang/blaze3d/resource/GraphicsResourceAllocator;ZLnet/minecraft/client/renderer/state/level/CameraRenderState;Lcom/mojang/renderpearl/api/buffers/GpuBufferSlice;Lorg/joml/Vector4f;ZZ)V"))
    private void orbitdlc$shadeWetSurfaces(CallbackInfo callback) {
        var renderer = (GameRenderer) (Object) this;
        Clouds.render(renderer.mainRenderTarget(), renderer.mainCamera());
        WetReflections.apply(renderer.mainRenderTarget(), renderer.mainCamera());
        Snow.INSTANCE.renderFrost(renderer.mainRenderTarget(), renderer.mainCamera());
        BlockOverlay.render(renderer.mainRenderTarget(), renderer.mainCamera());
        ShaderCrystal.render(renderer.mainRenderTarget(), renderer.mainCamera());
        Beautiful.render(renderer.mainRenderTarget(), renderer.mainCamera());
        CustomFog.render(renderer.mainRenderTarget(), renderer.mainCamera());
        Trail.render(renderer.mainRenderTarget(), renderer.mainCamera());
        TargetHudFire.render(renderer.mainRenderTarget(), renderer.mainCamera());
        JumpCircles.render(renderer.mainRenderTarget(), renderer.mainCamera());
        RealisticWeather.render(renderer.mainRenderTarget(), renderer.mainCamera());
        Snow.INSTANCE.renderFlakes(renderer.mainRenderTarget(), renderer.mainCamera());
        MaceSmash.INSTANCE.render(renderer.mainRenderTarget(), renderer.mainCamera());
        KillEffect.INSTANCE.render(renderer.mainRenderTarget(), renderer.mainCamera());
        Bloom.render(renderer.mainRenderTarget());
        MotionBlur.render(renderer.mainRenderTarget(), renderer.mainCamera());
    }
}
