package com.orbitdlc.client.mixin.cosmetics;

import com.mojang.blaze3d.vertex.PoseStack;
import com.orbitdlc.client.cosmetics.CSKnives;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FirstPersonHandsAndItemsRenderer.class)
abstract class CSKnivesHandsMixin {
    @Inject(method = "submitArmWithItem", at = @At("HEAD"), cancellable = true)
    private void orbitdlc$submitKnife(PlayerRenderState player, FirstPersonHandsAndItemsRenderState state,
                                     float partialTick, float pitch, InteractionHand hand, float swing,
                                     ItemStack stack, float equip, PoseStack pose, SubmitNodeCollector collector,
                                     int light, CallbackInfo callback) {
        if (CSKnives.submitFirstPerson(player, state, hand, stack, pose, collector, light, equip)) callback.cancel();
    }
}
