package com.orbitdlc.client.mixin;

import com.orbitdlc.client.module.visual.ThirdPerson;
import com.orbitdlc.client.module.util.Look;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
public class EntityTurnMixin {

    @Inject(method = "turn", at = @At("HEAD"), cancellable = true)
    private void orbitdlc$onTurn(double yaw, double pitch, CallbackInfo ci) {
        if ((Object) this != Minecraft.getInstance().player) {
            return;
        }
        if (ThirdPerson.INSTANCE.isEnabled()) {
            // В Entity.turn() дельта умножается на 0.15
            ThirdPerson.INSTANCE.addMouseLook((float)(yaw * 0.15), (float)(pitch * 0.15));
            ci.cancel(); // Отменяем поворот тела
            return;
        }
        // Silent rotations: the mouse moves the free camera, the body is turned by the aura.
        if (Look.isActive()) {
            Look.addMouse((float) (yaw * 0.15), (float) (pitch * 0.15));
            ci.cancel();
        }
    }
}
