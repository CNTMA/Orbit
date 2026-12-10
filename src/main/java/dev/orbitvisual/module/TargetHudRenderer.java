package dev.orbitvisual.module;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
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
import com.mojang.renderpearl.api.textures.FilterMode;
import dev.orbitvisual.OrbitVisual;
import dev.orbitvisual.mixin.RenderPipelinesAccess;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.resources.Identifier;

import java.util.Optional;
import java.util.OptionalDouble;

public final class TargetHudRenderer {
    private static final RenderStateDataKey<TargetHudModule.Frame> FRAME = RenderStateDataKey.create(() -> "Orbit target effect");
    private static final String VIEW = "TargetView";
    private static final Identifier SQUARE_TEXTURE = OrbitVisual.id("textures/effect/target4.png");
    private static final RenderPipeline SHAPES = pipeline(false), SQUARE = pipeline(true);

    private TargetHudRenderer() {}

    private static RenderPipeline pipeline(boolean textured) {
        var builder = RenderPipeline.builder()
                .withLocation(OrbitVisual.id(textured ? "pipeline/target_square" : "pipeline/target_shapes"))
                .withVertexShader(OrbitVisual.id("core/target_effect"))
                .withFragmentShader(OrbitVisual.id(textured ? "core/target_square" : "core/target_effect"))
                .withBindGroupLayout(BindGroupLayouts.PROJECTION)
                .withBindGroupLayout(BindGroupLayout.builder().withUniform(VIEW, UniformType.UNIFORM_BUFFER).build())
                .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
                .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
                .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
                .withPrimitiveTopology(PrimitiveTopology.TRIANGLES).withCull(false);
        if (textured) builder.withBindGroupLayout(BindGroupLayouts.SAMPLER0);
        return RenderPipelinesAccess.orbitvisual$register(builder.build());
    }

    public static void initialize() {
        LevelExtractionEvents.END_EXTRACTION.register(context -> {
            var state = context.levelState();
            var module = OrbitVisual.targetHud();
            state.setData(FRAME, module == null ? null : module.frame(state.worldPartialTicks));
        });
    }

    public static void render(RenderTarget target, LevelRenderState world) {
        var frame = world.getData(FRAME);
        if (frame == null || frame.opacity() < 0.004f || !world.cameraRenderState.initialized || target.getDepthTextureView() == null) return;
        boolean textured = frame.mode() == TargetHudModule.Mode.SQUARE;
        var pipeline = RenderSystem.getCompiledPipelineNullable(textured ? SQUARE : SHAPES);
        if (pipeline == null) return;

        var camera = world.cameraRenderState;
        var device = RenderSystem.getDevice();
        var encoder = device.createCommandEncoder();
        GpuBufferSlice vertices;
        int count;
        int bytes = TargetHudMesh.maxVertices(frame.mode()) * TargetHudMesh.STRIDE;
        try (var mapped = encoder.transientMemory().allocateGpuMapped(bytes, 4, GpuBuffer.USAGE_VERTEX)) {
            var output = mapped.data();
            new TargetHudMesh(output, frame, camera).build(frame.mode());
            count = output.position() / TargetHudMesh.STRIDE;
            vertices = mapped.slice();
        }
        GpuBufferSlice view;
        try (var mapped = encoder.transientMemory().allocateGpuMapped(64,
                device.getDeviceInfo().limits().minUniformOffsetAlignment(), GpuBuffer.USAGE_UNIFORM)) {
            Std140Builder.intoBuffer(mapped.data()).putMat4f(camera.viewRotationMatrix);
            view = mapped.slice();
        }
        var texture = textured ? Minecraft.getInstance().getTextureManager().getTexture(SQUARE_TEXTURE).getTextureView() : null;
        try (var pass = encoder.createRenderPass(() -> "Orbit target effect", target.getColorTextureView(),
                Optional.empty(), target.getDepthTextureView(), OptionalDouble.empty())) {
            pass.setPipeline(pipeline);
            pass.setUniform("Projection", RenderSystem.getProjectionMatrixBuffer());
            pass.setUniform(VIEW, view);
            if (texture != null) pass.setUniform("Sampler0", texture, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
            pass.setVertexBuffer(0, vertices);
            pass.draw(count, 1, 0, 0);
        }
    }
}
