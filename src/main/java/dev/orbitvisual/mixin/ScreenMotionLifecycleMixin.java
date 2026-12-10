package dev.orbitvisual.mixin;

import dev.orbitvisual.gui.ScreenMotion;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Gui.class)
abstract class ScreenMotionLifecycleMixin {
    @Shadow private Screen screen;

    @Inject(method = "setScreen", at = @At("RETURN"))
    private void orbitvisual$openScreen(Screen requested, CallbackInfo ci) {
        ScreenMotion.changed(screen);
    }
}
