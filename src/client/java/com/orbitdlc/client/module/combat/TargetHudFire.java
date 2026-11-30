package com.orbitdlc.client.module.combat;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.orbitdlc.OrbitDLC;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryStack;

import java.util.Optional;

public final class TargetHudFire {
    private static final int SAMPLES = 7;
    private static final int UNIFORM_BYTES = 64 + 5 * 16 + TargetHud3D.MAX_ORBS * SAMPLES * 16;
    private static final long START = System.nanoTime();
    private static final Matrix4f PROJECTION = new Matrix4f();
    private static final Vector4f CLIP = new Vector4f();
    private static final RenderPipeline PIPELINE = RenderPipelines.register(RenderPipeline.builder()
            .withLocation(OrbitDLC.id("pipeline/target_hud_fire"))
            .withVertexShader(OrbitDLC.id("core/wet_world"))
            .withFragmentShader(OrbitDLC.id("core/target_hud_fire"))
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
            .withColorTargetState(ColorTargetState.DEFAULT)
            .withCull(false)
            .withBindGroupLayout(BindGroupLayout.builder()
                    .withUniform("Scene", UniformType.COMBINED_IMAGE_SAMPLER)
                    .withUniform("Depth", UniformType.COMBINED_IMAGE_SAMPLER)
                    .withUniform("TargetFire", UniformType.UNIFORM_BUFFER).build())
            .build());

    private static TextureTarget scene;
    private static GpuBuffer uniforms;

    private TargetHudFire() {}

    public static void render(RenderTarget target, Camera camera) {
        var client = Minecraft.getInstance();
        var effect = TargetHud3D.INSTANCE.effect(client);
        if (effect == null || effect.opacity() <= 0.001f || target.getColorTextureView() == null
                || target.getDepthTextureView() == null) return;

        float partial = client.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        var feet = effect.target().getPosition(partial).subtract(camera.position());
        float height = effect.target().getBbHeight();
        camera.getViewRotationProjectionMatrix(PROJECTION);
        var bounds = projectBounds(feet, height, effect.radius() + 0.95f);
        if (bounds == null) return;

        var device = RenderSystem.getDevice();
        double time = (System.nanoTime() - START) * 1e-9;
        try (var stack = MemoryStack.stackPush()) {
            var data = stack.calloc(UNIFORM_BYTES);
            PROJECTION.invert().get(0, data);
            data.position(64);
            data.putFloat(effect.orbs()).putFloat((float) time).putFloat(effect.opacity() * effect.brightness())
                    .putFloat(device.getDeviceInfo().isZZeroToOne() ? 1f : 0f);
            int color = effect.color();
            data.putFloat((color >> 16 & 255) / 255f).putFloat((color >> 8 & 255) / 255f)
                    .putFloat((color & 255) / 255f).putFloat(effect.opacity());
            data.putFloat(bounds.x).putFloat(bounds.y).putFloat(bounds.z).putFloat(bounds.w);
            data.putFloat((float) feet.x).putFloat((float) feet.y).putFloat((float) feet.z).putFloat(height);
            data.putFloat(effect.smoke()).putFloat(effect.sparks() ? 1f : 0f)
                    .putFloat(effect.highlight() ? 1f : 0f).putFloat(0f);

            for (int i = 0; i < effect.orbs(); i++) {
                double phase = Math.TAU * i / effect.orbs();
                for (int j = 0; j < SAMPLES; j++) {
                    double age = 0.105 * j;
                    double angle = (time - age) * 2.15 * effect.speed() + phase;
                    double orbit = effect.radius() * (1.0 + 0.095 * Math.sin(angle * 2.0 + phase));
                    double x = Math.cos(angle) * orbit + Math.sin(phase + age * 2.3) * age * 0.16;
                    double z = Math.sin(angle) * orbit + Math.cos(phase + age * 2.3) * age * 0.16;
                    double y = height * (0.55 + Math.sin(angle * 1.42 + phase * 0.9) * 0.34) + age * 0.54;
                    float size = j == 0 ? 0.155f + 0.021f * (float) Math.sin(angle * 3.0 + phase)
                            : 0.095f + 0.033f * j;
                    data.putFloat((float) (feet.x + x)).putFloat((float) (feet.y + y))
                            .putFloat((float) (feet.z + z)).putFloat(size);
                }
            }
            data.position(0);

            var source = target.getColorTexture();
            int width = source.getWidth(0);
            int targetHeight = source.getHeight(0);
            if (scene != null && scene.getColorTexture().getFormat() != source.getFormat()) close();
            if (scene == null) scene = new TextureTarget("OrbitDLC target fire", width, targetHeight, source.getFormat(), null);
            else if (scene.width != width || scene.height != targetHeight) scene.resize(width, targetHeight);
            if (uniforms == null) uniforms = device.createBuffer(() -> "Target HUD fire settings",
                    GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, UNIFORM_BYTES);
            scene.copyColorFrom(target);
            var encoder = device.createCommandEncoder();
            encoder.writeToBuffer(uniforms.slice(), data);
            var samplers = RenderSystem.getSamplerCache();
            try (var pass = encoder.createRenderPass(() -> "OrbitDLC 3D target fire", target.getColorTextureView(), Optional.empty())) {
                pass.setPipeline(RenderSystem.getCompiledPipeline(PIPELINE));
                pass.setUniform("Scene", scene.getColorTextureView(), samplers.getClampToEdge(FilterMode.NEAREST));
                pass.setUniform("Depth", target.getDepthTextureView(), samplers.getClampToEdge(FilterMode.NEAREST));
                pass.setUniform("TargetFire", uniforms.slice());
                pass.draw(3, 1, 0, 0);
            }
        } catch (RuntimeException error) {
            OrbitDLC.LOGGER.warn("Could not render 3D Target HUD", error);
            TargetHud3D.INSTANCE.setEnabled(false);
        }
    }

    private static Vector4f projectBounds(Vec3 feet, float height, float margin) {
        float left = 1f, bottom = 1f, right = 0f, top = 0f;
        boolean nearPlane = false;
        boolean inFront = false;
        for (int i = 0; i < 8; i++) {
            float x = (float) feet.x + ((i & 1) == 0 ? -margin : margin);
            float y = (float) feet.y + ((i & 2) == 0 ? -0.65f : height + 1.25f);
            float z = (float) feet.z + ((i & 4) == 0 ? -margin : margin);
            PROJECTION.transform(CLIP.set(x, y, z, 1f));
            if (CLIP.w <= 0.1f) {
                nearPlane = true;
                continue;
            }
            inFront = true;
            float screenX = CLIP.x / CLIP.w * 0.5f + 0.5f;
            float screenY = CLIP.y / CLIP.w * 0.5f + 0.5f;
            left = Math.min(left, screenX);
            bottom = Math.min(bottom, screenY);
            right = Math.max(right, screenX);
            top = Math.max(top, screenY);
        }
        if (!inFront) return null;
        if (nearPlane) return new Vector4f(0, 0, 1, 1);
        if (left >= 1f || bottom >= 1f || right <= 0f || top <= 0f) return null;
        return new Vector4f(left, bottom, right, top);
    }

    static void close() {
        if (uniforms != null) uniforms.close();
        uniforms = null;
        if (scene != null) scene.destroyBuffers();
        scene = null;
    }
}
