package dev.orbitvisual.mixin;

import dev.orbitvisual.gui.ScreenMotion;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(GuiGraphicsExtractor.class)
abstract class ScreenMotionScissorMixin {
    @ModifyVariable(method = "containsPointInScissor", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private int orbitvisual$displayedX(int x) {
        if (!ScreenMotion.extracting()) return x;
        var f = ScreenMotion.displayed();
        return Math.round(x * f.scale() + f.x());
    }

    @ModifyVariable(method = "containsPointInScissor", at = @At("HEAD"), argsOnly = true, ordinal = 1)
    private int orbitvisual$displayedY(int y) {
        if (!ScreenMotion.extracting()) return y;
        var f = ScreenMotion.displayed();
        return Math.round(y * f.scale() + f.y());
    }
}
