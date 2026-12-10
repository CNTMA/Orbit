package dev.orbitvisual.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.orbitvisual.OrbitVisual;
import net.minecraft.core.component.DataComponents;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.joml.Vector3f;

@Mixin(FirstPersonHandsAndItemsRenderer.class)
abstract class ViewmodelMixin {
    @Unique private final Vector3f orbitvisual$mapDelta = new Vector3f();

    @WrapMethod(method = "submitArmWithItem")
    private void orbitvisual$positionHand(PlayerRenderState player, FirstPersonHandsAndItemsRenderState hands,
            float partial, float pitch, InteractionHand hand, float swing, ItemStack stack, float equip,
            PoseStack pose, SubmitNodeCollector output, int light, Operation<Void> original) {
        var module = OrbitVisual.viewmodel();
        if (module == null || !module.enabled() || player.avatarRenderState == null) {
            original.call(player, hands, partial, pitch, hand, swing, stack, equip, pose, output, light);
            return;
        }
        HumanoidArm arm = player.avatarRenderState.mainArm;
        pose.pushPose();
        try {
            var handBasis = pose.last().pose();
            if (hand == InteractionHand.MAIN_HAND && stack.has(DataComponents.MAP_ID)) {
                module.mapArmDifference(handBasis, arm, orbitvisual$mapDelta);
            }
            module.translate(handBasis, hand == InteractionHand.MAIN_HAND ? arm : arm.getOpposite());
            original.call(player, hands, partial, pitch, hand, swing, stack, equip, pose, output, light);
        } finally {
            pose.popPose();
        }
    }

    // Vanilla submits a two-handed map and both arms together from the main-hand call.
    @WrapMethod(method = "renderMapHand")
    private void orbitvisual$otherMapHand(PoseStack pose, SubmitNodeCollector output, int light, HumanoidArm arm,
            PlayerRenderState player, Operation<Void> original) {
        var module = OrbitVisual.viewmodel();
        HumanoidArm main = player.avatarRenderState.mainArm;
        if (module == null || !module.enabled() || arm == main) {
            original.call(pose, output, light, arm, player);
            return;
        }
        pose.pushPose();
        try {
            // The map has added its own scale and rotations; the saved delta is already in its parent's axes.
            pose.last().pose().translateLocal(orbitvisual$mapDelta);
            original.call(pose, output, light, arm, player);
        } finally {
            pose.popPose();
        }
    }
}
