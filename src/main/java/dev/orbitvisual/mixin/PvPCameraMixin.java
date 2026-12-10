package dev.orbitvisual.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.orbitvisual.module.PvPTweaksModule;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import static dev.orbitvisual.module.PvPTweaksModule.Option.HURT_CAMERA;
import static dev.orbitvisual.module.PvPTweaksModule.Option.PORTAL;

@Mixin(GameRenderer.class)
abstract class PvPCameraMixin {
    @ModifyExpressionValue(method = "bobHurt", at = @At(value = "FIELD",
            target = "Lnet/minecraft/client/renderer/state/level/CameraEntityRenderState;hurtTime:F"))
    private float orbitvisual$damageTilt(float hurtTime) {
        // Vanilla applies its death roll first, then skips the damage impulse for negative hurtTime.
        return PvPTweaksModule.suppresses(HURT_CAMERA) ? -1f : hurtTime;
    }

    @ModifyExpressionValue(method = "renderLevel", at = @At(value = "FIELD",
            target = "Lnet/minecraft/client/renderer/state/level/PlayerRenderState;portalEffectIntensity:F"))
    private float orbitvisual$portalDistortion(float intensity) {
        return PvPTweaksModule.suppresses(PORTAL) ? 0f : intensity;
    }
}
