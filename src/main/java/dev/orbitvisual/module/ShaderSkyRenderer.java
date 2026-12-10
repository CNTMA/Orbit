package dev.orbitvisual.module;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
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
import dev.orbitvisual.module.ShaderSkyModule.Preset;
import dev.orbitvisual.module.ShaderSkyModule.Slider;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.material.FogType;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.Optional;

public final class ShaderSkyRenderer {
    private static final String UNIFORMS = "SkyFx";
    private static final int UNIFORM_BYTES = 144;
    private static final RenderStateDataKey<Float> THUNDER = RenderStateDataKey.create(() -> "Orbit overworld sky weather");
    private static final ColorTargetState BLEND = new ColorTargetState(BlendFunction.TRANSLUCENT);
    private static final RenderPipeline PIPELINE = skyPipeline("shader_sky", BLEND);
    private static final RenderPipeline REDUCED = skyPipeline("shader_sky_reduced", ColorTargetState.DEFAULT);
    private static final RenderPipeline UPSAMPLE = RenderPipelinesAccess.orbitvisual$register(RenderPipeline.builder()
            .withLocation(OrbitVisual.id("pipeline/shader_sky_upsample"))
            .withVertexShader("core/screenquad").withFragmentShader("core/blit_screen")
            .withBindGroupLayout(BindGroupLayout.builder().withUniform("InSampler", UniformType.COMBINED_IMAGE_SAMPLER).build())
            .withColorTargetState(BLEND)
            .withCull(false).withPrimitiveTopology(PrimitiveTopology.TRIANGLES).build());

    private static TextureTarget reducedSky;
    private static final Matrix4f VIEW_TO_WORLD = new Matrix4f();
    private static final Vector3f HORIZON = new Vector3f();
    private static final Vector3f NEXT_HORIZON = new Vector3f();
    private static Preset previousPreset, currentPreset;
    private static float blend;
    private static long changedAt, lastFrame;
    private static double phase, windPhase;

    private ShaderSkyRenderer() {}

    private static RenderPipeline skyPipeline(String name, ColorTargetState color) {
        return RenderPipelinesAccess.orbitvisual$register(RenderPipeline.builder()
                .withLocation(OrbitVisual.id("pipeline/" + name))
                .withVertexShader(OrbitVisual.id("core/shader_sky"))
                .withFragmentShader(OrbitVisual.id("core/shader_sky"))
                .withBindGroupLayout(BindGroupLayouts.PROJECTION)
                .withBindGroupLayout(BindGroupLayout.builder().withUniform(UNIFORMS, UniformType.UNIFORM_BUFFER).build())
                .withColorTargetState(color).withCull(false).withPrimitiveTopology(PrimitiveTopology.TRIANGLES).build());
    }

    public static void initialize() {
        LevelExtractionEvents.END_EXTRACTION.register(context -> {
            var state = context.levelState();
            var module = OrbitVisual.shaderSky();
            Float thunder = null;
            if (module.enabled() && module.value(Slider.STRENGTH) > 0
                    && context.level().dimensionType().skybox() == DimensionType.Skybox.OVERWORLD) {
                thunder = context.level().getThunderLevel(state.worldPartialTicks);
            }
            state.setData(THUNDER, thunder);
        });
    }

    public static boolean requestsSkyPass(LevelRenderState state) {
        var camera = state.cameraRenderState;
        var module = OrbitVisual.shaderSky();
        return state.getData(THUNDER) != null && module.enabled() && module.value(Slider.STRENGTH) > 0
                && camera.initialized
                && (camera.fogType == FogType.NONE || camera.fogType == FogType.ATMOSPHERIC)
                && !camera.entityRenderState.doesMobEffectBlockSky && RenderSystem.getCompiledPipelineNullable(PIPELINE) != null;
    }

    public static boolean active(LevelRenderState state) {
        return state.skyRenderState.skybox == DimensionType.Skybox.OVERWORLD && requestsSkyPass(state);
    }

    /** Prepare the shared horizon before vanilla uploads atmospheric fog and clears the world target. */
    public static Vector4f prepareHorizon(LevelRenderState world, Vector4f vanilla) {
        var module = OrbitVisual.shaderSky();
        long now = System.nanoTime();
        double delta = (now - lastFrame) * 1.0e-9;
        if (module.animated() && lastFrame != 0 && delta < 0.5) {
            phase += delta;
            windPhase += delta * portion(module, Slider.WIND);
        }
        lastFrame = now;
        Preset selected = module.preset();
        if (selected != currentPreset) {
            previousPreset = currentPreset == null ? selected : currentPreset;
            currentPreset = selected;
            changedAt = now;
        }
        blend = Mth.clamp((now - changedAt) / 400_000_000f, 0, 1);
        blend = blend * blend * (3 - 2 * blend);
        if (blend >= 1) previousPreset = currentPreset;
        double azimuth = Math.toRadians(world.cameraRenderState.yRot + module.value(Slider.ANGLE));
        float facing = (float) (-Math.sin(azimuth) * 0.34 + Math.cos(azimuth) * 0.93);
        float sunlight = (float) Math.pow(Mth.clamp(0.5f + 0.5f * facing, 0, 1), 2.6);
        horizon(previousPreset, sunlight, HORIZON);
        if (previousPreset != currentPreset) HORIZON.lerp(horizon(currentPreset, sunlight, NEXT_HORIZON), blend);
        float wet = (1 - world.skyRenderState.rainBrightness) * 0.22f + world.getData(THUNDER) * 0.29f;
        float gray = HORIZON.dot(0.2126f, 0.7152f, 0.0722f);
        HORIZON.lerp(NEXT_HORIZON.set(gray * 0.73f, gray * 0.78f, gray * 0.85f), wet);
        gray = HORIZON.dot(0.2126f, 0.7152f, 0.0722f);
        float saturation = portion(module, Slider.SATURATION);
        float brightness = portion(module, Slider.BRIGHTNESS);
        var color = new Vector4f(
                Mth.clamp(Mth.lerp(saturation, gray, HORIZON.x) * brightness, 0, 1),
                Mth.clamp(Mth.lerp(saturation, gray, HORIZON.y) * brightness, 0, 1),
                Mth.clamp(Mth.lerp(saturation, gray, HORIZON.z) * brightness, 0, 1), vanilla.w);
        return vanilla.lerp(color, portion(module, Slider.STRENGTH), color);
    }

    private static Vector3f horizon(Preset preset, float sun, Vector3f out) {
        return switch (preset) {
            case CAUSTICS -> out.set(0.32f, 0.75f, 0.77f);
            case SUNSET -> out.set(0.78f + 0.18f * sun, 0.48f + 0.15f * sun, 0.54f - 0.14f * sun);
            case NIGHT -> out.set(0.113f, 0.166f, 0.26f);
            case WINTER -> out.set(0.91f, 0.87f, 0.84f);
            case SUMMER_2016 -> out.set(0.74f, 0.85f, 0.91f);
            case AURORA -> out.set(0.055f, 0.15f, 0.19f);
            case NEBULA -> out.set(0.10f, 0.067f, 0.155f);
            case STORM -> out.set(0.47f, 0.53f, 0.58f);
            case SILK -> out.set(0.23f, 0.25f, 0.39f);
        };
    }

    static float reflectedLighting(Vector3f sky, Vector3f direction, float daylight) {
        if (currentPreset == null) return daylight;
        var module = OrbitVisual.shaderSky();
        float strength = portion(module, Slider.STRENGTH);
        Vector3f tint = zenith(previousPreset).lerp(zenith(currentPreset), blend);
        float luminance = tint.dot(0.2126f, 0.7152f, 0.0722f);
        tint = new Vector3f(luminance).lerp(tint, portion(module, Slider.SATURATION)).mul(portion(module, Slider.BRIGHTNESS));
        sky.lerp(tint, strength);
        Vector4f light = celestial(previousPreset).lerp(celestial(currentPreset), blend);
        Vector3f customDirection = new Vector3f(light.x, light.y, light.z).normalize()
                .rotateY((float) Math.toRadians(module.value(Slider.ANGLE)));
        direction.lerp(customDirection, strength).normalize();
        return Mth.lerp(strength, daylight, module.celestial() ? light.w * portion(module, Slider.BRIGHTNESS) : 0);
    }

    private static Vector3f zenith(Preset preset) {
        int tint = preset.zenith;
        return new Vector3f(tint >> 16 & 255, tint >> 8 & 255, tint & 255).div(255);
    }

    // Positions of the sun, moon and stellar core used by the procedural sky designs.
    private static Vector4f celestial(Preset preset) {
        return switch (preset) {
            case CAUSTICS -> new Vector4f(0.40f, 0.71f, 0.84f, 0.82f);
            case SUNSET -> new Vector4f(0.34f, 0.115f, 0.93f, 0.64f);
            case NIGHT -> new Vector4f(0.38f, 0.46f, 0.81f, 0.19f);
            case WINTER -> new Vector4f(0.31f, 0.29f, 0.91f, 0.80f);
            case SUMMER_2016 -> new Vector4f(0.43f, 0.76f, 0.87f, 0.98f);
            case AURORA -> new Vector4f(-0.67f, 0.49f, 0.48f, 0.15f);
            case NEBULA -> new Vector4f(0.22f, 0.47f, 0.79f, 0.28f);
            case STORM -> new Vector4f(-0.28f, 0.13f, 0.95f, 0.33f);
            case SILK -> new Vector4f(0.46f, 0.39f, 0.80f, 0.16f);
        };
    }

    public static void draw(RenderTarget target, LevelRenderState world) {
        var module = OrbitVisual.shaderSky();
        var sky = world.skyRenderState;
        var device = RenderSystem.getDevice();
        var encoder = device.createCommandEncoder();
        int alignment = device.getDeviceInfo().limits().minUniformOffsetAlignment();
        GpuBufferSlice uniforms;
        try (var mapped = encoder.transientMemory().allocateGpuMapped(UNIFORM_BYTES, alignment, GpuBuffer.USAGE_UNIFORM)) {
            var viewToWorld = world.cameraRenderState.viewRotationMatrix.invert(VIEW_TO_WORLD);
            Std140Builder.intoBuffer(mapped.data()).putMat4f(viewToWorld)
                    .putVec4(previousPreset.ordinal(), currentPreset.ordinal(), blend, portion(module, Slider.STRENGTH))
                    .putVec4(portion(module, Slider.BRIGHTNESS), portion(module, Slider.SATURATION),
                            portion(module, Slider.CLOUDS), (float) windPhase)
                    .putVec4((float) phase, portion(module, Slider.STARS), portion(module, Slider.DETAIL),
                            (float) Math.toRadians(module.value(Slider.ANGLE)))
                    .putVec4(module.celestial() ? 1 : 0, 1 - sky.rainBrightness, world.getData(THUNDER),
                            Mth.frac(sky.sunAngle / Mth.TWO_PI))
                    .putVec4(HORIZON.x, HORIZON.y, HORIZON.z, 1);
            uniforms = mapped.slice();
        }
        boolean reduce = OrbitVisual.fastGraphics() && RenderSystem.getCompiledPipelineNullable(REDUCED) != null
                && RenderSystem.getCompiledPipelineNullable(UPSAMPLE) != null;
        if (reduce) {
            // Stars are narrow enough to need a finer sampling grid than the cloud and atmosphere fields.
            int scale = currentPreset.hasStars() || previousPreset.hasStars() ? 3 : 2;
            int w = Math.max(1, (target.width * scale + 3) / 4);
            int h = Math.max(1, (target.height * scale + 3) / 4);
            if (reducedSky == null) reducedSky = new TextureTarget("Orbit reduced sky", w, h, GpuFormat.RGBA8_UNORM, null);
            else if (reducedSky.width != w || reducedSky.height != h) reducedSky.resize(w, h);
        } else if (reducedSky != null) close();
        RenderTarget skyTarget = reduce ? reducedSky : target;
        try (var pass = encoder.createRenderPass(() -> "Orbit ShaderSky", skyTarget.getColorTextureView(), Optional.empty())) {
            pass.setPipeline(RenderSystem.getCompiledPipeline(reduce ? REDUCED : PIPELINE));
            pass.setUniform("Projection", RenderSystem.getProjectionMatrixBuffer());
            pass.setUniform(UNIFORMS, uniforms);
            pass.draw(3, 1, 0, 0);
        }
        if (reduce) {
            try (var pass = encoder.createRenderPass(() -> "Orbit sky upsample", target.getColorTextureView(), Optional.empty())) {
                pass.setPipeline(RenderSystem.getCompiledPipeline(UPSAMPLE));
                pass.setUniform("InSampler", reducedSky.getColorTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
                pass.draw(3, 1, 0, 0);
            }
        }
    }

    public static void close() {
        if (reducedSky != null) reducedSky.destroyBuffers();
        reducedSky = null;
    }

    private static float portion(ShaderSkyModule module, Slider slider) {
        return module.value(slider) * 0.01f;
    }
}
