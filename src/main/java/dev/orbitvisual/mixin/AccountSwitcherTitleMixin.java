package dev.orbitvisual.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.vidtu.ias.IASMinecraft;

import java.util.function.Consumer;

/** The Orbit title already has an account button and a live profile badge. */
@Mixin(value = IASMinecraft.class, remap = false)
abstract class AccountSwitcherTitleMixin {
    @Inject(method = "onInit", at = @At("HEAD"), cancellable = true)
    private static void orbitvisual$useAccountCard(Minecraft client, Screen screen, Consumer<Button> widgets, CallbackInfo ci) {
        if (screen instanceof TitleScreen && !client.isDemo()) ci.cancel();
    }

    @Inject(method = "onDraw", at = @At("HEAD"), cancellable = true)
    private static void orbitvisual$useProfileBadge(Screen screen, Font font, GuiGraphicsExtractor graphics, CallbackInfo ci) {
        if (screen instanceof TitleScreen && !Minecraft.getInstance().isDemo()) ci.cancel();
    }
}
