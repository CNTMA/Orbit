package dev.orbitvisual.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.orbitvisual.gui.TypingAnimation;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EditBox.class)
abstract class TypingEditBoxMixin {
    @Shadow private String value;
    @Shadow private int cursorPos;
    @Shadow private int highlightPos;
    @Shadow private int displayPos;

    @WrapMethod(method = "insertText")
    private void orbitvisual$insert(String insertion, Operation<Void> original) {
        if (!TypingAnimation.enabled() || !((EditBox)(Object)this).isFocused()) {
            original.call(insertion);
            return;
        }
        String old = value;
        int start = Math.min(cursorPos, highlightPos), end = Math.max(cursorPos, highlightPos);
        original.call(insertion);
        TypingAnimation.accepted(this, old, value, start, end, cursorPos);
    }

    @Inject(method = "setValue", at = @At("HEAD"))
    private void orbitvisual$setValue(String newValue, CallbackInfo ci) { TypingAnimation.reset(this); }

    @WrapOperation(method = "extractWidgetRenderState", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;IIIZ)V"))
    private void orbitvisual$prefix(GuiGraphicsExtractor gui, Font font, FormattedCharSequence text, int x, int y,
                                    int color, boolean shadow, Operation<Void> original) {
        if (!TypingAnimation.draw(this, value, displayPos, gui, font, text, x, y, color, shadow))
            original.call(gui, font, text, x, y, color, shadow);
    }

    @WrapOperation(method = "extractWidgetRenderState", at = @At(value = "INVOKE", ordinal = 1,
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;IIIZ)V"))
    private void orbitvisual$suffix(GuiGraphicsExtractor gui, Font font, FormattedCharSequence text, int x, int y,
                                    int color, boolean shadow, Operation<Void> original) {
        if (!TypingAnimation.draw(this, value, cursorPos, gui, font, text, x, y, color, shadow))
            original.call(gui, font, text, x, y, color, shadow);
    }
}
