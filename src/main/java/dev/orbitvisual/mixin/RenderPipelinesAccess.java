package dev.orbitvisual.mixin;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.renderer.RenderPipelines;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(RenderPipelines.class)
public interface RenderPipelinesAccess {
    @Invoker("register")
    static RenderPipeline orbitvisual$register(RenderPipeline pipeline) {
        throw new AssertionError();
    }
}
