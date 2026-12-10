package com.orbitdlc.client.mixin.player;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.orbitdlc.client.module.movement.Speed;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Routes the player's own movement speed value through {@link Speed}. {@code Player#getSpeed()}
 * returns the MOVEMENT_SPEED attribute and is what vanilla ground movement
 * ({@code LivingEntity#getFrictionInfluencedSpeed}) multiplies its input by, so scaling it gives
 * a smooth, vanilla-shaped speed increase without touching position packets directly.
 */
@Mixin(Player.class)
abstract class SpeedMixin {
    @ModifyReturnValue(method = "getSpeed", at = @At("RETURN"))
    private float orbitdlc$speed(float speed) {
        return Speed.INSTANCE.applySpeed((Player) (Object) this, speed);
    }
}
