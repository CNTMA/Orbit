package dev.orbitvisual.mixin;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.orbitvisual.gui.ClickGui;
import dev.orbitvisual.gui.FrozenClickGui;
import dev.orbitvisual.gui.GlassBackdrop;
import dev.orbitvisual.gui.HudOverlay;
import dev.orbitvisual.hmi.HmiHands;
import dev.orbitvisual.module.AmbienceView;
import dev.orbitvisual.module.BeautifulRenderer;
import dev.orbitvisual.module.RainRenderer;
import dev.orbitvisual.module.ShaderHandsRenderer;
import dev.orbitvisual.module.ShaderSkyRenderer;
import dev.orbitvisual.module.SnowRenderer;
import dev.orbitvisual.module.TargetHudRenderer;
import dev.orbitvisual.module.HitboxesRenderer;
import dev.orbitvisual.module.NameTagsRenderer;
import dev.orbitvisual.module.TrailsRenderer;
import dev.orbitvisual.module.CubesRenderer;
import dev.orbitvisual.module.KillEffectRenderer;
import dev.orbitvisual.module.TotemEffectRenderer;
import dev.orbitvisual.module.VolumetricFog;
import dev.orbitvisual.module.WetWorldRenderer;
import dev.orbitvisual.module.WorldParticlesRenderer;
import dev.orbitvisual.module.FTHelperRenderer;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.GameRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.joml.Matrix4f;

@Mixin(GameRenderer.class)
abstract class GameRendererMixin {
    @Shadow @Final private Minecraft minecraft;
    @Shadow @Final private RenderTarget mainRenderTarget;
    @Shadow @Final private GameRenderState gameRenderState;

    @WrapMethod(method = "tick")
    private void orbitvisual$sampleVisualAttributes(Operation<Void> original) {
        AmbienceView.render(minecraft.level, original::call);
    }

    @WrapMethod(method = "extract")
    private void orbitvisual$extractAmbience(DeltaTracker tracker, boolean renderLevel, Operation<Void> original) {
        AmbienceView.render(minecraft.level, () -> original.call(tracker, renderLevel));
    }

    @Inject(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;render3dHud(Lnet/minecraft/client/renderer/state/level/CameraRenderState;Lnet/minecraft/client/renderer/state/level/PlayerRenderState;Lnet/minecraft/client/renderer/state/OptionsRenderState;Z)V"))
    private void orbitvisual$renderVolumetricFog(CallbackInfo ci) {
        if (minecraft.level != null) {
            VolumetricFog.render(mainRenderTarget, gameRenderState.levelRenderState, minecraft.level.getSeaLevel());
            BeautifulRenderer.render(mainRenderTarget, gameRenderState.levelRenderState, minecraft.level);
            HitboxesRenderer.render(mainRenderTarget, gameRenderState.levelRenderState);
            TargetHudRenderer.render(mainRenderTarget, gameRenderState.levelRenderState);
            TrailsRenderer.render(mainRenderTarget, gameRenderState.levelRenderState);
            CubesRenderer.render(mainRenderTarget, gameRenderState.levelRenderState);
            KillEffectRenderer.render(mainRenderTarget, gameRenderState.levelRenderState);
            TotemEffectRenderer.render(mainRenderTarget, gameRenderState.levelRenderState);
            FTHelperRenderer.render(mainRenderTarget, gameRenderState.levelRenderState);
            RainRenderer.render(mainRenderTarget, gameRenderState.levelRenderState, minecraft.level);
            SnowRenderer.render(mainRenderTarget, gameRenderState.levelRenderState, minecraft.level);
            WorldParticlesRenderer.render(mainRenderTarget, gameRenderState.levelRenderState);
            FrozenClickGui.draw(mainRenderTarget, gameRenderState.levelRenderState.cameraRenderState);
            NameTagsRenderer.render(mainRenderTarget, gameRenderState.levelRenderState.cameraRenderState);
        }
    }

    @ModifyArg(method = "renderLevel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/ProjectionMatrixBuffer;getBuffer(Lorg/joml/Matrix4f;)Lcom/mojang/renderpearl/api/buffers/GpuBufferSlice;"), index = 0)
    private Matrix4f orbitvisual$rememberMenuView(Matrix4f projection) {
        if (minecraft.gui.screen() instanceof ClickGui) {
            FrozenClickGui.rememberCamera(minecraft.level, gameRenderState.levelRenderState.cameraRenderState, projection);
        }
        return projection;
    }

    @WrapMethod(method = "renderLevel")
    private void orbitvisual$prepareWorldMaterials(Operation<Void> original) {
        var world = gameRenderState.levelRenderState;
        var fog = ShaderSkyRenderer.active(world) ? world.cameraRenderState.fogData : null;
        var vanilla = fog == null ? null : fog.color;
        try {
            if (fog != null) fog.color = ShaderSkyRenderer.prepareHorizon(world, vanilla);
            WetWorldRenderer.beginFrame(world);
            NameTagsRenderer.beginWorld();
            original.call();
        } finally {
            NameTagsRenderer.endWorld();
            WetWorldRenderer.endFrame();
            if (fog != null) fog.color = vanilla;
        }
    }

    @ModifyArg(method = "renderLevel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/LevelRenderer;render(Lcom/mojang/blaze3d/resource/GraphicsResourceAllocator;ZLnet/minecraft/client/renderer/state/level/CameraRenderState;Lcom/mojang/renderpearl/api/buffers/GpuBufferSlice;Lorg/joml/Vector4f;ZZ)V"), index = 5)
    private boolean orbitvisual$renderSkyInBossFog(boolean renderSky) {
        // Vanilla also initializes its sky renderer in this pass. On world entry its extracted skybox can still be NONE.
        return renderSky || ShaderSkyRenderer.requestsSkyPass(gameRenderState.levelRenderState);
    }

    @ModifyExpressionValue(method = "renderItemInHand", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/pipeline/RenderTarget;getColorTextureView()Lcom/mojang/renderpearl/api/textures/GpuTextureView;"))
    private GpuTextureView orbitvisual$isolateHands(GpuTextureView original) {
        return ShaderHandsRenderer.handAttachment(mainRenderTarget, original);
    }

    @Inject(method = "renderItemInHand", at = @At("RETURN"))
    private void orbitvisual$compositeHands(CameraRenderState camera, PlayerRenderState player,
                                             GpuTextureView depth, CallbackInfo ci) {
        ShaderHandsRenderer.composite(mainRenderTarget, camera);
    }

    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/render/GuiRenderer;render()V"))
    private void orbitvisual$captureWorld(CallbackInfo ci) {
        if (minecraft.gui.screen() instanceof ClickGui || HudOverlay.needsBackdrop(minecraft)) GlassBackdrop.capture(mainRenderTarget);
    }

    @Inject(method = "close", at = @At("HEAD"))
    private void orbitvisual$closeBackdrop(CallbackInfo ci) {
        GlassBackdrop.close();
    }

    @Inject(method = {"setLevel", "close"}, at = @At("HEAD"))
    private void orbitvisual$releaseHandTargets(CallbackInfo ci) {
        HmiHands.reset();
        ShaderHandsRenderer.close();
        ShaderSkyRenderer.close();
        BeautifulRenderer.close();
        FrozenClickGui.clear();
    }
}
