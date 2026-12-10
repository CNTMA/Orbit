package dev.orbitvisual.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import dev.orbitvisual.gui.HudOverlay;
import dev.orbitvisual.OrbitVisual;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import net.minecraft.network.protocol.game.ClientboundEntityEventPacket;
import net.minecraft.world.entity.EntityEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.network.protocol.game.ClientboundEntityPositionSyncPacket;
import net.minecraft.network.protocol.game.ClientboundMoveEntityPacket;
import net.minecraft.network.protocol.game.ClientboundSwingAnimationPacket;
import net.minecraft.network.protocol.game.ClientboundTeleportEntityPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.item.SwingAnimationType;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
abstract class CombatFeedbackMixin {
    @Inject(method = "handleDamageEvent", at = @At("TAIL"))
    private void orbitvisual$targetHit(ClientboundDamageEventPacket packet, CallbackInfo ci) {
        var client = Minecraft.getInstance();
        var effects = OrbitVisual.killEffect();
        if (effects != null && effects.enabled() && client.level != null && client.player != null
                && client.level.getEntity(packet.entityId()) instanceof LivingEntity victim) {
            effects.damage(client, victim, packet.sourceCauseId() == client.player.getId());
        }
        if (client.player != null && client.level != null && packet.sourceCauseId() == client.player.getId()
                && client.level.getEntity(packet.entityId()) instanceof LivingEntity victim) {
            HudOverlay.onTargetHit(client, victim);
        }
        var radar = OrbitVisual.cheaterRadar();
        if (radar.enabled() && client.level != null && packet.sourceCauseId() == packet.sourceDirectId()
                && (packet.sourceType().is(DamageTypes.PLAYER_ATTACK) || packet.sourceType().is(DamageTypes.MACE_SMASH))) {
            radar.damage(client.level.getEntity(packet.sourceCauseId()), client.level.getEntity(packet.entityId()));
        }
    }

    @Inject(method = "handleEntityEvent", at = @At("TAIL"))
    private void orbitvisual$combatEffect(ClientboundEntityEventPacket packet, CallbackInfo ci) {
        byte event = packet.getEventId();
        if (event != EntityEvent.PROTECTED_FROM_DEATH && event != EntityEvent.DEATH) return;
        var client = Minecraft.getInstance();
        if (client.level == null || !(packet.getEntity(client.level) instanceof LivingEntity victim)) return;
        var kills = OrbitVisual.killEffect();
        if (event == EntityEvent.PROTECTED_FROM_DEATH) {
            if (kills != null && kills.enabled()) kills.damage(client, victim, false);
            var totems = OrbitVisual.totemEffect();
            if (totems != null && totems.enabled()) totems.onTotem(client, victim);
        } else if (kills != null && kills.enabled()) {
            kills.death(client, victim);
        }
    }

    @WrapWithCondition(method = "handleEntityEvent", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/particle/ParticleEngine;createTrackingEmitter(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/core/particles/ParticleOptions;I)V"))
    private boolean orbitvisual$vanillaTotemParticles(ParticleEngine engine, Entity entity, ParticleOptions particles, int lifetime) {
        var module = OrbitVisual.totemEffect();
        return particles != ParticleTypes.TOTEM_OF_UNDYING || !(entity instanceof LivingEntity) || module == null || !module.enabled();
    }

    @WrapWithCondition(method = "handleEntityEvent", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;displayItemActivation(Lnet/minecraft/world/item/ItemStack;)V"))
    private boolean orbitvisual$vanillaTotemOverlay(LocalPlayer player, ItemStack item) {
        var module = OrbitVisual.totemEffect();
        return module == null || !module.enabled();
    }

    @Inject(method = "handleSwingAnimation", at = @At("TAIL"))
    private void orbitvisual$swing(ClientboundSwingAnimationPacket packet, CallbackInfo ci) {
        var radar = OrbitVisual.cheaterRadar();
        var level = Minecraft.getInstance().level;
        if (radar.enabled() && level != null && packet.hand() == InteractionHand.MAIN_HAND && packet.animation().type() != SwingAnimationType.NONE)
            radar.swing(level.getEntity(packet.entityId()));
    }

    @Inject(method = "handleMoveEntity", at = @At("TAIL"))
    private void orbitvisual$rotation(ClientboundMoveEntityPacket packet, CallbackInfo ci) {
        var radar = OrbitVisual.cheaterRadar();
        var level = Minecraft.getInstance().level;
        if (radar.enabled() && level != null && packet.hasRotation()) radar.rotate(packet.getEntity(level), packet.getYRot(), packet.getXRot());
    }

    @Inject(method = "handleEntityPositionSync", at = @At("TAIL"))
    private void orbitvisual$sync(ClientboundEntityPositionSyncPacket packet, CallbackInfo ci) {
        var radar = OrbitVisual.cheaterRadar();
        var level = Minecraft.getInstance().level;
        if (!radar.enabled() || level == null) return;
        var entity = level.getEntity(packet.id());
        if (entity == null) return;
        if (entity.position().distanceToSqr(packet.position().endPosition()) > 16) radar.forget(entity);
        radar.rotate(entity, packet.yRot(), packet.xRot());
    }

    @Inject(method = "handleTeleportEntity", at = @At("TAIL"))
    private void orbitvisual$teleport(ClientboundTeleportEntityPacket packet, CallbackInfo ci) {
        var radar = OrbitVisual.cheaterRadar();
        var level = Minecraft.getInstance().level;
        if (radar.enabled() && level != null) radar.forget(level.getEntity(packet.id()));
    }
}
