package com.orbitdlc.client.mixin.server;

import com.orbitdlc.client.module.utility.reallyworld.RWHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.EntityEvent;
import net.minecraft.world.entity.projectile.FishingHook;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FishingHook.class)
abstract class RWHelperFishingMixin {
    @Inject(method = "handleEntityEvent", at = @At("HEAD"), cancellable = true)
    private void orbitdlc$preventSpawnPull(byte event, CallbackInfo callback) {
        var hook = (FishingHook) (Object) this;
        if (event != EntityEvent.FISHING_ROD_REEL_IN || !hook.level().isClientSide()) return;
        var client = Minecraft.getInstance();
        if (client.player != null && hook.getHookedIn() == client.player && RWHelper.blocksFishingPull(client)) {
            callback.cancel();
        }
    }
}
