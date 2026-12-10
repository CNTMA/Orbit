package com.orbitdlc.client.mixin;

import com.orbitdlc.client.module.util.Look;
import com.orbitdlc.client.module.visual.ThirdPerson;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Camera-only free look for the ThirdPerson module.
 *
 * <p>The camera used to get its angles from {@code Entity#getViewYRot/getViewXRot}, which we
 * overrode globally. That works for the silent aura (first person: the hand renderer reads the
 * same angles and stays in sync), but in third person the player model render state still uses
 * the body angles - so the model kept rotating with the free camera and the held item ended up
 * drawn right in the camera (the "teleporting sword").
 *
 * <p>Here the free angles are applied only inside {@code Camera#alignWithEntity}, so the camera
 * orbits while the model/hands stay on the body rotation.
 */
@Mixin(Camera.class)
abstract class CameraViewMixin {

    @Redirect(method = "alignWithEntity",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getViewYRot(F)F"))
    private float orbitdlc$cameraYRot(Entity entity, float partialTick) {
        if (entity == Minecraft.getInstance().player && ThirdPerson.INSTANCE.isEnabled()) {
            return ThirdPerson.INSTANCE.freeYaw;
        }
        return Look.isActive() ? Look.yaw() : entity.getViewYRot(partialTick);
    }

    @Redirect(method = "alignWithEntity",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getViewXRot(F)F"))
    private float orbitdlc$cameraXRot(Entity entity, float partialTick) {
        if (entity == Minecraft.getInstance().player && ThirdPerson.INSTANCE.isEnabled()) {
            return ThirdPerson.INSTANCE.freePitch;
        }
        return Look.isActive() ? Look.pitch() : entity.getViewXRot(partialTick);
    }
}
