package com.orbitdlc.client.mixin.combat;

import com.orbitdlc.client.module.visual.MaceSmash;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
abstract class MaceSmashMixin {
    @Inject(method = "handleDamageEvent", at = @At("TAIL"))
    private void orbitdlc$confirmedMaceHit(ClientboundDamageEventPacket packet, CallbackInfo callback) {
        MaceSmash.INSTANCE.confirm(packet);
    }
}