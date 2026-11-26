package com.orbitdlc.client.mixin.server;

import com.orbitdlc.client.module.utility.funtime.FTHelper;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
abstract class FTHelperSoundMixin {
    @Inject(method = "handleSoundEvent", at = @At("TAIL"))
    private void orbitdlc$trackStructureSound(ClientboundSoundPacket packet, CallbackInfo callback) {
        FTHelper.onSound(packet);
    }
}
