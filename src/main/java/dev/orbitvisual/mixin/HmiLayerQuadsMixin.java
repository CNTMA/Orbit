package dev.orbitvisual.mixin;

import dev.orbitvisual.hmi.HmiModels;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(ItemStackRenderState.LayerRenderState.class)
abstract class HmiLayerQuadsMixin {
    @ModifyVariable(method = "setQuads", at = @At("HEAD"), argsOnly = true)
    private ItemQuads orbitvisual$animateHeldQuads(ItemQuads quads) {
        return HmiModels.animate(quads);
    }
}
