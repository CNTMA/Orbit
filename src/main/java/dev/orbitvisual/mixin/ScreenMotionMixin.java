package dev.orbitvisual.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.orbitvisual.gui.ScreenMotion;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(Screen.class)
abstract class ScreenMotionMixin {
    @WrapMethod(method = "extractRenderStateWithTooltipAndSubtitles")
    private void orbitvisual$animateScreen(GuiGraphicsExtractor graphics, int mouseX, int mouseY,
                                            float delta, Operation<Void> original) {
        var frame = ScreenMotion.begin((Screen)(Object)this);
        if (frame == ScreenMotion.STILL) {
            original.call(graphics, mouseX, mouseY, delta);
            return;
        }
        var pose = graphics.pose();
        pose.pushMatrix();
        try {
            pose.translate(frame.x(), frame.y()).scale(frame.scale());
            original.call(graphics, (int)Math.floor(frame.localX(mouseX)), (int)Math.floor(frame.localY(mouseY)), delta);
        } finally {
            pose.popMatrix();
            ScreenMotion.end();
        }
    }

    // The base background covers the framebuffer. Inventory panels drawn after super follow the screen pose.
    @WrapMethod(method = "extractBackground")
    private void orbitvisual$stationaryBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY,
                                                  float delta, Operation<Void> original) {
        if (!ScreenMotion.extracting()) {
            original.call(graphics, mouseX, mouseY, delta);
            return;
        }
        var pose = graphics.pose();
        pose.pushMatrix();
        try {
            pose.identity();
            original.call(graphics, mouseX, mouseY, delta);
        } finally {
            pose.popMatrix();
        }
    }
}
