package com.orbitdlc.client.mixin;

import com.orbitdlc.client.module.player.ChatFilter;
import net.minecraft.client.multiplayer.ClientPacketListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public abstract class ChatFilterMixin {

    /** Plain chat messages go through sendChat. Commands (/...) use sendCommand and are not touched. */
    @Inject(method = "sendChat", at = @At("HEAD"), cancellable = true)
    private void orbit$filterChat(String message, CallbackInfo ci) {
        if (ChatFilter.INSTANCE.shouldBlock(message)) {
            ci.cancel();
        }
    }
}
