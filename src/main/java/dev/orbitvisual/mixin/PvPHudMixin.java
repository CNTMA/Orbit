package dev.orbitvisual.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.orbitvisual.module.PvPTweaksModule;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import static dev.orbitvisual.module.PvPTweaksModule.Option.*;

@Mixin(Hud.class)
abstract class PvPHudMixin {
    @Shadow @Final private static Identifier POWDER_SNOW_OUTLINE_LOCATION;
    @Unique private static final Identifier ORBITVISUAL_PUMPKIN = Identifier.withDefaultNamespace("textures/misc/pumpkinblur.png");

    @Inject(method = "extractTextureOverlay", at = @At("HEAD"), cancellable = true)
    private void orbitvisual$textureOverlay(GuiGraphicsExtractor graphics, Identifier texture, float alpha, CallbackInfo ci) {
        if (ORBITVISUAL_PUMPKIN.equals(texture) && PvPTweaksModule.suppresses(PUMPKIN)
                || POWDER_SNOW_OUTLINE_LOCATION.equals(texture) && PvPTweaksModule.suppresses(FROST)) ci.cancel();
    }

    @ModifyExpressionValue(method = "extractCameraOverlays", at = {
            @At(value = "FIELD", target = "Lnet/minecraft/client/player/LocalPlayer;oPortalEffectIntensity:F"),
            @At(value = "FIELD", target = "Lnet/minecraft/client/player/LocalPlayer;portalEffectIntensity:F") })
    private float orbitvisual$portalOpacity(float original) {
        // Zero both endpoints of vanilla's interpolation before it chooses between the portal and nausea overlays.
        return PvPTweaksModule.suppresses(PORTAL) ? 0f : original;
    }
}
