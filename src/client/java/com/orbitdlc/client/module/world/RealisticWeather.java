package com.orbitdlc.client.module.world;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.pipeline.*;
import com.orbitdlc.OrbitDLC;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.WeatherEffectRenderer.ColumnInstance;
import net.minecraft.client.renderer.state.level.WeatherRenderState;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.lwjgl.system.MemoryStack;

import java.lang.ref.WeakReference;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;

public final class RealisticWeather {
    private static final int COLUMNS = 480;
    private static final int BYTES = 112 + COLUMNS * 16;
    private static final RenderPipeline PIPELINE = RenderPipelines.register(RenderPipeline.builder()
            .withLocation(OrbitDLC.id("pipeline/realistic_weather"))
            .withVertexShader(OrbitDLC.id("core/realistic_weather"))
            .withFragmentShader(OrbitDLC.id("core/realistic_weather"))
            .withBindGroupLayout(BindGroupLayout.builder().withUniform("WeatherData", UniformType.UNIFORM_BUFFER).build())
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withDepthStencilState(Optional.of(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false)))
            .withCull(false).build());
    private static final Matrix4f VIEW_PROJECTION = new Matrix4f();
    private static WeatherRenderState frame;
    private static GpuBuffer gpuData;
    private static WeakReference<ClientLevel> clockLevel = new WeakReference<>(null);
    private static long startTick;
    private static boolean failed;

    private RealisticWeather() {}

    public static void beginFrame() { frame = null; }

    static void retry() { failed = false; }

    public static boolean capture(WeatherRenderState state) {
        var client = Minecraft.getInstance();
        var level = client.level;
        var target = client.gameRenderer.mainRenderTarget();
        if (failed || !RealisticSky.INSTANCE.isEnabled() || !RealisticSky.INSTANCE.precipitation
                || level == null || level.dimensionType().skybox() != DimensionType.Skybox.OVERWORLD
                || target.getColorTextureView() == null || target.getDepthTextureView() == null
                || state.intensity <= 0f || (state.rainColumns.isEmpty() && state.snowColumns.isEmpty())) return false;
        frame = state;
        return true;
    }

    public static boolean replaces(WeatherRenderState state) { return frame == state; }

    public static void render(RenderTarget target, Camera camera) {
        var state = frame;
        frame = null;
        if (state == null || !RealisticSky.INSTANCE.isEnabled() || !RealisticSky.INSTANCE.precipitation) return;
        var client = Minecraft.getInstance();
        var level = client.level;
        if (level == null) return;
        float partial = client.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        if (clockLevel.get() != level) {
            clockLevel = new WeakReference<>(level);
            startTick = level.getGameTime();
        }
        float time = ((level.getGameTime() - startTick) + partial) / 20f;
        float sun = (float) Math.cos(Math.toRadians(camera.attributeProbe().getValue(EnvironmentAttributes.SUN_ANGLE, partial)));
        float light = Math.clamp(sun * 1.6f + 0.32f, 0.18f, 1f);
        var module = RealisticSky.INSTANCE;
        var device = RenderSystem.getDevice();
        try (var stack = MemoryStack.stackPush()) {
            if (gpuData == null) {
                gpuData = device.createBuffer(() -> "RealisticSky precipitation", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, BYTES);
            }
            camera.getViewRotationProjectionMatrix(VIEW_PROJECTION);
            var data = stack.calloc(BYTES);
            var encoder = device.createCommandEncoder();
            var position = camera.position();
            data.putFloat(64, (float) (position.x % 8192)).putFloat(68, (float) (position.y % 64))
                    .putFloat(72, (float) (position.z % 8192)).putFloat(76, time);
            data.putFloat(80, state.intensity).putFloat(84, state.radius)
                    .putFloat(88, module.wind / 100f).putFloat(92, light);
            draw(encoder, target, data, position, state.rainColumns, false, module.rain, module.rainLength);
            draw(encoder, target, data, position, state.snowColumns, true, module.snow, module.snowSize);
        } catch (RuntimeException error) {
            OrbitDLC.LOGGER.warn("RealisticSky precipitation fell back to vanilla", error);
            close();
            failed = true;
        }
    }

    private static void draw(CommandEncoder encoder, RenderTarget target, ByteBuffer data, Vec3 position,
                             List<ColumnInstance> columns, boolean snow, int density, int size) {
        if (density == 0 || columns.isEmpty()) return;
        int particles = Math.max(1, Math.round((snow ? 82 : 76) * density / 100f * Math.max(0.2f, data.getFloat(80))));
        data.putFloat(96, snow ? 1f : 0f).putFloat(100, size / 100f)
                .putFloat(104, particles).putFloat(108, target.height);
        for (int first = 0; first < columns.size(); first += COLUMNS) {
            data.clear();
            VIEW_PROJECTION.get(0, data);
            data.position(112);
            int end = Math.min(first + COLUMNS, columns.size());
            for (int i = first; i < end; i++) {
                var column = columns.get(i);
                data.putFloat((float) (column.x() - position.x)).putFloat((float) (column.z() - position.z))
                        .putFloat((float) (column.bottomY() - position.y)).putFloat((float) (column.topY() - position.y));
            }
            data.position(0);
            encoder.writeToBuffer(gpuData.slice(), data);
            try (var pass = encoder.createRenderPass(() -> "RealisticSky precipitation",
                    target.getColorTextureView(), Optional.empty(), target.getDepthTextureView(), OptionalDouble.empty())) {
                pass.setPipeline(RenderSystem.getCompiledPipeline(PIPELINE));
                pass.setUniform("WeatherData", gpuData);
                pass.draw(6, (end - first) * particles, 0, 0);
            }
        }
    }

    static void close() {
        if (gpuData != null) gpuData.close();
        gpuData = null;
        frame = null;
        clockLevel.clear();
        failed = false;
    }
}
