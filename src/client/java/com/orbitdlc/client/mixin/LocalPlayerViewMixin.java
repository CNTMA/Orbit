package com.orbitdlc.client.mixin;

import com.orbitdlc.client.module.util.Look;
import com.orbitdlc.client.module.visual.ThirdPerson;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 26.3's {@code LocalPlayer} overrides {@link net.minecraft.world.entity.Entity#getViewYRot(float)}
 * and returns the body rotation, so the same injection on {@code Entity} never fires for the local
 * player. The camera reads the view angles through this override
 * ({@code Camera.alignWithEntity -> Entity.getViewYRot/getViewXRot}), which is why the silent
 * rotation only decoupled pitch before and the yaw stayed glued to the body - and why the movement
 * correction rotated the WASD input while the camera still showed the body direction.
 */
@Mixin(LocalPlayer.class)
abstract class LocalPlayerViewMixin {

    @Inject(method = "getViewYRot", at = @At("RETURN"), cancellable = true)
    private void orbitdlc$viewYRot(float partialTick, CallbackInfoReturnable<Float> cir) {
        if ((Object) this != Minecraft.getInstance().player) {
            return;
        }
        // ThirdPerson keeps the entity view on the body (its free look is camera-only, see
        // CameraViewMixin); otherwise the player model rotates with the camera and the held item
        // is rendered right in front of it.
        if (Look.isActive()) {
            cir.setReturnValue(Look.yaw());
        }
    }
}
