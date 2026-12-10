package dev.orbitvisual.mixin;

import net.minecraft.client.player.FirstPersonHandsAndItems;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FirstPersonHandsAndItems.class)
abstract class InstantEquipMixin {
    @Shadow private ItemStack mainHandItem;
    @Shadow private ItemStack offHandItem;

    @Inject(method = "extractRenderState", at = @At("HEAD"))
    private void orbitvisual$showCurrentItems(LocalPlayer player, float partial, FirstPersonHandsAndItemsRenderState state, CallbackInfo ci) {
        // Resolve the new item's model and use pose together on the first frame after a swap.
        mainHandItem = player.getMainHandItem();
        offHandItem = player.getOffhandItem();
    }

    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void orbitvisual$removeEquipDip(LocalPlayer player, float partial, FirstPersonHandsAndItemsRenderState state, CallbackInfo ci) {
        if (!player.isHandsBusy()) {
            state.mainHandSwapScale = 0;
            state.offHandSwapScale = 0;
        }
    }
}
