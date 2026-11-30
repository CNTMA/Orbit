package com.orbitdlc.client.module.world;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.pipeline.*;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.orbitdlc.OrbitDLC;
import com.orbitdlc.client.module.Category;
import com.orbitdlc.client.module.Module;
import com.orbitdlc.client.ui.ModuleSettings;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.level.dimension.DimensionType;
import org.joml.Matrix4f;
import org.lwjgl.system.MemoryStack;

import java.util.Optional;

public final class Clouds extends Module {
    public static final Clouds INSTANCE = new Clouds();
    private static final int UNIFORM_BYTES = 128;
    private static final RenderPipeline VOLUME = pipeline("clouds_volume", depthInputs().build(), ColorTargetState.DEFAULT);
    private static final RenderPipeline COMPOSITE = pipeline("clouds_composite",
            depthInputs().withUniform("CloudSampler", UniformType.COMBINED_IMAGE_SAMPLER).build(),
            new ColorTargetState(BlendFunction.TRANSLUCENT));

    private enum Quality {
        FAST("Fast", 4, 24), HIGH("High", 3, 42), ULTRA("Ultra", 2, 56);

        private final String label;
        private final int divisor;
        private final int steps;

        Quality(String label, int divisor, int steps) {
            this.label = label;
            this.divisor = divisor;
            this.steps = steps;
        }
    }

    private final Matrix4f inverse = new Matrix4f();
    private GpuBuffer uniforms;
    private TextureTarget volume;
    private int height = 163;
    private int thickness = 62;
    private int coverage = 55;
    private int density = 70;
    private int wind = 40;
    private Quality quality = Quality.HIGH;
    private double windDistance;
    private long previousFrame;

    private Clouds() { super("clouds", Category.VISUALS); }

    @Override public String description() {
        return "Volumetric clouds with drifting formations, sunlit edges and weather-dependent lighting.";
    }

    private static BindGroupLayout.Builder depthInputs() {
        return BindGroupLayout.builder()
                .withUniform("DepthSampler", UniformType.COMBINED_IMAGE_SAMPLER)
                .withUniform("CloudUniforms", UniformType.UNIFORM_BUFFER);
    }

    private static RenderPipeline pipeline(String name, BindGroupLayout layout, ColorTargetState color) {
        return RenderPipelines.register(RenderPipeline.builder()
                .withLocation(OrbitDLC.id("pipeline/" + name))
                .withVertexShader(OrbitDLC.id("core/wet_world"))
                .withFragmentShader(OrbitDLC.id("core/" + name))
                .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
                .withColorTargetState(color)
                .withCull(false).withBindGroupLayout(layout).build());
    }

    public static boolean replacesVanilla() {
        var level = Minecraft.getInstance().level;
        return INSTANCE.isEnabled() && level != null && level.dimensionType().skybox() == DimensionType.Skybox.OVERWORLD;
    }

    public static void render(RenderTarget target, Camera camera) {
        if (replacesVanilla() && target.getDepthTextureView() != null && target.getColorTextureView() != null) {
            INSTANCE.draw(target, camera);
        }
    }

    private void draw(RenderTarget target, Camera camera) {
        var client = Minecraft.getInstance();
        var device = RenderSystem.getDevice();
        try (var stack = MemoryStack.stackPush()) {
            var format = target.getColorTexture().getFormat();
            if (volume != null && volume.getColorTexture().getFormat() != format) close();
            int w = Math.max(1, (target.width + quality.divisor - 1) / quality.divisor);
            int h = Math.max(1, (target.height + quality.divisor - 1) / quality.divisor);
            if (volume == null) volume = new TextureTarget("Clouds volume", w, h, format, null);
            else if (volume.width != w || volume.height != h) volume.resize(w, h);
            if (uniforms == null) {
                uniforms = device.createBuffer(() -> "Clouds uniforms", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, UNIFORM_BYTES);
            }

            long now = System.nanoTime();
            if (previousFrame != 0 && !client.isPaused()) {
                windDistance += Math.min((now - previousFrame) * 1e-9, 0.15) * wind * 0.10;
            }
            previousFrame = now;
            var position = camera.position();
            var level = client.level;
            float tick = client.getDeltaTracker().getGameTimeDeltaPartialTick(false);
            float angle = (float) Math.toRadians(camera.attributeProbe().getValue(EnvironmentAttributes.SUN_ANGLE, tick));
            float rain = level.getRainLevel(tick);
            float thunder = level.getThunderLevel(tick);
            var data = stack.malloc(UNIFORM_BYTES);
            camera.getViewRotationProjectionMatrix(inverse).invert().get(0, data);
            data.position(64);
            data.putFloat((float) ((position.x - windDistance) % 102_400.0)).putFloat((float) position.y)
                    .putFloat((float) ((position.z + windDistance * 0.46) % 102_400.0)).putFloat(height);
            data.putFloat(thickness).putFloat(coverage / 100f).putFloat(density / 100f).putFloat(quality.steps);
            data.putFloat(-(float) Math.sin(angle)).putFloat((float) Math.cos(angle)).putFloat(0f).putFloat(rain);
            data.putFloat(device.getDeviceInfo().isZZeroToOne() ? 1f : 0f)
                    .putFloat(thunder).putFloat(0f).putFloat(0f).flip();
            var encoder = device.createCommandEncoder();
            encoder.writeToBuffer(uniforms.slice(), data);
            var nearest = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
            try (var pass = encoder.createRenderPass(() -> "March volumetric clouds", volume.getColorTextureView(), Optional.empty())) {
                pass.setPipeline(RenderSystem.getCompiledPipeline(VOLUME));
                pass.setUniform("DepthSampler", target.getDepthTextureView(), nearest);
                pass.setUniform("CloudUniforms", uniforms);
                pass.draw(3, 1, 0, 0);
            }
            try (var pass = encoder.createRenderPass(() -> "Composite volumetric clouds", target.getColorTextureView(), Optional.empty())) {
                pass.setPipeline(RenderSystem.getCompiledPipeline(COMPOSITE));
                pass.setUniform("DepthSampler", target.getDepthTextureView(), nearest);
                pass.setUniform("CloudSampler", volume.getColorTextureView(), nearest);
                pass.setUniform("CloudUniforms", uniforms);
                pass.draw(3, 1, 0, 0);
            }
        } catch (RuntimeException error) {
            OrbitDLC.LOGGER.warn("Clouds could not render", error);
            setEnabled(false);
        }
    }

    @Override protected void onDisable() { close(); }

    public void close() {
        previousFrame = 0;
        if (volume != null) volume.destroyBuffers();
        if (uniforms != null) uniforms.close();
        volume = null;
        uniforms = null;
    }

    @Override public JsonObject saveSettings() {
        var settings = super.saveSettings();
        settings.addProperty("height", height);
        settings.addProperty("thickness", thickness);
        settings.addProperty("coverage", coverage);
        settings.addProperty("density", density);
        settings.addProperty("wind", wind);
        settings.addProperty("quality", quality.name());
        return settings;
    }

    @Override public void loadSettings(JsonObject settings) {
        height = setting(settings, "height", 163, 80, 310);
        thickness = setting(settings, "thickness", 62, 24, 120);
        coverage = setting(settings, "coverage", 55, 10, 95);
        density = setting(settings, "density", 70, 25, 100);
        wind = setting(settings, "wind", 40, 0, 100);
        quality = settings.has("quality") ? Quality.valueOf(settings.get("quality").getAsString()) : Quality.HIGH;
    }

    private static int setting(JsonObject settings, String name, int fallback, int min, int max) {
        return settings.has(name) ? Math.clamp(settings.get(name).getAsInt(), min, max) : fallback;
    }

    public ModuleSettings settings(Screen parent) {
        return new ModuleSettings("Clouds", parent) {
            @Override protected void init() {
                chip("Quality · " + quality.label, 5, button -> {
                    var levels = Quality.values();
                    quality = levels[(quality.ordinal() + 1) % levels.length];
                    button.setMessage(Component.literal("Quality · " + quality.label));
                });
                slider("Base height", " Y", 0, 80, 310, () -> height, value -> height = value);
                slider("Thickness", " blocks", 24, 24, 120, () -> thickness, value -> thickness = value);
                slider("Coverage", "%", 48, 10, 95, () -> coverage, value -> coverage = value);
                slider("Density", "%", 72, 25, 100, () -> density, value -> density = value);
                slider("Wind", "%", 96, 0, 100, () -> wind, value -> wind = value);
            }
        };
    }
}
