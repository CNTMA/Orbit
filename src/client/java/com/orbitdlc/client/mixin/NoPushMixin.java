package com.orbitdlc.client.mixin;

import com.orbitdlc.client.module.movement.NoPush;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public abstract class NoPushMixin {

    @Inject(method = "handleSetEntityMotion", at = @At("HEAD"))
    private void orbit$noPushBegin(ClientboundSetEntityMotionPacket packet, CallbackInfo ci) {
        NoPush.INSTANCE.begin(packet);
    }

    @Inject(method = "handleSetEntityMotion", at = @At("TAIL"))
    private void orbit$noPushEnd(ClientboundSetEntityMotionPacket packet, CallbackInfo ci) {
        NoPush.INSTANCE.end();
    }
}
