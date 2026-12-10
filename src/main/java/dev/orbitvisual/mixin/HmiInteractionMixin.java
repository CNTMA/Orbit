package dev.orbitvisual.mixin;

import dev.orbitvisual.hmi.HmiSwing;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(Minecraft.class)
abstract class HmiInteractionMixin {
    @Unique private static final String SWING = "Lnet/minecraft/client/player/LocalPlayer;swing(Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/item/component/SwingAnimation;Z)Z";

    @ModifyArg(method = "startAttack", at = @At(value = "INVOKE", target = SWING), index = 0)
    private InteractionHand orbitvisual$attack(InteractionHand hand) {
        HmiSwing.onAction(Minecraft.getInstance().player, hand, false);
        return hand;
    }

    @ModifyArg(method = "startUseItem", at = @At(value = "INVOKE", target = SWING), index = 0)
    private InteractionHand orbitvisual$use(InteractionHand hand) {
        HmiSwing.onAction(Minecraft.getInstance().player, hand, true);
        return hand;
    }
}
