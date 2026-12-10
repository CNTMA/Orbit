package dev.orbitvisual.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalIntRef;
import dev.orbitvisual.gui.TypingAnimation;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.components.MultilineTextField;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(MultiLineEditBox.class)
abstract class TypingMultilineWidgetMixin {
    @Shadow @Final private MultilineTextField textField;

    @WrapOperation(method = "extractContents", at = {
            @At(value = "INVOKE", ordinal = 0, target = "Ljava/lang/String;substring(II)Ljava/lang/String;"),
            @At(value = "INVOKE", ordinal = 2, target = "Ljava/lang/String;substring(II)Ljava/lang/String;")})
    private String orbitvisual$rememberLine(String value, int begin, int end, Operation<String> original,
                                            @Share("lineStart") LocalIntRef lineStart) {
        lineStart.set(begin);
        return original.call(value, begin, end);
    }

    @WrapOperation(method = "extractContents", at = {
            @At(value = "INVOKE", ordinal = 0, target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;text(Lnet/minecraft/client/gui/Font;Ljava/lang/String;IIIZ)V"),
            @At(value = "INVOKE", ordinal = 2, target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;text(Lnet/minecraft/client/gui/Font;Ljava/lang/String;IIIZ)V")})
    private void orbitvisual$line(GuiGraphicsExtractor g, Font font, String text, int x, int y, int color, boolean shadow,
                                  Operation<Void> original, @Share("lineStart") LocalIntRef lineStart) {
        if (!TypingAnimation.drawPlain(textField, lineStart.get(), g, font, text, x, y, color, shadow))
            original.call(g, font, text, x, y, color, shadow);
    }

    @WrapOperation(method = "extractContents", at = @At(value = "INVOKE", ordinal = 1,
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;text(Lnet/minecraft/client/gui/Font;Ljava/lang/String;IIIZ)V"))
    private void orbitvisual$suffix(GuiGraphicsExtractor g, Font font, String text, int x, int y, int color, boolean shadow,
                                     Operation<Void> original) {
        if (!TypingAnimation.drawPlain(textField, textField.cursor(), g, font, text, x, y, color, shadow))
            original.call(g, font, text, x, y, color, shadow);
    }
}
