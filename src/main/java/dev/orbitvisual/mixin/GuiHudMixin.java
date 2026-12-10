package dev.orbitvisual.mixin;

import com.mojang.datafixers.util.Pair;
import dev.orbitvisual.gui.HudOverlay;
import dev.orbitvisual.gui.HudStudioScreen;
import dev.orbitvisual.module.HudModule.Widget;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.contextualbar.ContextualBar;
import net.minecraft.client.gui.contextualbar.ExperienceBar;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Hud.class)
abstract class GuiHudMixin implements HudOverlay.ContextBar {
    @Shadow @Final private Minecraft minecraft;
    @Shadow private Pair<?, ContextualBar> contextualInfoBar;
    @Shadow private int tickCount;
    @Shadow private void extractHearts(GuiGraphicsExtractor graphics, Player player, int x, int y, int rowStep,
                                       int regenerating, float maxHealth, int health, int previousHealth, int absorption,
                                       boolean blinking) { throw new AssertionError(); }
    @Shadow private void extractFood(GuiGraphicsExtractor graphics, Player player, int top, int right) { throw new AssertionError(); }

    @Override public void orbitvisual$previewVitals(GuiGraphicsExtractor graphics, Player player) {
        float max = Math.max(player.getHealth(), player.getMaxHealth());
        int health = Mth.ceil(player.getHealth()), absorption = Mth.ceil(player.getAbsorptionAmount());
        int rowStep = Math.max(3, 12 - Mth.ceil((max + absorption) / 20f));
        int regenerating = player.hasEffect(MobEffects.REGENERATION) ? tickCount % Mth.ceil(max + 5) : -1;
        extractHearts(graphics, player, 0, 0, rowStep, regenerating, max, health, health, absorption, false);
        extractFood(graphics, player, 0, 182);
    }

    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void orbitvisual$studioCanvas(GuiGraphicsExtractor graphics, DeltaTracker delta, CallbackInfo ci) {
        if (minecraft.gui.screen() instanceof HudStudioScreen) {
            minecraft.gameRenderer.gameRenderState().guiRenderState.isHudHidden = minecraft.gui.hud.isHidden();
            HudOverlay.extract(graphics, delta);
            ci.cancel();
        }
    }

    @Override public boolean orbitvisual$experienceBar() {
        return contextualInfoBar.getSecond() instanceof ExperienceBar;
    }

    @Override public boolean orbitvisual$alternateBar() {
        return contextualInfoBar.getSecond() != ContextualBar.EMPTY && !orbitvisual$experienceBar();
    }

    @ModifyArg(method = {"extractHeart", "extractFood"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V"), index = 1)
    private Identifier orbitvisual$vitalsSprite(Identifier vanilla) {
        return HudOverlay.vitalsSprite(minecraft, vanilla);
    }

    @Inject(method = "extractItemHotbar", at = @At("HEAD"), cancellable = true)
    private void orbitvisual$replaceHotbar(CallbackInfo ci) {
        if (HudOverlay.replaces(minecraft, Widget.HOTBAR)) ci.cancel();
    }

    @Inject(method = "extractEffects", at = @At("HEAD"), cancellable = true)
    private void orbitvisual$replaceEffects(CallbackInfo ci) {
        if (HudOverlay.replaces(minecraft, Widget.EFFECTS)) ci.cancel();
    }
}
