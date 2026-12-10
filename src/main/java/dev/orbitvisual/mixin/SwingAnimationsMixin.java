package dev.orbitvisual.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.orbitvisual.OrbitVisual;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(FirstPersonHandsAndItemsRenderer.class)
abstract class SwingAnimationsMixin {
    // Only the ordinary held-item branch. Maps, active use and auto-spin have their own transforms.
    @WrapOperation(method = "submitArmWithItem", at = @At(value = "INVOKE", ordinal = 4,
            target = "Lnet/minecraft/client/renderer/FirstPersonHandsAndItemsRenderer;applyItemArmTransform(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/world/entity/HumanoidArm;F)V"))
    private void orbitvisual$swingGrip(FirstPersonHandsAndItemsRenderer renderer, PoseStack pose, HumanoidArm arm,
            float equip, Operation<Void> original, @Local(argsOnly = true) PlayerRenderState player,
            @Local(argsOnly = true) InteractionHand hand, @Local(argsOnly = true) ItemStack item,
            @Local(argsOnly = true, ordinal = 2) float swing) {
        var module = OrbitVisual.swingAnimations();
        if (module != null && module.applies(player, hand, item)) module.positionItem(pose, arm, swing, equip);
        else original.call(renderer, pose, arm, equip);
    }

    @WrapOperation(method = "submitArmWithItem", at = @At(value = "INVOKE", ordinal = 2,
            target = "Lnet/minecraft/client/renderer/FirstPersonHandsAndItemsRenderer;swingArm(FLcom/mojang/blaze3d/vertex/PoseStack;ILnet/minecraft/world/entity/HumanoidArm;)V"))
    private void orbitvisual$replaceSwing(FirstPersonHandsAndItemsRenderer renderer, float swing, PoseStack pose,
            int side, HumanoidArm arm, Operation<Void> original, @Local(argsOnly = true) InteractionHand hand) {
        var module = OrbitVisual.swingAnimations();
        if (hand != InteractionHand.MAIN_HAND || module == null || !module.enabled()) original.call(renderer, swing, pose, side, arm);
    }

    @WrapOperation(method = "submitArmWithItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/FirstPersonHandsAndItemsRenderer;renderPlayerArm(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;IFFLnet/minecraft/world/entity/HumanoidArm;Lnet/minecraft/client/renderer/state/level/PlayerRenderState;)V"))
    private void orbitvisual$emptyHandSwing(FirstPersonHandsAndItemsRenderer renderer, PoseStack pose, SubmitNodeCollector output,
            int light, float equip, float swing, HumanoidArm arm, PlayerRenderState player, Operation<Void> original) {
        var module = OrbitVisual.swingAnimations();
        if (module != null && module.applies(player, InteractionHand.MAIN_HAND, ItemStack.EMPTY)) {
            module.swingHand(pose, arm, swing);
            swing = 0;
        }
        original.call(renderer, pose, output, light, equip, swing, arm, player);
    }
}
