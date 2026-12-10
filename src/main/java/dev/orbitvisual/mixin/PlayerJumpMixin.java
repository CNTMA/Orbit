package dev.orbitvisual.mixin;

import dev.orbitvisual.OrbitVisual;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
abstract class PlayerJumpMixin {
    @Inject(method = "jumpFromGround", at = @At("TAIL"))
    private void orbitvisual$startGroundWave(CallbackInfo ci) {
        if ((Object) this instanceof LocalPlayer player && OrbitVisual.jumCircles() != null) {
            OrbitVisual.jumCircles().onJump(player);
        }
    }
}
