package com.orbitdlc.client.mixin.server;

import com.orbitdlc.client.module.utility.reallyworld.RWHelper;
import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.network.protocol.Packet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientCommonPacketListenerImpl.class)
abstract class RWHelperInventoryMixin {
    @Inject(method = "send", at = @At("HEAD"))
    private void orbitdlc$trackInventory(Packet<?> packet, CallbackInfo callback) {
        RWHelper.trackInventoryPacket(packet);
    }
}
