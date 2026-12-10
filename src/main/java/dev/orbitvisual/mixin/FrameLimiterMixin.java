package dev.orbitvisual.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import sky.core.Optimization;

@Mixin(Minecraft.class)
abstract class FrameLimiterMixin {
    @Unique private GpuTextureView orbitvisual$lastDrawnColor;

    @Inject(method = "renderFrame", at = @At("HEAD"), cancellable = true)
    private void orbitvisual$chooseFrame(boolean ticking, CallbackInfo ci, @Share("draw") LocalBooleanRef draw) {
        boolean accepted = Optimization.shouldRenderFrame();
        draw.set(accepted);
        if (!accepted) {
            var renderer = ((Minecraft) (Object) this).gameRenderer;
            // A new or externally resized target has no previous picture to present.
            if (orbitvisual$lastDrawnColor == null || orbitvisual$lastDrawnColor != renderer.mainRenderTarget().getColorTextureView())
                ci.cancel();
        }
    }

    @WrapWithCondition(method = "renderFrame", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/GameRenderer;extract(Lnet/minecraft/client/DeltaTracker;Z)V"))
    private boolean orbitvisual$extractAcceptedFrame(GameRenderer renderer, DeltaTracker delta, boolean ticking,
                                                     @Share("draw") LocalBooleanRef draw) {
        return draw.get();
    }

    @WrapOperation(method = "renderFrame", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/GameRenderer;render()V"))
    private void orbitvisual$drawAcceptedFrame(GameRenderer renderer, Operation<Void> original,
                                              @Share("draw") LocalBooleanRef draw) {
        if (draw.get()) {
            original.call(renderer);
            orbitvisual$lastDrawnColor = renderer.mainRenderTarget().getColorTextureView();
        }
        // Minecraft blits this persistent color texture, presents, cleans up and runs its native FPS limiter.
    }
}
