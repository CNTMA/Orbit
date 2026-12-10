package dev.orbitvisual.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import dev.orbitvisual.module.WetBlockEntityModels;
import dev.orbitvisual.module.WetWorldRenderer;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(PreparedRenderType.class)
abstract class WetPreparedTypeMixin {
    @Shadow public abstract String name();

    @ModifyArg(method = "draw", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/systems/RenderSystem;getCompiledPipeline(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;)Lcom/mojang/renderpearl/api/pipeline/CompiledRenderPipeline;"), index = 0)
    private RenderPipeline orbitvisual$wetBlockPipeline(RenderPipeline pipeline, @Local(argsOnly = true) RenderPass pass) {
        return switch (name()) {
            case WetBlockEntityModels.BATCH, "solid_moving_block", "cutout_moving_block", "translucent_moving_block" ->
                    WetWorldRenderer.bind(pipeline, pass);
            default -> pipeline;
        };
    }
}
