package dev.orbitvisual.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.orbitvisual.gui.ScreenMotion;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(MouseHandler.class)
abstract class ScreenMotionInputMixin {
    @ModifyExpressionValue(method = {"onButton", "onScroll", "handleAccumulatedMovement"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/MouseHandler;getScaledXPos(Lcom/mojang/blaze3d/platform/Window;)D"))
    private double orbitvisual$screenPointerX(double x) { return ScreenMotion.displayed().localX(x); }

    @ModifyExpressionValue(method = {"onButton", "onScroll", "handleAccumulatedMovement"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/MouseHandler;getScaledYPos(Lcom/mojang/blaze3d/platform/Window;)D"))
    private double orbitvisual$screenPointerY(double y) { return ScreenMotion.displayed().localY(y); }

    @ModifyExpressionValue(method = "handleAccumulatedMovement", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/MouseHandler;getScaledXPos(Lcom/mojang/blaze3d/platform/Window;D)D"))
    private double orbitvisual$screenDragX(double dx) { return dx / ScreenMotion.displayed().scale(); }

    @ModifyExpressionValue(method = "handleAccumulatedMovement", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/MouseHandler;getScaledYPos(Lcom/mojang/blaze3d/platform/Window;D)D"))
    private double orbitvisual$screenDragY(double dy) { return dy / ScreenMotion.displayed().scale(); }
}
