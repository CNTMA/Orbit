package com.orbitdlc.client.module.world;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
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

import java.awt.Color;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

public final class Nebula extends Module {
    public static final Nebula INSTANCE = new Nebula();
    private static final int UNIFORM_BYTES = 176;
    private static final RenderPipeline PIPELINE = RenderPipelines.register(RenderPipeline.builder()
            .withLocation(OrbitDLC.id("pipeline/nebula"))
            .withVertexShader(OrbitDLC.id("core/wet_world"))
            .withFragmentShader(OrbitDLC.id("core/nebula"))
            .withBindGroupLayout(BindGroupLayout.builder().withUniform("Aurora", UniformType.UNIFORM_BUFFER).build())
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
            .withColorTargetState(new ColorTargetState(BlendFunction.ADDITIVE)).withCull(false).build());

    private enum Palette {
        BOREAL(0x39FFAB, 0x36ABF9, 0xCD61F8),
        POLAR(0x70FFE7, 0x6594FF, 0xA7BCFF),
        MAGENTA(0xFF8A8E, 0xEA55CD, 0x7168F6);
        final int[] colors;
        Palette(int... colors) { this.colors = colors; }
    }

    private final Matrix4f inverse = new Matrix4f();
    private final int[] colors = Palette.BOREAL.colors.clone();
    private GpuBuffer uniforms;
    private long previousFrame;
    private float time;

    private int brightness = 105;
    private int glow = 60;
    private int speed = 45;
    private int baseHeight = 176;
    private int curtainHeight = 240;
    private int distance = 390;
    private int folds = 78;
    private int detail = 68;
    private int layers = 3;
    private int heading = 0;
    private boolean nightOnly = true;
    private boolean weatherDimming = true;

    private Nebula() { super("nebula", Category.VISUALS); }

    @Override public String description() {
        return "Layered 3D aurora curtains with animated folds and a customizable three-color gradient.";
    }

    public void render(SkyRenderState sky, RenderTarget target) {
        if (!isEnabled() || brightness == 0 || sky.skybox != DimensionType.Skybox.OVERWORLD
                || target.getColorTextureView() == null) return;
        float sun = (float) Math.cos(sky.sunAngle);
        float night = 1f - smoothstep(-.32f, -.08f, sun);
        float visibility = nightOnly ? night : .60f + .40f * night;
        if (weatherDimming) visibility *= .16f + .84f * sky.rainBrightness;
        if (visibility <= .001f) return;

        var client = Minecraft.getInstance();
        var camera = client.gameRenderer.mainCamera();
        var device = RenderSystem.getDevice();
        long now = System.nanoTime();
        if (previousFrame != 0 && !client.isPaused()) {
            time += (float) Math.min((now - previousFrame) * 1e-9, .12) * speed / 45f;
        }
        previousFrame = now;

        try (var stack = MemoryStack.stackPush()) {
            if (uniforms == null) {
                uniforms = device.createBuffer(() -> "Nebula aurora", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, UNIFORM_BYTES);
            }
            var position = camera.position();
            double bearing = Math.toRadians(heading);
            float northX = (float) Math.sin(bearing);
            float northZ = -(float) Math.cos(bearing);
            var data = stack.malloc(UNIFORM_BYTES);
            camera.getViewRotationProjectionMatrix(inverse).invert().get(0, data);
            data.position(64);
            data.putFloat(northX).putFloat(northZ).putFloat(time).putFloat(visibility);
            data.putFloat((float) ((position.x * -northZ + position.z * northX) % 8192.0))
                    .putFloat((float) position.y).putFloat(baseHeight).putFloat(curtainHeight);
            data.putFloat(distance).putFloat(folds / 100f).putFloat(detail / 100f).putFloat(layers);
            data.putFloat(brightness / 100f).putFloat(glow / 100f).putFloat(0f).putFloat(0f);
            for (int color : colors) writeColor(data, color);
            data.flip();

            var encoder = device.createCommandEncoder();
            encoder.writeToBuffer(uniforms.slice(), data);
            try (var pass = encoder.createRenderPass(() -> "Nebula aurora curtains", target.getColorTextureView(), Optional.empty())) {
                pass.setPipeline(RenderSystem.getCompiledPipeline(PIPELINE));
                pass.setUniform("Aurora", uniforms);
                pass.draw(3, 1, 0, 0);
            }
        } catch (RuntimeException error) {
            OrbitDLC.LOGGER.warn("Nebula could not render", error);
            setEnabled(false);
        }
    }

    private static void writeColor(ByteBuffer data, int color) {
        data.putFloat((color >> 16 & 255) / 255f).putFloat((color >> 8 & 255) / 255f)
                .putFloat((color & 255) / 255f).putFloat(0f);
    }

    private static float smoothstep(float start, float end, float value) {
        float t = Math.clamp((value - start) / (end - start), 0f, 1f);
        return t * t * (3f - 2f * t);
    }

    @Override protected void onDisable() { close(); }

    public void close() {
        previousFrame = 0;
        if (uniforms != null) uniforms.close();
        uniforms = null;
    }

    @Override public JsonObject saveSettings() {
        var json = super.saveSettings();
        json.addProperty("brightness", brightness);
        json.addProperty("glow", glow);
        json.addProperty("speed", speed);
        json.addProperty("baseHeight", baseHeight);
        json.addProperty("curtainHeight", curtainHeight);
        json.addProperty("distance", distance);
        json.addProperty("folds", folds);
        json.addProperty("detail", detail);
        json.addProperty("layers", layers);
        json.addProperty("heading", heading);
        json.addProperty("nightOnly", nightOnly);
        json.addProperty("weatherDimming", weatherDimming);
        for (int i = 0; i < colors.length; i++) json.addProperty("color" + i, colors[i]);
        return json;
    }

    @Override public void loadSettings(JsonObject json) {
        brightness = number(json, "brightness", 105, 0, 180);
        glow = number(json, "glow", 60, 0, 100);
        speed = number(json, "speed", 45, 0, 125);
        baseHeight = number(json, "baseHeight", 176, 100, 400);
        curtainHeight = number(json, "curtainHeight", 240, 60, 430);
        distance = number(json, "distance", 390, 200, 900);
        folds = number(json, "folds", 78, 0, 100);
        detail = number(json, "detail", 68, 0, 100);
        layers = number(json, "layers", 3, 1, 4);
        heading = number(json, "heading", 0, 0, 359);
        nightOnly = !json.has("nightOnly") || json.get("nightOnly").getAsBoolean();
        weatherDimming = !json.has("weatherDimming") || json.get("weatherDimming").getAsBoolean();
        for (int i = 0; i < colors.length; i++) {
            colors[i] = number(json, "color" + i, Palette.BOREAL.colors[i], 0, 0xFFFFFF);
        }
    }

    private static int number(JsonObject json, String key, int fallback, int min, int max) {
        return json.has(key) ? Math.clamp(json.get(key).getAsInt(), min, max) : fallback;
    }

    public ModuleSettings settings(Screen parent) {
        return new ModuleSettings("Nebula", parent) {
            private final Palette[] presets = Palette.values();
            private final float[][] channels = new float[colors.length][3];
            private int stop;

            @Override protected void init() {
                readColors();
                int y = choicesAt(List.of("Boreal", "Polar", "Magenta"),
                        index -> Arrays.equals(colors, presets[index].colors),
                        index -> {
                            System.arraycopy(presets[index].colors, 0, colors, 0, colors.length);
                            readColors();
                        }, 0);
                y = choicesAt(List.of("Base", "Middle", "Tips"), index -> index == stop, index -> stop = index, y);
                slider("Hue", "°", y, 0, 359, () -> value(0, 360), v -> change(0, v / 360f));
                slider("Saturation", "%", y + 22, 0, 100, () -> value(1, 100), v -> change(1, v / 100f));
                slider("Color light", "%", y + 44, 0, 100, () -> value(2, 100), v -> change(2, v / 100f));
                y += 70;
                toggleAt("Night only", y, () -> nightOnly, () -> nightOnly = !nightOnly);
                toggleAt("Dim in rain", y + 22, () -> weatherDimming, () -> weatherDimming = !weatherDimming);
                y += 46;
                slider("Brightness", "%", y, 0, 180, () -> brightness, v -> brightness = v);
                slider("Bloom", "%", y + 22, 0, 100, () -> glow, v -> glow = v);
                slider("Drift speed", "%", y + 44, 0, 125, () -> speed, v -> speed = v);
                slider("Base altitude", " Y", y + 66, 100, 400, () -> baseHeight, v -> baseHeight = v);
                slider("Curtain height", " m", y + 88, 60, 430, () -> curtainHeight, v -> curtainHeight = v);
                slider("Distance", " m", y + 110, 200, 900, () -> distance, v -> distance = v);
                slider("Folds", "%", y + 132, 0, 100, () -> folds, v -> folds = v);
                slider("Filaments", "%", y + 154, 0, 100, () -> detail, v -> detail = v);
                slider("Layers", "", y + 176, 1, 4, () -> layers, v -> layers = v);
                slider("Heading", "°", y + 198, 0, 359, () -> heading, v -> heading = v);
            }

            private void readColors() {
                for (int i = 0; i < colors.length; i++) {
                    int rgb = colors[i];
                    Color.RGBtoHSB(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, channels[i]);
                }
            }

            private int value(int channel, int range) {
                return Math.min(channel == 0 ? 359 : range, Math.round(channels[stop][channel] * range));
            }

            private void change(int channel, float value) {
                var color = channels[stop];
                color[channel] = value;
                colors[stop] = Color.HSBtoRGB(color[0], color[1], color[2]) & 0xFFFFFF;
            }
        };
    }
}
