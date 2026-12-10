package dev.orbitvisual.module;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import dev.orbitvisual.OrbitVisual;
import dev.orbitvisual.mixin.RenderPipelinesAccess;
import dev.orbitvisual.module.ShaderHandsModule.Slider;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector4f;

import java.util.Optional;

public final class ShaderHandsRenderer {
    private static final String UNIFORMS = "HandsFx";
    private static final int UNIFORM_BYTES = 80;
    private static final Vector4f TRANSPARENT = new Vector4f(0, 0, 0, 0);
    private static final RenderPipeline FLAME = pipeline("hand_flame", ColorTargetState.DEFAULT);
    private static final RenderPipeline COMPOSITE = pipeline("hand_composite", new ColorTargetState(BlendFunction.TRANSLUCENT));
    private static TextureTarget hands, previousHeat, nextHeat;
    private static boolean capturing;
    private static long lastFrame;
    private static double phase;
    private static float lastYaw, lastPitch;
    private static float cameraLagX, cameraLagY, radialLag;
    private static Vec3 lastPosition = Vec3.ZERO;

    private ShaderHandsRenderer() {}

    public static void initialize() {
        // Register both pipelines for the initial shader reload.
    }

    private static RenderPipeline pipeline(String name, ColorTargetState color) {
        return RenderPipelinesAccess.orbitvisual$register(RenderPipeline.builder()
                .withLocation(OrbitVisual.id("pipeline/" + name))
                .withVertexShader("core/screenquad")
                .withFragmentShader(OrbitVisual.id("core/" + name))
                .withBindGroupLayout(BindGroupLayouts.SAMPLER0_SAMPLER1)
                .withBindGroupLayout(BindGroupLayout.builder().withUniform(UNIFORMS, UniformType.UNIFORM_BUFFER).build())
                .withColorTargetState(color).withCull(false).withPrimitiveTopology(PrimitiveTopology.TRIANGLES).build());
    }

    /** Called only when vanilla actually submits its first-person hand pass. */
    public static GpuTextureView handAttachment(RenderTarget target, GpuTextureView original) {
        ShaderHandsModule module = OrbitVisual.shaderHands();
        if (module == null || !module.enabled() || target.width < 1 || target.height < 1
                || RenderSystem.getCompiledPipelineNullable(FLAME) == null
                || RenderSystem.getCompiledPipelineNullable(COMPOSITE) == null) return original;
        if (hands == null || hands.width != target.width || hands.height != target.height) {
            close();
            hands = new TextureTarget("Orbit first-person hands", target.width, target.height, GpuFormat.RGBA8_UNORM, null);
        }
        // Only the diffuse flame, wake and halo are filtered. The visible item and its outline stay full-size.
        int divisor = OrbitVisual.fastGraphics() ? (target.height >= 900 ? 5 : 4) : 3;
        int width = (target.width + divisor - 1) / divisor;
        int height = (target.height + divisor - 1) / divisor;
        if (previousHeat == null) {
            previousHeat = new TextureTarget("Orbit hand flame A", width, height, GpuFormat.RGBA8_UNORM, null);
            nextHeat = new TextureTarget("Orbit hand flame B", width, height, GpuFormat.RGBA8_UNORM, null);
        } else if (previousHeat.width != width || previousHeat.height != height) {
            previousHeat.resize(width, height);
            nextHeat.resize(width, height);
            lastFrame = 0;
        }
        RenderSystem.getDevice().createCommandEncoder().clearColorTexture(hands.getColorTexture(), TRANSPARENT);
        capturing = true;
        return hands.getColorTextureView();
    }

    public static void composite(RenderTarget target, CameraRenderState camera) {
        if (!capturing) {
            skippedFrame();
            return;
        }
        capturing = false;
        ShaderHandsModule module = OrbitVisual.shaderHands();
        var device = RenderSystem.getDevice();
        var encoder = device.createCommandEncoder();
        long now = System.nanoTime();
        float elapsed = (now - lastFrame) * 1.0e-9f;
        float yawDelta = Mth.wrapDegrees(camera.yRot - lastYaw);
        float pitchDelta = camera.xRot - lastPitch;
        boolean discontinuity = lastFrame == 0 || elapsed > 0.35f
                || camera.pos.distanceToSqr(lastPosition) > 16 || Math.abs(yawDelta) > 85 || Math.abs(pitchDelta) > 70;
        float dt = discontinuity ? 1f / 60 : Mth.clamp(elapsed, 0.0001f, 0.1f);
        float shiftX = 0, shiftY = 0, radialShift = 0;
        float trail = amount(module, Slider.TRAIL);
        float response = amount(module, Slider.RESPONSE);
        boolean cameraWake = module.cameraTrail() && response > 0 && trail > 0;
        if (discontinuity) {
            encoder.clearColorTexture(previousHeat.getColorTexture(), TRANSPARENT);
        }
        if (discontinuity || !cameraWake) {
            cameraLagX = cameraLagY = radialLag = 0;
        } else {
            double yaw = Math.toRadians(camera.yRot);
            double pitch = Math.toRadians(camera.xRot);
            double dx = camera.pos.x - lastPosition.x, dy = camera.pos.y - lastPosition.y, dz = camera.pos.z - lastPosition.z;
            double side = -Math.cos(yaw) * dx - Math.sin(yaw) * dz;
            double horizontalForward = -Math.sin(yaw) * dx + Math.cos(yaw) * dz;
            double forward = horizontalForward * Math.cos(pitch) - dy * Math.sin(pitch);
            double up = horizontalForward * Math.sin(pitch) + dy * Math.cos(pitch);
            // Screen-space motion of the old silhouette relative to the newly rendered hand.
            shiftX = Mth.clamp((float) (-Math.toRadians(yawDelta) * 0.8 - side * 0.055) * response, -0.10f, 0.10f);
            shiftY = Mth.clamp((float) (Math.toRadians(pitchDelta) * 1.1 - up * 0.085) * response, -0.13f, 0.13f);
            radialShift = Mth.clamp((float) forward * 0.16f * response, -0.08f, 0.08f);
            float retention = (float) Math.exp(-elapsed / (0.065 + 0.21 * trail));
            cameraLagX = Mth.clamp(cameraLagX * retention + shiftX, -0.19f, 0.19f);
            cameraLagY = Mth.clamp(cameraLagY * retention + shiftY, -0.19f, 0.19f);
            radialLag = Mth.clamp(radialLag * retention + radialShift, -0.14f, 0.14f);
        }
        lastFrame = now;
        lastPosition = camera.pos;
        lastYaw = camera.yRot;
        lastPitch = camera.xRot;
        float speed = amount(module, Slider.SPEED);
        phase = (phase + dt * speed) % 65536.0;
        int tint = module.renderedColor();
        int alignment = device.getDeviceInfo().limits().minUniformOffsetAlignment();
        GpuBufferSlice uniforms;
        try (var mapped = encoder.transientMemory().allocateGpuMapped(UNIFORM_BYTES, alignment, GpuBuffer.USAGE_UNIFORM)) {
            Std140Builder.intoBuffer(mapped.data())
                    .putVec4((float) phase, dt, shiftX, shiftY)
                    .putVec4(amount(module, Slider.HEIGHT), speed, amount(module, Slider.TURBULENCE),
                            cameraWake ? trail : 0)
                    .putVec4(amount(module, Slider.OUTLINE), amount(module, Slider.GLOW),
                            amount(module, Slider.FILL), module.flame() ? 1 : 0)
                    .putVec4((tint >> 16 & 255) / 255f, (tint >> 8 & 255) / 255f, (tint & 255) / 255f,
                            cameraWake ? 1 : 0)
                    .putVec4(radialShift, cameraLagX, cameraLagY, radialLag);
            uniforms = mapped.slice();
        }
        draw(encoder, FLAME, nextHeat, previousHeat, uniforms);
        draw(encoder, COMPOSITE, target, nextHeat, uniforms);
        TextureTarget swap = previousHeat;
        previousHeat = nextHeat;
        nextHeat = swap;
    }

    private static float amount(ShaderHandsModule module, Slider slider) {
        return module.value(slider) * 0.01f;
    }

    private static void draw(CommandEncoder encoder, RenderPipeline pipeline, RenderTarget output,
                             TextureTarget heatInput, GpuBufferSlice uniforms) {
        try (var pass = encoder.createRenderPass(() -> "Orbit shader hands", output.getColorTextureView(), Optional.empty())) {
            var sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
            pass.setPipeline(RenderSystem.getCompiledPipeline(pipeline));
            pass.setUniform("Sampler0", hands.getColorTextureView(), sampler);
            pass.setUniform("Sampler1", heatInput.getColorTextureView(), sampler);
            pass.setUniform(UNIFORMS, uniforms);
            pass.draw(3, 1, 0, 0);
        }
    }

    public static void skippedFrame() {
        lastFrame = 0;
        cameraLagX = cameraLagY = radialLag = 0;
        if (hands != null && !OrbitVisual.shaderHands().enabled()) close();
    }

    public static void close() {
        if (hands != null) hands.destroyBuffers();
        if (previousHeat != null) previousHeat.destroyBuffers();
        if (nextHeat != null) nextHeat.destroyBuffers();
        hands = previousHeat = nextHeat = null;
        capturing = false;
        lastFrame = 0;
        cameraLagX = cameraLagY = radialLag = 0;
    }
}
