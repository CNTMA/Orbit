package com.orbitdlc.client.module.world;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.pipeline.RenderTarget;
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
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.util.Mth;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.levelgen.Heightmap;
import org.joml.Matrix4f;
import org.lwjgl.system.MemoryStack;

import java.lang.ref.WeakReference;
import java.util.Optional;
import java.util.OptionalDouble;

public final class Snow extends Module {
    public static final Snow INSTANCE = new Snow();
    private static final int MAX_RADIUS = 25;
    private static final int MAX_COLUMNS = (MAX_RADIUS * 2 + 1) * (MAX_RADIUS * 2 + 1);
    private static final int FROST_BYTES = 112;
    private static final int FLAKE_HEADER = 128;
    private static final int FLAKE_BYTES = FLAKE_HEADER + ((MAX_COLUMNS + 3) / 4) * 16;
    private static final RenderPipeline FROST = RenderPipelines.register(RenderPipeline.builder()
            .withLocation(OrbitDLC.id("pipeline/snow_frost"))
            .withVertexShader(OrbitDLC.id("core/wet_world"))
            .withFragmentShader(OrbitDLC.id("core/snow_frost"))
            .withBindGroupLayout(BindGroupLayout.builder().withUniform("Frost", UniformType.UNIFORM_BUFFER)
                    .withUniform("DepthSampler", UniformType.COMBINED_IMAGE_SAMPLER).build())
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT)).withCull(false).build());
    private static final RenderPipeline FLAKES = RenderPipelines.register(RenderPipeline.builder()
            .withLocation(OrbitDLC.id("pipeline/snow_flakes"))
            .withVertexShader(OrbitDLC.id("core/snow_flakes"))
            .withFragmentShader(OrbitDLC.id("core/snow_flakes"))
            .withBindGroupLayout(BindGroupLayout.builder().withUniform("Flurries", UniformType.UNIFORM_BUFFER).build())
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withDepthStencilState(Optional.of(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false)))
            .withCull(false).build());

    private final Matrix4f matrix = new Matrix4f();
    private final float[] roofs = new float[MAX_COLUMNS];
    private WeakReference<ClientLevel> sampledLevel = new WeakReference<>(null);
    private int sampleX, sampleZ, sampleRadius;
    private long nextSample;
    private GpuBuffer frostData, flakeData;

    private boolean frost = true, snowfall = true, respectRoofs = true, weatherOnly;
    private int coverage = 76, walls = 42, crystals = 69, sparkle = 52, tint = 50, frostRange = 96;
    private int density = 66, size = 100, speed = 75, wind = 40, heading = 58, radius = 20;

    private Snow() { super("snow", Category.VISUALS); }

    @Override public String description() {
        return "Crystalline frost on world surfaces and drifting 3D snowfall.";
    }

    private boolean visible(ClientLevel level) {
        return isEnabled() && level != null && level.dimensionType().skybox() == DimensionType.Skybox.OVERWORLD;
    }

    public static boolean replacesWeather() {
        var client = Minecraft.getInstance();
        var level = client.level;
        if (!INSTANCE.visible(level) || !INSTANCE.snowfall || INSTANCE.density == 0) return false;
        var target = client.gameRenderer.mainRenderTarget();
        return target.getDepthTextureView() != null && target.getColorTextureView() != null
                && (!INSTANCE.weatherOnly || level.getRainLevel(1f) > .01f);
    }

    public void renderFrost(RenderTarget target, Camera camera) {
        var client = Minecraft.getInstance();
        if (!visible(client.level) || !frost || coverage == 0 || target.getColorTextureView() == null
                || target.getDepthTextureView() == null) return;
        var device = RenderSystem.getDevice();
        var pos = camera.position();
        float partial = client.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        float light = daylight(camera, partial);
        try (var stack = MemoryStack.stackPush()) {
            if (frostData == null) frostData = device.createBuffer(() -> "Snow frost",
                    GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, FROST_BYTES);
            var data = stack.malloc(FROST_BYTES);
            camera.getViewRotationProjectionMatrix(matrix).invert().get(0, data);
            data.position(64);
            data.putFloat((float) (pos.x % 2048)).putFloat((float) (pos.y % 2048)).putFloat((float) (pos.z % 2048))
                    .putFloat(device.getDeviceInfo().isZZeroToOne() ? 1f : 0f);
            data.putFloat(coverage / 100f).putFloat(walls / 100f).putFloat(crystals / 100f).putFloat(sparkle / 100f);
            data.putFloat(frostRange).putFloat(tint / 100f).putFloat(light).putFloat(0f).flip();
            var encoder = device.createCommandEncoder();
            encoder.writeToBuffer(frostData.slice(), data);
            try (var pass = encoder.createRenderPass(() -> "Snow crystalline frost",
                    target.getColorTextureView(), Optional.empty())) {
                pass.setPipeline(RenderSystem.getCompiledPipeline(FROST));
                pass.setUniform("Frost", frostData);
                pass.setUniform("DepthSampler", target.getDepthTextureView(),
                        RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
                pass.draw(3, 1, 0, 0);
            }
        } catch (RuntimeException error) {
            fail(error);
        }
    }

    public void renderFlakes(RenderTarget target, Camera camera) {
        if (!replacesWeather()) return;
        var client = Minecraft.getInstance();
        var level = client.level;
        var pos = camera.position();
        int cx = Mth.floor(pos.x), cz = Mth.floor(pos.z);
        int width = radius * 2 + 1;
        float partial = client.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        float amount = density / 100f * (weatherOnly ? level.getRainLevel(partial) : 1f);
        int count = Math.max(1, (int) Math.ceil(8f * amount));
        var device = RenderSystem.getDevice();
        try (var stack = MemoryStack.stackPush()) {
            if (respectRoofs) sampleRoofs(level, cx, cz, width);
            if (flakeData == null) flakeData = device.createBuffer(() -> "Snow flakes",
                    GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, FLAKE_BYTES);
            var data = stack.calloc(FLAKE_BYTES);
            camera.getViewRotationProjectionMatrix(matrix).get(0, data);
            data.position(64);
            data.putFloat((float) (cx - pos.x)).putFloat((float) pos.y).putFloat((float) (cz - pos.z))
                    .putFloat(((level.getGameTime() % 72000L) + partial) / 20f);
            data.putFloat(Math.floorMod(cx, 4096)).putFloat(Math.floorMod(cz, 4096)).putFloat(width).putFloat(count);
            double angle = Math.toRadians(heading);
            data.putFloat((float) (Math.sin(angle) * wind / 100.0))
                    .putFloat((float) (-Math.cos(angle) * wind / 100.0)).putFloat(speed / 100f).putFloat(size / 100f);
            data.putFloat(daylight(camera, partial)).putFloat(amount).putFloat(respectRoofs ? 1f : 0f).putFloat(tint / 100f);
            if (respectRoofs) {
                for (int i = 0; i < width * width; i++) data.putFloat(roofs[i]);
            }
            data.position(0);
            var encoder = device.createCommandEncoder();
            encoder.writeToBuffer(flakeData.slice(), data);
            try (var pass = encoder.createRenderPass(() -> "Snow flurries", target.getColorTextureView(), Optional.empty(),
                    target.getDepthTextureView(), OptionalDouble.empty())) {
                pass.setPipeline(RenderSystem.getCompiledPipeline(FLAKES));
                pass.setUniform("Flurries", flakeData);
                pass.draw(6, width * width * count, 0, 0);
            }
        } catch (RuntimeException error) {
            fail(error);
        }
    }

    private void sampleRoofs(ClientLevel level, int x, int z, int width) {
        long tick = level.getGameTime();
        if (sampledLevel.get() == level && sampleX == x && sampleZ == z && sampleRadius == radius && tick < nextSample) return;
        sampledLevel = new WeakReference<>(level);
        sampleX = x;
        sampleZ = z;
        sampleRadius = radius;
        nextSample = tick + 12;
        for (int row = 0; row < width; row++) {
            for (int col = 0; col < width; col++) {
                int bx = x + col - radius;
                int bz = z + row - radius;
                roofs[row * width + col] = level.hasChunk(bx >> 4, bz >> 4)
                        ? level.getHeight(Heightmap.Types.MOTION_BLOCKING, bx, bz) : Float.MAX_VALUE;
            }
        }
    }

    private static float daylight(Camera camera, float partial) {
        double sun = Math.cos(Math.toRadians(camera.attributeProbe().getValue(EnvironmentAttributes.SUN_ANGLE, partial)));
        return Math.clamp((float) sun * 1.5f + .31f, 0f, 1f);
    }

    private void fail(RuntimeException error) {
        OrbitDLC.LOGGER.warn("Snow could not render", error);
        setEnabled(false);
    }

    @Override protected void onDisable() { close(); }

    public void close() {
        if (frostData != null) frostData.close();
        if (flakeData != null) flakeData.close();
        frostData = null;
        flakeData = null;
        sampledLevel.clear();
    }

    @Override public JsonObject saveSettings() {
        var json = super.saveSettings();
        json.addProperty("frost", frost);
        json.addProperty("snowfall", snowfall);
        json.addProperty("respectRoofs", respectRoofs);
        json.addProperty("weatherOnly", weatherOnly);
        json.addProperty("coverage", coverage);
        json.addProperty("walls", walls);
        json.addProperty("crystals", crystals);
        json.addProperty("sparkle", sparkle);
        json.addProperty("tint", tint);
        json.addProperty("frostRange", frostRange);
        json.addProperty("density", density);
        json.addProperty("size", size);
        json.addProperty("speed", speed);
        json.addProperty("wind", wind);
        json.addProperty("heading", heading);
        json.addProperty("radius", radius);
        return json;
    }

    @Override public void loadSettings(JsonObject json) {
        frost = flag(json, "frost", true);
        snowfall = flag(json, "snowfall", true);
        respectRoofs = flag(json, "respectRoofs", true);
        weatherOnly = flag(json, "weatherOnly", false);
        coverage = number(json, "coverage", 76, 0, 100);
        walls = number(json, "walls", 42, 0, 100);
        crystals = number(json, "crystals", 69, 0, 100);
        sparkle = number(json, "sparkle", 52, 0, 100);
        tint = number(json, "tint", 50, 0, 100);
        frostRange = number(json, "frostRange", 96, 24, 160);
        density = number(json, "density", 66, 0, 100);
        size = number(json, "size", 100, 40, 200);
        speed = number(json, "speed", 75, 0, 160);
        wind = number(json, "wind", 40, 0, 100);
        heading = number(json, "heading", 58, 0, 359);
        radius = number(json, "radius", 20, 8, MAX_RADIUS);
    }

    private static boolean flag(JsonObject json, String key, boolean fallback) {
        return json.has(key) ? json.get(key).getAsBoolean() : fallback;
    }

    private static int number(JsonObject json, String key, int fallback, int min, int max) {
        return json.has(key) ? Math.clamp(json.get(key).getAsInt(), min, max) : fallback;
    }

    public ModuleSettings settings(Screen parent) {
        return new ModuleSettings("Snow", parent) {
            @Override protected void init() {
                toggleAt("Surface frost", 0, () -> frost, () -> frost = !frost);
                slider("Coverage", "%", 22, 0, 100, () -> coverage, v -> coverage = v);
                slider("Frost on walls", "%", 44, 0, 100, () -> walls, v -> walls = v);
                slider("Ice crystals", "%", 66, 0, 100, () -> crystals, v -> crystals = v);
                slider("Sparkle", "%", 88, 0, 100, () -> sparkle, v -> sparkle = v);
                slider("Cool tint", "%", 110, 0, 100, () -> tint, v -> tint = v);
                slider("Frost distance", " m", 132, 24, 160, () -> frostRange, v -> frostRange = v);
                toggleAt("Snowfall", 158, () -> snowfall, () -> snowfall = !snowfall);
                toggleAt("Weather only", 180, () -> weatherOnly, () -> weatherOnly = !weatherOnly);
                toggleAt("Respect roofs", 202, () -> respectRoofs, () -> respectRoofs = !respectRoofs);
                slider("Flake density", "%", 224, 0, 100, () -> density, v -> density = v);
                slider("Flake size", "%", 246, 40, 200, () -> size, v -> size = v);
                slider("Fall speed", "%", 268, 0, 160, () -> speed, v -> speed = v);
                slider("Wind", "%", 290, 0, 100, () -> wind, v -> wind = v);
                slider("Wind direction", "°", 312, 0, 359, () -> heading, v -> heading = v);
                slider("Snowfall radius", " m", 334, 8, MAX_RADIUS, () -> radius, v -> radius = v);
            }
        };
    }
}