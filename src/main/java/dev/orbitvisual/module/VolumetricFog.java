package dev.orbitvisual.module;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.FilterMode;
import dev.orbitvisual.OrbitVisual;
import dev.orbitvisual.mixin.RenderPipelinesAccess;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.world.level.material.FogType;
import org.joml.Matrix4f;

import java.util.Optional;

public final class VolumetricFog {
    private static final String UNIFORMS = "AmbienceFog";
    private static final int UNIFORM_BYTES = 112;
    private static final Matrix4f INVERSE = new Matrix4f();
    private static final RenderPipeline PIPELINE = RenderPipelinesAccess.orbitvisual$register(RenderPipeline.builder()
            .withLocation(OrbitVisual.id("pipeline/volumetric_fog"))
            .withVertexShader("core/screenquad")
            .withFragmentShader(OrbitVisual.id("core/volumetric_fog"))
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withBindGroupLayout(BindGroupLayout.builder().withUniform(UNIFORMS, UniformType.UNIFORM_BUFFER).build())
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withCull(false)
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
            .build());

    private VolumetricFog() {}

    public static void initialize() {
        // Register with the game's shader manager before the first resource reload.
    }

    public static void render(RenderTarget target, LevelRenderState world, int seaLevel) {
        AmbienceModule module = OrbitVisual.ambience();
        if (module == null || !module.enabled() || !module.fog() || module.value(AmbienceModule.Slider.DENSITY) == 0) return;
        CameraRenderState camera = world.cameraRenderState;
        if (!camera.initialized || camera.fogType != FogType.NONE && camera.fogType != FogType.ATMOSPHERIC
                || camera.fogData == null || target.getDepthTextureView() == null) return;

        var device = RenderSystem.getDevice();
        var encoder = device.createCommandEncoder();
        int alignment = device.getDeviceInfo().limits().minUniformOffsetAlignment();
        GpuBufferSlice uniforms;
        try (var mapped = encoder.transientMemory().allocateGpuMapped(UNIFORM_BYTES, alignment, GpuBuffer.USAGE_UNIFORM)) {
            var inverse = INVERSE.set(camera.projectionMatrix).mul(camera.viewRotationMatrix).invert();
            float wind = (Math.floorMod(world.gameTime, 40960L) + world.worldPartialTicks) * 0.1f;
            var data = Std140Builder.intoBuffer(mapped.data())
                    .putMat4f(inverse)
                    .putVec4((float) (camera.pos.x % 4096), (float) (camera.pos.y - seaLevel), (float) (camera.pos.z % 4096), wind);
            int color = module.renderedFogColor();
            if (color == -1) data.putVec4(camera.fogData.color);
            else data.putVec4((color >> 16 & 255) / 255f, (color >> 8 & 255) / 255f, (color & 255) / 255f, 1);
            data.putVec4(module.value(AmbienceModule.Slider.DENSITY) * 0.01f,
                            module.value(AmbienceModule.Slider.HEIGHT), Math.min(camera.depthFar, 176),
                            OrbitVisual.fastGraphics() ? 4 : 8);
            uniforms = mapped.slice();
        }

        // Bind only the color attachment so the depth buffer is available for sampling.
        try (var pass = encoder.createRenderPass(() -> "Orbit volumetric fog", target.getColorTextureView(), Optional.empty())) {
            pass.setPipeline(RenderSystem.getCompiledPipeline(PIPELINE));
            pass.setUniform("Sampler0", target.getDepthTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
            pass.setUniform(UNIFORMS, uniforms);
            pass.draw(3, 1, 0, 0);
        }
    }
}
