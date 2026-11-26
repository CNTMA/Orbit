package com.orbitdlc.client.mixin.combat;

import com.orbitdlc.client.module.visual.KillEffect;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import net.minecraft.network.protocol.game.ClientboundEntityEventPacket;
import net.minecraft.world.entity.EntityEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
abstract class KillEffectEventsMixin {
    @Inject(method = "handleDamageEvent", at = @At("TAIL"))
    private void orbitdlc$trackKillCredit(ClientboundDamageEventPacket packet, CallbackInfo callback) {
        KillEffect.INSTANCE.observeDamage(packet);
    }

    @Inject(method = "handleEntityEvent", at = @At("TAIL"))
    private void orbitdlc$trackDeath(ClientboundEntityEventPacket packet, CallbackInfo callback) {
        if (packet.getEventId() != EntityEvent.DEATH) return;
        var level = ((ClientPacketListener) (Object) this).getLevel();
        if (level != null && packet.getEntity(level) instanceof LivingEntity victim) {
            KillEffect.INSTANCE.observeDeath(victim);
        }
    }
}