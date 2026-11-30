package com.orbitdlc.client.mixin.player;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.orbitdlc.client.module.movement.Sprint;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LocalPlayer.class)
abstract class SprintMixin {
    @ModifyExpressionValue(method = "aiStep", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Input;sprint()Z"))
    private boolean orbitdlc$autoSprint(boolean held) {
        var player = (LocalPlayer) (Object) this;
        return held || Sprint.INSTANCE.isEnabled() && Minecraft.getInstance().gui.screen() == null
                && !player.isShiftKeyDown();
    }
}