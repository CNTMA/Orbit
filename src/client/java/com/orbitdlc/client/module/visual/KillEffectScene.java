package com.orbitdlc.client.module.visual;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.pipeline.*;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.orbitdlc.OrbitDLC;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.RenderPipelines;
import org.joml.Matrix4f;
import org.lwjgl.system.MemoryStack;

import java.util.List;
import java.util.Optional;

final class KillEffectScene {
    private static final int BYTES = 80 + KillEffect.LIMIT * 48;
    private static final RenderPipeline PIPELINE = RenderPipelines.register(RenderPipeline.builder()
            .withLocation(OrbitDLC.id("pipeline/kill_effect"))
            .withVertexShader(OrbitDLC.id("core/wet_world"))
            .withFragmentShader(OrbitDLC.id("core/kill_effect"))
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
            .withColorTargetState(ColorTargetState.DEFAULT).withCull(false)
            .withBindGroupLayout(BindGroupLayout.builder()
                    .withUniform("DepthSampler", UniformType.COMBINED_IMAGE_SAMPLER)
                    .withUniform("SceneSampler", UniformType.COMBINED_IMAGE_SAMPLER)
                    .withUniform("KillEffectData", UniformType.UNIFORM_BUFFER).build()).build());
    private final Matrix4f inverse = new Matrix4f();
    private TextureTarget scene;
    private GpuBuffer uniforms;

    void render(RenderTarget target, Camera camera, List<KillGhost> ghosts) {
        if (target.getColorTextureView() == null || target.getDepthTextureView() == null) return;
        var device = RenderSystem.getDevice();
        try (var stack = MemoryStack.stackPush()) {
            var format = target.getColorTexture().getFormat();
            if (scene != null && scene.getColorTexture().getFormat() != format) close();
            if (scene == null) scene = new TextureTarget("KillEffect scene", target.width, target.height, format, null);
            else if (scene.width != target.width || scene.height != target.height) scene.resize(target.width, target.height);
            if (uniforms == null) uniforms = device.createBuffer(() -> "KillEffect uniforms",
                    GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, BYTES);
            scene.copyColorFrom(target);

            var data = stack.calloc(BYTES);
            camera.getViewRotationProjectionMatrix(inverse).invert().get(0, data);
            data.position(64);
            data.putFloat(device.getDeviceInfo().isZZeroToOne() ? 1f : 0f).putFloat(ghosts.size()).putFloat(0f).putFloat(0f);
            var viewpoint = camera.position();
            for (var ghost : ghosts) {
                var p = ghost.center().subtract(viewpoint);
                data.putFloat((float) p.x).putFloat((float) p.y).putFloat((float) p.z).putFloat(ghost.age() / ghost.duration());
                var tint = ghost.color();
                data.putFloat((tint >> 16 & 255) / 255f).putFloat((tint >> 8 & 255) / 255f)
                        .putFloat((tint & 255) / 255f).putFloat(ghost.size());
                data.putFloat(ghost.style().ordinal()).putFloat(ghost.intensity()).putFloat(ghost.trails() ? 1f : 0f).putFloat(0f);
            }
            data.position(0);
            var encoder = device.createCommandEncoder();
            encoder.writeToBuffer(uniforms.slice(), data);
            var samplers = RenderSystem.getSamplerCache();
            try (var pass = encoder.createRenderPass(() -> "Orbit KillEffect", target.getColorTextureView(), Optional.empty())) {
                pass.setPipeline(RenderSystem.getCompiledPipeline(PIPELINE));
                pass.setUniform("KillEffectData", uniforms);
                pass.setUniform("DepthSampler", target.getDepthTextureView(), samplers.getClampToEdge(FilterMode.NEAREST));
                pass.setUniform("SceneSampler", scene.getColorTextureView(), samplers.getClampToEdge(FilterMode.LINEAR));
                pass.draw(3, 1, 0, 0);
            }
        } catch (RuntimeException error) {
            OrbitDLC.LOGGER.warn("KillEffect shader could not render", error);
            KillEffect.INSTANCE.setEnabled(false);
        }
    }

    void close() {
        if (scene != null) scene.destroyBuffers();
        if (uniforms != null) uniforms.close();
        scene = null;
        uniforms = null;
    }
}