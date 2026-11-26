package com.orbitdlc.client.mixin.cosmetics;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.orbitdlc.client.cosmetics.SwordCosmetics;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ItemModelResolver.class)
abstract class SwordCosmeticsMixin {
    @WrapOperation(method = "appendItemLayers", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/item/ItemModelResolver;getItemModel(Lnet/minecraft/resources/Identifier;)Lnet/minecraft/client/renderer/item/ItemModel;"))
    private ItemModel orbitdlc$replaceHeldSword(ItemModelResolver resolver, Identifier modelId,
                                                Operation<ItemModel> original,
                                                @Local(argsOnly = true) ItemStack stack,
                                                @Local(argsOnly = true) ItemDisplayContext context,
                                                @Local(argsOnly = true) ItemOwner owner) {
        if (owner == null || owner != Minecraft.getInstance().player) return original.call(resolver, modelId);
        boolean held = switch (context) {
            case FIRST_PERSON_LEFT_HAND, FIRST_PERSON_RIGHT_HAND, THIRD_PERSON_LEFT_HAND, THIRD_PERSON_RIGHT_HAND -> true;
            default -> false;
        };
        var replacement = held ? SwordCosmetics.replacement(stack) : null;
        return original.call(resolver, replacement == null ? modelId : replacement);
    }
}