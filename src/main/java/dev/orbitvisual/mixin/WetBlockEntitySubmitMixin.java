package dev.orbitvisual.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import dev.orbitvisual.module.WetBlockEntityModels;
import net.minecraft.client.renderer.SubmitNodeCollection;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.UvMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(SubmitNodeCollection.class)
abstract class WetBlockEntitySubmitMixin {
    @ModifyVariable(method = "submitModel", at = @At("HEAD"), argsOnly = true)
    private RenderType orbitvisual$placedModelBatch(RenderType type, @Local(argsOnly = true) UvMapping uv) {
        return WetBlockEntityModels.batch(type, uv);
    }
}
