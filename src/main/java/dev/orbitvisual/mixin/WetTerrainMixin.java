package dev.orbitvisual.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import dev.orbitvisual.module.WetWorldRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(targets = {
        "net.minecraft.client.renderer.chunk.ChunkSectionsToRender$DrawSeparate",
        "net.minecraft.client.renderer.chunk.ChunkSectionsToRender$DrawIndirect"
})
abstract class WetTerrainMixin {
    @ModifyArg(method = "render", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/systems/RenderSystem;getCompiledPipeline(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;)Lcom/mojang/renderpearl/api/pipeline/CompiledRenderPipeline;"), index = 0)
    private RenderPipeline orbitvisual$wetTerrain(RenderPipeline original, @Local(argsOnly = true) RenderPass pass) {
        return WetWorldRenderer.bind(original, pass);
    }
}
