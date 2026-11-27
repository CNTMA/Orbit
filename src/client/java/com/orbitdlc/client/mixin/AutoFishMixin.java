package com.orbitdlc.client.mixin;

import com.orbitdlc.client.module.player.AutoFish;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public abstract class AutoFishMixin {

    /** Lets AutoFish see every sound packet: the bobber splash means a fish has bitten. */
    @Inject(method = "handleSoundEvent", at = @At("HEAD"))
    private void orbit$autoFishSound(ClientboundSoundPacket packet, CallbackInfo ci) {
        AutoFish.INSTANCE.onSound(packet);
    }
}
