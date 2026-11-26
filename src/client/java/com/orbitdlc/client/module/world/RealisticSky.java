package com.orbitdlc.client.module.world;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.orbitdlc.OrbitDLC;
import com.orbitdlc.client.module.Category;
import com.orbitdlc.client.module.Module;
import com.orbitdlc.client.ui.ModuleSettings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.level.SkyRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.dimension.DimensionType;
import org.joml.Matrix4f;
import org.lwjgl.system.MemoryStack;

import java.util.Optional;

public final class RealisticSky extends Module {
    public static final RealisticSky INSTANCE = new RealisticSky();
    private static final int SKY_BYTES = 112;
    private static final RenderPipeline SKY = RenderPipelines.register(RenderPipeline.builder()
            .withLocation(OrbitDLC.id("pipeline/realistic_sky"))
            .withVertexShader(OrbitDLC.id("core/wet_world"))
            .withFragmentShader(OrbitDLC.id("core/realistic_sky"))
            .withBindGroupLayout(BindGroupLayout.builder().withUniform("Atmosphere", UniformType.UNIFORM_BUFFER).build())
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
            .withColorTargetState(ColorTargetState.DEFAULT).withCull(false).build());
    private final Matrix4f inverse = new Matrix4f();
    private GpuBuffer skyData;
    private int haze = 35;
    private int glow = 75;
    private int stars = 65;
    boolean precipitation = true;
    int rain = 65;
    int rainLength = 100;
    int snow = 68;
    int snowSize = 100;
    int wind = 42;

    private RealisticSky() { super("realistic_sky", Category.VISUALS); }

    @Override public String description() {
        return "Atmospheric daylight, sunsets, moon phases, and world-space rain and snow.";
    }

    public static boolean render(SkyRenderState sky, RenderTarget target) {
        return INSTANCE.draw(sky, target);
    }

    private boolean draw(SkyRenderState sky, RenderTarget target) {
        if (!isEnabled() || sky.skybox != DimensionType.Skybox.OVERWORLD || target.getColorTextureView() == null) return false;
        var camera = Minecraft.getInstance().gameRenderer.mainCamera();
        var device = RenderSystem.getDevice();
        try (var stack = MemoryStack.stackPush()) {
            if (skyData == null) {
                skyData = device.createBuffer(() -> "RealisticSky atmosphere", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, SKY_BYTES);
            }
            var data = stack.malloc(SKY_BYTES);
            camera.getViewRotationProjectionMatrix(inverse).invert().get(0, data);
            data.position(64);
            data.putFloat(-(float) Math.sin(sky.sunAngle)).putFloat((float) Math.cos(sky.sunAngle))
                    .putFloat(sky.rainBrightness).putFloat(haze / 100f);
            data.putFloat(-(float) Math.sin(sky.moonAngle)).putFloat((float) Math.cos(sky.moonAngle))
                    .putFloat(sky.moonPhase == null ? 0f : sky.moonPhase.index() / 8f).putFloat(glow / 100f);
            data.putFloat(sky.starAngle).putFloat(stars / 100f)
                    .putFloat(0f)
                    .putFloat(sky.shouldRenderDarkDisc ? 1f : 0f).flip();
            var encoder = device.createCommandEncoder();
            encoder.writeToBuffer(skyData.slice(), data);
            try (var pass = encoder.createRenderPass(() -> "RealisticSky atmosphere", target.getColorTextureView(), Optional.empty())) {
                pass.setPipeline(RenderSystem.getCompiledPipeline(SKY));
                pass.setUniform("Atmosphere", skyData);
                pass.draw(3, 1, 0, 0);
            }
            return true;
        } catch (RuntimeException error) {
            OrbitDLC.LOGGER.warn("RealisticSky could not render", error);
            setEnabled(false);
            return false;
        }
    }

    @Override protected void onDisable() { close(); }

    public void close() {
        if (skyData != null) skyData.close();
        skyData = null;
        RealisticWeather.close();
    }

    @Override public JsonObject saveSettings() {
        var json = super.saveSettings();
        json.addProperty("haze", haze);
        json.addProperty("glow", glow);
        json.addProperty("stars", stars);
        json.addProperty("precipitation", precipitation);
        json.addProperty("rain", rain);
        json.addProperty("rainLength", rainLength);
        json.addProperty("snow", snow);
        json.addProperty("snowSize", snowSize);
        json.addProperty("wind", wind);
        return json;
    }

    @Override public void loadSettings(JsonObject json) {
        haze = setting(json, "haze", 35, 0, 100);
        glow = setting(json, "glow", 75, 0, 150);
        stars = setting(json, "stars", 65, 0, 150);
        precipitation = !json.has("precipitation") || json.get("precipitation").getAsBoolean();
        rain = setting(json, "rain", 65, 0, 100);
        rainLength = setting(json, "rainLength", 100, 40, 180);
        snow = setting(json, "snow", 68, 0, 100);
        snowSize = setting(json, "snowSize", 100, 45, 180);
        wind = setting(json, "wind", 42, 0, 100);
    }

    private static int setting(JsonObject json, String key, int fallback, int min, int max) {
        return json.has(key) ? Math.clamp(json.get(key).getAsInt(), min, max) : fallback;
    }

    public ModuleSettings settings(Screen parent) {
        return new ModuleSettings("RealisticSky", parent) {
            @Override protected void init() {
                slider("Atmospheric haze", "%", 0, 0, 100, () -> haze, v -> haze = v);
                slider("Sun glow", "%", 22, 0, 150, () -> glow, v -> glow = v);
                slider("Night stars", "%", 44, 0, 150, () -> stars, v -> stars = v);
                chip(weatherLabel(), 3, button -> {
                    precipitation = !precipitation;
                    if (precipitation) RealisticWeather.retry();
                    button.setMessage(Component.literal(weatherLabel()));
                });
                slider("Rain density", "%", 96, 0, 100, () -> rain, v -> rain = v);
                slider("Rain streak length", "%", 118, 40, 180, () -> rainLength, v -> rainLength = v);
                slider("Snow density", "%", 140, 0, 100, () -> snow, v -> snow = v);
                slider("Snowflake size", "%", 162, 45, 180, () -> snowSize, v -> snowSize = v);
                slider("Weather wind", "%", 184, 0, 100, () -> wind, v -> wind = v);
            }
        };
    }

    private String weatherLabel() { return precipitation ? "Weather · Realistic" : "Weather · Vanilla"; }
}
