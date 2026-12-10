package dev.orbitvisual.mixin;

import dev.orbitvisual.hmi.HmiSwing;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.component.SwingAnimation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
abstract class HmiPlayerSwingMixin implements HmiSwing.Access {
    @Unique private HmiSwing orbitvisual$timelines;

    @Override public HmiSwing orbitvisual$hmiSwing(boolean create) {
        if (create && orbitvisual$timelines == null) orbitvisual$timelines = new HmiSwing();
        return orbitvisual$timelines;
    }

    @Inject(method = "baseTick", at = @At("HEAD"))
    private void orbitvisual$advanceHands(CallbackInfo ci) {
        if ((Object) this instanceof LocalPlayer player && orbitvisual$timelines != null) {
            if (HmiSwing.enabled()) orbitvisual$timelines.tick(player);
            else orbitvisual$timelines = null;
        }
    }

    @Inject(method = "swing", at = @At("HEAD"))
    private void orbitvisual$startHand(InteractionHand hand, SwingAnimation animation, boolean broadcast,
                                      CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof LocalPlayer player && HmiSwing.enabled()) {
            orbitvisual$hmiSwing(true).onSwing(player, hand);
        }
    }
}
