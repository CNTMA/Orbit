package dev.orbitvisual.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.orbitvisual.gui.TypingAnimation;
import net.minecraft.client.gui.components.MultilineTextField;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MultilineTextField.class)
abstract class TypingMultilineFieldMixin {
    @Shadow private int selectCursor;

    @WrapMethod(method = "insertText")
    private void orbitvisual$insert(String text, Operation<Void> original) {
        if (!TypingAnimation.enabled()) {
            original.call(text);
            return;
        }
        var field = (MultilineTextField)(Object)this;
        var old = field.value();
        int start = Math.min(field.cursor(), selectCursor), end = Math.max(field.cursor(), selectCursor);
        original.call(text);
        TypingAnimation.accepted(this, old, field.value(), start, end, field.cursor());
    }

    @Inject(method = "setValue(Ljava/lang/String;Z)V", at = @At("HEAD"))
    private void orbitvisual$setValue(String text, boolean notify, CallbackInfo ci) { TypingAnimation.reset(this); }
}
