package dev.orbitvisual.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.orbitvisual.OrbitVisual;
import dev.orbitvisual.hmi.HmiHands;
import dev.orbitvisual.hmi.HmiLua;
import dev.orbitvisual.hmi.HmiModels;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ItemModelResolver.class)
abstract class HmiModelResolverMixin {
    @WrapOperation(method = "appendItemLayers", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/client/renderer/item/ItemModel;update(Lnet/minecraft/client/renderer/item/ItemStackRenderState;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/client/renderer/item/ItemModelResolver;Lnet/minecraft/world/item/ItemDisplayContext;Lnet/minecraft/client/multiplayer/ClientLevel;Lnet/minecraft/world/entity/ItemOwner;I)V"))
    private void orbitvisual$heldModel(ItemModel vanilla, ItemStackRenderState state, ItemStack stack, ItemModelResolver resolver,
                                      ItemDisplayContext display, ClientLevel level, ItemOwner owner, int seed, Operation<Void> original) {
        var frame = HmiHands.currentFrame();
        if (frame == null || !display.firstPerson() || !OrbitVisual.holdMyItems().models()) {
            original.call(vanilla, state, stack, resolver, display, level, owner, seed);
            return;
        }
        var pose = HmiLua.modelPose(frame);
        var previous = HmiModels.enter(pose);
        try {
            original.call(HmiModels.heldModel(stack, vanilla), state, stack, resolver, display, level, owner, seed);
        } finally {
            HmiModels.restore(previous);
        }
    }
}
