package com.orbitdlc.client.mixin;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import com.orbitdlc.client.module.movement.Freecam;

/** While Freecam is active the player cannot attack, break/place blocks, use items or interact. */
@Mixin(Minecraft.class)
public abstract class MinecraftFreecamMixin {

    /** Left click: attack an entity / start breaking a block (returns boolean). */
    @Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
    private void orbit$freecamAttack(CallbackInfoReturnable<Boolean> cir) {
        if (Freecam.INSTANCE.isActive()) {
            cir.setReturnValue(false);
        }
    }

    /** Holding left click: continue breaking a block. */
    @Inject(method = "continueAttack", at = @At("HEAD"), cancellable = true)
    private void orbit$freecamContinueAttack(boolean leftClick, CallbackInfo ci) {
        if (Freecam.INSTANCE.isActive()) {
            ci.cancel();
        }
    }

    /** Right click: use item, place block, interact with entity or block. */
    @Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
    private void orbit$freecamUse(CallbackInfo ci) {
        if (Freecam.INSTANCE.isActive()) {
            ci.cancel();
        }
    }

    /** Middle click: pick block / entity. */
    @Inject(method = "pickBlock", at = @At("HEAD"), cancellable = true)
    private void orbit$freecamPick(CallbackInfo ci) {
        if (Freecam.INSTANCE.isActive()) {
            ci.cancel();
        }
    }
}
