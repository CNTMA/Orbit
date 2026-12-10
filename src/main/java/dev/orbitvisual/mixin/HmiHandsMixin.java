package dev.orbitvisual.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.orbitvisual.hmi.HmiHands;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FirstPersonHandsAndItemsRenderer.class)
abstract class HmiHandsMixin implements HmiHands.VanillaParts {
    @Shadow protected abstract void renderPlayerArm(PoseStack pose, SubmitNodeCollector output, int light, float equip,
                                                   float swing, HumanoidArm arm, PlayerRenderState player);
    @Shadow protected abstract void renderMap(PoseStack pose, SubmitNodeCollector output, int light, ItemStack stack,
                                             boolean main, FirstPersonHandsAndItemsRenderState hands);

    @Override public void arm(PoseStack pose, SubmitNodeCollector output, int light, HumanoidArm arm, PlayerRenderState player) {
        renderPlayerArm(pose, output, light, 0, 0, arm, player);
    }

    @Override public void map(PoseStack pose, SubmitNodeCollector output, int light, ItemStack stack, boolean main,
                              FirstPersonHandsAndItemsRenderState hands) {
        renderMap(pose, output, light, stack, main, hands);
    }

    @Inject(method = "submitHandsWithItems", at = @At("HEAD"))
    private void orbitvisual$hmiFrame(CallbackInfo ci) {
        HmiHands.beginFrame();
    }

    @Inject(method = "submitArmWithItem", at = @At("HEAD"), cancellable = true)
    private void orbitvisual$hmiHand(PlayerRenderState player, FirstPersonHandsAndItemsRenderState hands,
                                     float partialTick, float pitch, InteractionHand hand, float swing,
                                     ItemStack stack, float equip, PoseStack pose, SubmitNodeCollector output,
                                     int light, CallbackInfo ci) {
        if (HmiHands.render(this, player, hands, partialTick, hand, stack, equip, pose, output, light)) ci.cancel();
    }
}
