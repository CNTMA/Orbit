package com.orbitdlc.client.mixin;

import com.orbitdlc.client.module.util.Look;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public class EntityViewMixin {

    @Inject(method = "getViewYRot", at = @At("RETURN"), cancellable = true, require = 0)
    private void orbitdlc$getViewYRot(float partialTick, CallbackInfoReturnable<Float> cir) {
        // ThirdPerson is camera-only now (see CameraViewMixin): the entity view stays on the body
        // so the player model and the held item are not rotated with the camera.
        if ((Object) this == Minecraft.getInstance().player && Look.isActive()) {
            cir.setReturnValue(Look.yaw());
        }
    }

    @Inject(method = "getViewXRot", at = @At("RETURN"), cancellable = true, require = 0)
    private void orbitdlc$getViewXRot(float partialTick, CallbackInfoReturnable<Float> cir) {
        if ((Object) this == Minecraft.getInstance().player && Look.isActive()) {
            cir.setReturnValue(Look.pitch());
        }
    }
}
