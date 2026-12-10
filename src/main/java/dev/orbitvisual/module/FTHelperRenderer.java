package dev.orbitvisual.module;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.UniformType;
import dev.orbitvisual.OrbitVisual;
import dev.orbitvisual.mixin.RenderPipelinesAccess;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.state.level.LevelRenderState;

import java.util.Optional;
import java.util.OptionalDouble;

public final class FTHelperRenderer {
    private static final RenderStateDataKey<FTHelperModule.Preview> PREVIEW = RenderStateDataKey.create(() -> "FunTime item prediction");
    private static final String PARAMS = "FTPrediction";
    private static final RenderPipeline PIPELINE = RenderPipelinesAccess.orbitvisual$register(RenderPipeline.builder()
            .withLocation(OrbitVisual.id("pipeline/ft_prediction"))
            .withVertexShader(OrbitVisual.id("core/ft_prediction")).withFragmentShader(OrbitVisual.id("core/ft_prediction"))
            .withBindGroupLayout(BindGroupLayouts.PROJECTION)
            .withBindGroupLayout(BindGroupLayout.builder().withUniform(PARAMS, UniformType.UNIFORM_BUFFER).build())
            .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLES).withCull(false).build());

    private FTHelperRenderer() {}

    public static void initialize() {
        LevelExtractionEvents.END_EXTRACTION.register(context -> {
            var module = OrbitVisual.ftHelper();
            context.levelState().setData(PREVIEW, module == null ? null : module.preview(Minecraft.getInstance()));
        });
    }

    public static void render(RenderTarget target, LevelRenderState world) {
        var preview = world.getData(PREVIEW);
        var camera = world.cameraRenderState;
        if (preview == null || !camera.initialized || target.getDepthTextureView() == null) return;
        var pipeline = RenderSystem.getCompiledPipelineNullable(PIPELINE);
        if (pipeline == null) return;
        var device = RenderSystem.getDevice();
        var encoder = device.createCommandEncoder();
        GpuBufferSlice uniforms;
        try (var mapped = encoder.transientMemory().allocateGpuMapped(112,
                device.getDeviceInfo().limits().minUniformOffsetAlignment(), GpuBuffer.USAGE_UNIFORM)) {
            int rgb = preview.color();
            double ticks = world.gameTime + (double) world.worldPartialTicks;
            float phase = (float) ((ticks * .014 * preview.speed()) % 1);
            Std140Builder.intoBuffer(mapped.data()).putMat4f(camera.viewRotationMatrix)
                    .putVec4((float)(preview.x() - camera.pos.x), (float)(preview.y() - camera.pos.y),
                            (float)(preview.z() - camera.pos.z), preview.halfWidth())
                    .putVec4(((rgb >> 16) & 255) / 255f, ((rgb >> 8) & 255) / 255f, (rgb & 255) / 255f, preview.opacity())
                    .putVec4(phase, preview.glow(), preview.ring() ? 1 : 0, switch (preview.normal()) {
                        case Y -> 0;
                        case X -> 1;
                        case Z -> 2;
                    });
            uniforms = mapped.slice();
        }
        try (var pass = encoder.createRenderPass(() -> "Orbit FunTime item prediction", target.getColorTextureView(),
                Optional.empty(), target.getDepthTextureView(), OptionalDouble.empty())) {
            pass.setPipeline(pipeline);
            pass.setUniform("Projection", RenderSystem.getProjectionMatrixBuffer());
            pass.setUniform(PARAMS, uniforms);
            pass.draw(6, 1, 0, 0);
        }
    }
}
