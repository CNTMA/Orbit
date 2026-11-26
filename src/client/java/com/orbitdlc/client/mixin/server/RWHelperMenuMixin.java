package com.orbitdlc.client.mixin.server;

import com.orbitdlc.client.module.utility.reallyworld.RWHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
abstract class RWHelperMenuMixin {
    @Inject(method = "handleOpenScreen", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/network/protocol/game/ClientboundOpenScreenPacket;getType()Lnet/minecraft/world/inventory/MenuType;"),
            cancellable = true)
    private void orbitdlc$closeWelcomeMenu(ClientboundOpenScreenPacket packet, CallbackInfo callback) {
        if (RWHelper.closesMenu(Minecraft.getInstance(), packet.getTitle())) {
            ((ClientPacketListener) (Object) this).send(new ServerboundContainerClosePacket(packet.getContainerId()));
            callback.cancel();
        }
    }
}
