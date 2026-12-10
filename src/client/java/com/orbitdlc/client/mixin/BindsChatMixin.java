package com.orbitdlc.client.mixin;

import com.orbitdlc.client.module.world.AutoGo;
import com.orbitdlc.client.module.world.Gps;
import com.orbitdlc.client.module.world.Macros;
import com.orbitdlc.client.module.world.ModuleBinds;
import com.orbitdlc.client.module.player.AutoAuth;
import net.minecraft.client.multiplayer.ClientPacketListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public abstract class BindsChatMixin {

    /** Messages that start with ".bind", ".macros", ".go", ".gps" or ".auth" are commands: they are handled locally and never sent to the server. */
    @Inject(method = "sendChat", at = @At("HEAD"), cancellable = true)
    private void orbit$bindCommand(String message, CallbackInfo ci) {
        if (ModuleBinds.INSTANCE.handleChat(message) || Macros.INSTANCE.handleChat(message)
                || AutoGo.INSTANCE.handleChat(message) || Gps.INSTANCE.handleChat(message)
                || AutoAuth.INSTANCE.handleChat(message)) {
            ci.cancel();
        }
    }
}
