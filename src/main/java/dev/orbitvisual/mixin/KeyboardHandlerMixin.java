package dev.orbitvisual.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import dev.orbitvisual.OrbitVisual;
import dev.orbitvisual.module.VisualModule;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardHandler.class)
abstract class KeyboardHandlerMixin {
    @Shadow @Final private Minecraft minecraft;

    @Inject(method = "keyPress", at = @At("HEAD"))
    private void orbitvisual$toggleBoundModules(long window, int action, KeyEvent event, CallbackInfo ci) {
        if (action == InputConstants.PRESS && window == minecraft.getWindow().handle() && minecraft.player != null
                && minecraft.gui.screen() == null && minecraft.gui.overlay() == null && event.key() != VisualModule.NO_KEY
                && OrbitVisual.menuKey() != null && !OrbitVisual.menuKey().matches(event)) {
            for (VisualModule module : OrbitVisual.modules()) {
                if (module.key() == event.key()) module.activate();
            }
        }
    }
}
