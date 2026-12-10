package dev.orbitvisual.mixin;

import dev.orbitvisual.gui.OrbitTitleMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TitleScreen.class)
abstract class TitleMenuMixin extends Screen {
    @Shadow private Component getMultiplayerDisabledReason() { throw new AssertionError(); }
    @Unique private OrbitTitleMenu orbitvisual$menu;

    protected TitleMenuMixin(Component title) { super(title); }

    @Inject(method = "init", at = @At("HEAD"), cancellable = true)
    private void orbitvisual$initMenu(CallbackInfo ci) {
        if (minecraft.isDemo()) return;
        if (orbitvisual$menu == null) orbitvisual$menu = new OrbitTitleMenu(this, minecraft);
        orbitvisual$menu.init(this::addRenderableWidget, getMultiplayerDisabledReason());
        ci.cancel();
    }

    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void orbitvisual$renderMenu(GuiGraphicsExtractor graphics, int x, int y, float delta, CallbackInfo ci) {
        if (orbitvisual$menu == null) return;
        orbitvisual$menu.draw(graphics, x, y);
        ci.cancel();
    }

    @Inject(method = "added", at = @At("TAIL"))
    private void orbitvisual$reopenMenu(CallbackInfo ci) {
        if (orbitvisual$menu != null) orbitvisual$menu.reopen();
    }

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void orbitvisual$tickMenu(CallbackInfo ci) {
        if (orbitvisual$menu == null) return;
        orbitvisual$menu.tick();
        ci.cancel();
    }
}
