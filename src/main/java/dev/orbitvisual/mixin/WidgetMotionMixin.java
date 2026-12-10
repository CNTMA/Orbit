package dev.orbitvisual.mixin;

import dev.orbitvisual.OrbitVisual;
import dev.orbitvisual.module.ThemeModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.util.ARGB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractWidget.class)
abstract class WidgetMotionMixin {
    @Unique private long orbitvisual$lastDraw, orbitvisual$pressed;
    @Unique private float orbitvisual$glow;

    @Inject(method = "mouseClicked", at = @At("RETURN"))
    private void orbitvisual$press(MouseButtonEvent event, boolean twice, CallbackInfoReturnable<Boolean> ci) {
        if (ci.getReturnValueZ()) orbitvisual$pressed = System.nanoTime();
    }

    @Inject(method = "extractRenderState", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/client/gui/components/AbstractWidget;extractWidgetRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIF)V"))
    private void orbitvisual$buttonLight(GuiGraphicsExtractor g, int mx, int my, float delta, CallbackInfo ci) {
        AbstractWidget widget = (AbstractWidget)(Object)this;
        if (!(widget instanceof AbstractButton || widget instanceof AbstractSliderButton)) return;
        var module = OrbitVisual.animations();
        if (module == null || !module.enabled() || !module.widgets() || !widget.isActive()) {
            orbitvisual$glow = 0;
            orbitvisual$lastDraw = orbitvisual$pressed = 0;
            return;
        }
        boolean engaged = widget.isHovered() || widget.isFocused() && Minecraft.getInstance().getLastInputType().isKeyboard();
        long now = System.nanoTime();
        float elapsedMs = orbitvisual$lastDraw == 0 ? 16 : Math.min(80, (now - orbitvisual$lastDraw) / 1_000_000f);
        orbitvisual$lastDraw = now;
        float blend = 1 - (float)Math.exp(-5 * elapsedMs / module.durationMs());
        orbitvisual$glow += ((engaged ? 1 : 0) - orbitvisual$glow) * blend;
        float press = orbitvisual$pressed == 0 ? 0 : Math.max(0, 1 - (now - orbitvisual$pressed) / (module.durationMs() * 1_000_000f));
        float power = module.strength() * widget.getAlpha();
        if (power <= 0 || orbitvisual$glow + press < .006f || widget.getWidth() < 5 || widget.getHeight() < 5) return;
        int left = widget.getX() + 2, right = left + widget.getWidth() - 4;
        int top = widget.getY() + 2, bottom = top + widget.getHeight() - 4;
        int accent = ThemeModule.active().accent;
        float glow = orbitvisual$glow * power;
        g.fillGradient(left, top, right, bottom, ARGB.color(Math.round(9 * glow + 36 * press * power), accent),
                ARGB.color(Math.round(41 * glow + 20 * press * power), accent));
        int inset = Math.round((right - left) * .5f * (1 - orbitvisual$glow));
        g.fill(left + inset, bottom - 1, right - inset, bottom, ARGB.color(Math.round(185 * glow), accent));
    }
}
