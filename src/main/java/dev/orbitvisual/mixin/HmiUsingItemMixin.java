package dev.orbitvisual.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.orbitvisual.hmi.HmiHands;
import dev.orbitvisual.hmi.HmiLua;
import net.minecraft.client.renderer.item.properties.conditional.IsUsingItem;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(IsUsingItem.class)
abstract class HmiUsingItemMixin {
    @ModifyReturnValue(method = "get", at = @At("RETURN"))
    private boolean orbitvisual$hmiUsing(boolean vanilla, ItemStack stack) {
        var frame = HmiHands.currentFrame();
        return frame != null && frame.player().getUseItem() == stack
                ? HmiLua.flag("usingItem", stack, vanilla) : vanilla;
    }
}
