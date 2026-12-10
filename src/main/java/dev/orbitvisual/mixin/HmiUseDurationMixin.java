package dev.orbitvisual.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.orbitvisual.hmi.HmiHands;
import dev.orbitvisual.hmi.HmiLua;
import net.minecraft.client.renderer.item.properties.numeric.UseDuration;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(UseDuration.class)
abstract class HmiUseDurationMixin {
    @ModifyReturnValue(method = "get", at = @At("RETURN"))
    private float orbitvisual$hmiDuration(float vanilla, ItemStack stack) {
        var frame = HmiHands.currentFrame();
        return frame != null && frame.player().getUseItem() == stack
                ? HmiLua.decimal("useDuration", stack, vanilla) : vanilla;
    }
}
