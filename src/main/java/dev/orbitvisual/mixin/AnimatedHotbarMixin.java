package dev.orbitvisual.mixin;

import dev.orbitvisual.OrbitVisual;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Hud;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Slice;

@Mixin(Hud.class)
abstract class AnimatedHotbarMixin {
    @Unique private long orbitvisual$slotStart, orbitvisual$lastDraw;
    @Unique private int orbitvisual$previousOwner, orbitvisual$slot;
    @Unique private float orbitvisual$from;

    @ModifyArg(method = "extractItemHotbar", index = 2,
            slice = @Slice(from = @At(value = "FIELD", target = "Lnet/minecraft/client/gui/Hud;HOTBAR_SELECTION_SPRITE:Lnet/minecraft/resources/Identifier;")),
            at = @At(value = "INVOKE", ordinal = 0, target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V"))
    private int orbitvisual$slideSelection(int vanillaX) {
        var animation = OrbitVisual.animations();
        if (animation == null || !animation.enabled() || !animation.hud() || animation.strength() == 0
                || !(Minecraft.getInstance().getCameraEntity() instanceof Player player)) {
            orbitvisual$lastDraw = 0;
            return vanillaX;
        }
        int next = player.getInventory().getSelectedSlot();
        long now = System.nanoTime();
        if (orbitvisual$lastDraw == 0 || orbitvisual$previousOwner != player.getId() || now - orbitvisual$lastDraw > 700_000_000L) {
            orbitvisual$previousOwner = player.getId();
            orbitvisual$slot = next;
            orbitvisual$from = next;
            orbitvisual$slotStart = now;
        }
        orbitvisual$lastDraw = now;
        float progress = Math.clamp((now - orbitvisual$slotStart) / (animation.durationMs() * animation.strength() * 1_000_000f), 0, 1);
        float remaining = 1 - progress;
        float visible = orbitvisual$slot + (orbitvisual$from - orbitvisual$slot) * remaining * remaining * remaining;
        if (next != orbitvisual$slot) {
            orbitvisual$from = visible;
            orbitvisual$slot = next;
            orbitvisual$slotStart = now;
        }
        return vanillaX + Math.round((visible - next) * 20);
    }
}
