package dev.orbitvisual.mixin;

import dev.orbitvisual.OrbitVisual;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(ChatComponent.class)
abstract class AnimatedChatMixin {
    @ModifyArg(method = "forEachLine", index = 2, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/ChatComponent$LineConsumer;accept(Lnet/minecraft/client/multiplayer/chat/GuiMessage$Line;IF)V"))
    private float orbitvisual$fadeIncoming(GuiMessage.Line line, int index, float opacity) {
        var animation = OrbitVisual.animations();
        if (animation == null || !animation.enabled() || !animation.hud() || animation.strength() == 0) return opacity;
        var client = Minecraft.getInstance();
        int ticks = client.gui.hud.getGuiTicks() - line.addedTime();
        if (ticks < 0 || ticks * 50 >= animation.durationMs()) return opacity;
        float ageMs = (ticks + client.getDeltaTracker().getGameTimeDeltaPartialTick(false)) * 50;
        float remaining = 1 - Math.clamp(ageMs / animation.durationMs(), 0, 1);
        return opacity * (1 - .85f * animation.strength() * remaining * remaining);
    }
}
