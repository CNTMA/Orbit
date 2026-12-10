package dev.orbitvisual.module;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.UniformType;
import dev.orbitvisual.OrbitVisual;
import dev.orbitvisual.mixin.RenderPipelinesAccess;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.WeatherEffectRenderer.ColumnInstance;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.FogType;
import org.joml.Matrix4f;

import java.nio.ByteBuffer;
import java.util.Optional;
import java.util.OptionalDouble;

import static dev.orbitvisual.module.RainModule.Slider.*;

public final class RainRenderer {
    private static final String UNIFORM = "RainProjection";
    private static final int VERTEX_BYTES = 24;
    private static final int QUAD_VERTICES = 6;
    private static final int SPLASHES_PER_COLUMN = 2;
    private static final int SPRAY_PER_SPLASH = 2;
    private static final int MAX_RADIUS = 18;
    private static final int MAX_COLUMNS = (MAX_RADIUS * 2 + 1) * (MAX_RADIUS * 2 + 1);
    private static final int[] VISIBLE = new int[MAX_COLUMNS], DROP_COUNT = new int[MAX_COLUMNS];
    private static final boolean[] SPLASH_VISIBLE = new boolean[MAX_COLUMNS];
    private static long lastFrameNanos;
    private static double animationSeconds;
    private static final RenderPipeline PIPELINE = RenderPipelinesAccess.orbitvisual$register(RenderPipeline.builder()
            .withLocation(OrbitVisual.id("pipeline/rain"))
            .withVertexShader(OrbitVisual.id("core/rain"))
            .withFragmentShader(OrbitVisual.id("core/rain"))
            .withBindGroupLayout(BindGroupLayout.builder().withUniform(UNIFORM, UniformType.UNIFORM_BUFFER).build())
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
            .withCull(false)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
            .build());

    private RainRenderer() {}

    public static void initialize() {
        // Register with the game's shader manager before the first resource reload.
    }

    public static boolean enabled() {
        RainModule rain = OrbitVisual.rain();
        return rain != null && rain.enabled();
    }

    public static void render(RenderTarget target, LevelRenderState world, ClientLevel level) {
        if (!enabled() || target.getDepthTextureView() == null) return;
        var weather = world.weatherRenderState;
        CameraRenderState camera = world.cameraRenderState;
        if (weather.rainColumns.isEmpty() || !camera.initialized
                || camera.fogType != FogType.NONE && camera.fogType != FogType.ATMOSPHERIC) return;

        RainModule rain = OrbitVisual.rain();
        var params = new Frame(rain, world, advanceAnimation());
        var device = RenderSystem.getDevice();
        var encoder = device.createCommandEncoder();
        int side = 2 * params.radius + 1;
        int maxColumns = Math.min(weather.rainColumns.size(), side * side);
        int splashQuads = params.splashAmount > 0 ? SPLASHES_PER_COLUMN * (1 + SPRAY_PER_SPLASH) : 0;
        int maxQuads = maxColumns * (params.drops + splashQuads);
        int cameraX = Mth.floor(camera.pos.x), cameraZ = Mth.floor(camera.pos.z);
        boolean fastGraphics = params.fastGraphics;
        int visible = 0;
        if (fastGraphics) {
            var frustum = new WeatherFrustum(camera);
            maxQuads = 0;
            for (int i = 0; i < weather.rainColumns.size(); i++) {
                var column = weather.rainColumns.get(i);
                if (Math.abs(column.x() - cameraX) > params.radius || Math.abs(column.z() - cameraZ) > params.radius) continue;
                float x = (float) (column.x() + 0.5 - camera.pos.x), z = (float) (column.z() + 0.5 - camera.pos.z);
                float bottom = (float) (column.bottomY() - camera.pos.y), top = (float) (column.topY() - camera.pos.y);
                float span = Math.max(0, top - bottom);
                float drift = span * params.wind * 0.5f;
                float halfWind = Math.abs(drift) + span * 0.023f;
                float radiusSq = x * x + z * z;
                int drops = 0;
                if (span > 0.1f && frustum.clip(x - drift, z - drift * 0.35f,
                        0.75f + halfWind, 0.75f + halfWind * 0.35f, bottom - 0.2f, top + 0.2f)) {
                    float detail = 1 - 0.55f * Mth.clamp((radiusSq - 25f) / 135f, 0, 1);
                    drops = Math.max(1, Math.round(params.drops * detail));
                }
                boolean splashes = splashQuads > 0 && radiusSq <= 100 && Math.abs(bottom) <= 7
                        && frustum.clip(x, z, 1.1f, 1.1f, bottom, bottom + 0.65f);
                if (drops == 0 && !splashes) continue;
                VISIBLE[visible] = i;
                DROP_COUNT[visible] = drops;
                SPLASH_VISIBLE[visible++] = splashes;
                maxQuads += drops + (splashes ? splashQuads : 0);
            }
            if (maxQuads == 0) return;
        }
        int maxBytes = maxQuads * (fastGraphics ? 4 : QUAD_VERTICES) * VERTEX_BYTES;
        GpuBufferSlice vertices;
        int count;
        try (var mapped = encoder.transientMemory().allocateGpuMapped(maxBytes, 4, GpuBuffer.USAGE_VERTEX)) {
            var data = mapped.data();
            if (fastGraphics) {
                for (int i = 0; i < visible; i++) {
                    var column = weather.rainColumns.get(VISIBLE[i]);
                    if (DROP_COUNT[i] > 0) drops(data, column, params, DROP_COUNT[i]);
                    if (SPLASH_VISIBLE[i]) splashes(data, level, column, params);
                }
            } else {
                for (ColumnInstance column : weather.rainColumns) {
                    if (Math.abs(column.x() - cameraX) > params.radius || Math.abs(column.z() - cameraZ) > params.radius) continue;
                    drops(data, column, params, params.drops);
                    splashes(data, level, column, params);
                }
            }
            count = data.position() / VERTEX_BYTES;
            vertices = mapped.slice();
        }
        if (count == 0) return;
        var indices = WeatherQuads.prepare(count, fastGraphics);

        GpuBufferSlice projection;
        int alignment = device.getDeviceInfo().limits().minUniformOffsetAlignment();
        try (var mapped = encoder.transientMemory().allocateGpuMapped(64, alignment, GpuBuffer.USAGE_UNIFORM)) {
            Std140Builder.intoBuffer(mapped.data()).putMat4f(new Matrix4f(camera.projectionMatrix).mul(camera.viewRotationMatrix));
            projection = mapped.slice();
        }

        try (var pass = encoder.createRenderPass(() -> "Orbit rain", target.getColorTextureView(), Optional.empty(),
                target.getDepthTextureView(), OptionalDouble.empty())) {
            pass.setPipeline(RenderSystem.getCompiledPipeline(PIPELINE));
            pass.setUniform(UNIFORM, projection);
            pass.setVertexBuffer(0, vertices);
            WeatherQuads.draw(pass, count, indices);
        }
    }

    private static double advanceAnimation() {
        if (Minecraft.getInstance().isPaused()) {
            lastFrameNanos = 0;
        } else {
            long now = System.nanoTime();
            if (lastFrameNanos != 0) animationSeconds += (now - lastFrameNanos) * 1.0e-9;
            lastFrameNanos = now;
        }
        return animationSeconds;
    }

    private static void drops(ByteBuffer data, ColumnInstance column, Frame frame, int count) {
        float bottom = (float) (column.bottomY() - frame.camera.pos.y);
        float top = (float) (column.topY() - frame.camera.pos.y);
        float span = top - bottom;
        if (span < 0.1f) return;

        int seed = column.x() * 73428767 ^ column.z() * 912931;
        float centerX = (float) (column.x() + 0.5 - frame.camera.pos.x);
        float centerZ = (float) (column.z() + 0.5 - frame.camera.pos.z);
        float range = Mth.sqrt(centerX * centerX + centerZ * centerZ);
        float fade = Math.max(0, 1 - range / (frame.radius + 1f));
        float brightness = frame.brightness(column);

        for (int i = 0; i < count; i++) {
            int id = seed + i * 0x9e3779b9;
            float speed = frame.speed * (0.82f + sample(id + 19) * 0.36f);
            float travel = (float) ((frame.time * speed + sample(id + 41) * span) % span);
            float headY = top - travel;
            float tailLength = Math.min(top - headY, frame.length * (0.5f + sample(id + 97) * 0.95f));
            if (tailLength < 0.03f) continue;

            float wind = frame.wind + (sample(id + 11) - 0.5f) * 0.045f;
            float x = centerX + (sample(id + 73) - 0.5f) * 0.96f - (headY - bottom) * wind;
            float z = centerZ + (sample(id + 59) - 0.5f) * 0.96f - (headY - bottom) * wind * 0.35f;
            float horizontal = Math.max(0.001f, Mth.sqrt(x * x + z * z));
            float distance = Mth.sqrt(horizontal * horizontal + headY * headY);
            float halfWidth = Math.max(distance * 0.0007f, frame.width * (0.3f + sample(id + 83) * 0.45f));
            float dx = z / horizontal * halfWidth;
            float dz = -x / horizontal * halfWidth;
            int color = frame.color(brightness, frame.opacity * Mth.smoothstep(Mth.clamp(distance - 0.4f, 0, 1))
                    * (0.38f + 0.62f * fade) * (0.42f + sample(id + 101) * 0.52f));

            float tailX = x - tailLength * wind;
            float tailZ = z - tailLength * wind * 0.35f;
            float tailY = headY + tailLength;
            streak(data, x, headY, z, tailX, tailY, tailZ, dx, dz, color, frame.fastGraphics);
        }
    }

    private static void splashes(ByteBuffer data, ClientLevel level, ColumnInstance column, Frame frame) {
        if (frame.splashAmount <= 0) return;
        float x = (float) (column.x() + 0.5 - frame.camera.pos.x);
        float z = (float) (column.z() + 0.5 - frame.camera.pos.z);
        float distance = Mth.sqrt(x * x + z * z);
        if (distance > 10 || Math.abs(column.bottomY() - frame.camera.pos.y) > 7
                || level.getHeight(Heightmap.Types.MOTION_BLOCKING, column.x(), column.z()) != column.bottomY()) return;

        int seed = column.x() * 73428767 ^ column.z() * 912931;
        float y = (float) (column.bottomY() + 0.015 - frame.camera.pos.y);
        float brightness = frame.brightness(column);
        for (int i = 0; i < SPLASHES_PER_COLUMN; i++) {
            int id = seed + i * 0x7f4a7c15;
            if (sample(id + 17) > frame.splashAmount) continue;
            double wave = frame.time * (1.1 + frame.splashAmount * 2.4) + sample(id);
            float progress = (float) (wave - Math.floor(wave));
            if (progress > 0.72f) continue;
            float radius = frame.splashSize * (0.18f + progress) * (0.55f + sample(id + 29) * 0.9f);
            float centerX = x + (sample(id + 43) - 0.5f) * 0.9f;
            float centerZ = z + (sample(id + 63) - 0.5f) * 0.9f;
            int color = frame.color(brightness, frame.opacity * (1 - progress / 0.72f) * (0.75f - distance * 0.04f));
            vertex(data, centerX - radius, y, centerZ - radius, 2, -1, color);
            vertex(data, centerX - radius, y, centerZ + radius, 2, 1, color);
            vertex(data, centerX + radius, y, centerZ + radius, 4, 1, color);
            if (!frame.fastGraphics) {
                vertex(data, centerX - radius, y, centerZ - radius, 2, -1, color);
                vertex(data, centerX + radius, y, centerZ + radius, 4, 1, color);
            }
            vertex(data, centerX + radius, y, centerZ - radius, 4, -1, color);

            float t = progress / 0.72f;
            for (int j = 0; j < SPRAY_PER_SPLASH; j++) {
                float angle = sample(id + 37 + j * 13) * Mth.TWO_PI;
                float sx = centerX + Mth.cos(angle) * radius * t;
                float sz = centerZ + Mth.sin(angle) * radius * t;
                float sy = y + frame.splashSize * (0.32f + sample(id + j * 53)) * t * (1 - t) * 2.8f;
                float length = Mth.sqrt(sx * sx + sz * sz);
                float halfWidth = Math.max(0.004f, length * 0.0007f);
                float inverse = halfWidth / Math.max(0.001f, length);
                streak(data, sx, sy, sz, sx, sy + halfWidth * 4, sz, sz * inverse, -sx * inverse, color, frame.fastGraphics);
            }
        }
    }

    private static void streak(ByteBuffer data, float x, float y, float z, float tailX, float tailY, float tailZ,
                               float dx, float dz, int color, boolean indexed) {
        vertex(data, tailX - dx, tailY, tailZ - dz, -1, 0, color);
        vertex(data, x - dx, y, z - dz, -1, 1, color);
        vertex(data, x + dx, y, z + dz, 1, 1, color);
        if (!indexed) {
            vertex(data, tailX - dx, tailY, tailZ - dz, -1, 0, color);
            vertex(data, x + dx, y, z + dz, 1, 1, color);
        }
        vertex(data, tailX + dx, tailY, tailZ + dz, 1, 0, color);
    }

    private static void vertex(ByteBuffer data, float x, float y, float z, float u, float v, int color) {
        data.putFloat(x).putFloat(y).putFloat(z).putFloat(u).putFloat(v);
        data.put((byte) (color >> 16)).put((byte) (color >> 8)).put((byte) color).put((byte) (color >>> 24));
    }

    private static float sample(int seed) {
        seed = (seed ^ seed >>> 16) * 0x7feb352d;
        seed = (seed ^ seed >>> 15) * 0x846ca68b;
        return ((seed ^ seed >>> 16) & 0x00ffffff) / 16777216f;
    }

    private static final class Frame {
        final CameraRenderState camera;
        final boolean fastGraphics;
        final double time;
        final float speed, length, width, wind, opacity, splashAmount, splashSize, skyLight;
        final int drops, tint, radius;

        Frame(RainModule rain, LevelRenderState world, double time) {
            camera = world.cameraRenderState;
            fastGraphics = OrbitVisual.fastGraphics();
            this.time = time;
            speed = rain.value(SPEED);
            length = rain.value(LENGTH) * 0.01f;
            width = rain.value(WIDTH) * 0.01f;
            wind = rain.value(WIND) * 0.0022f;
            opacity = rain.value(OPACITY) * 0.01f * world.weatherRenderState.intensity;
            splashAmount = rain.splashes() ? rain.value(SPLASH_AMOUNT) * 0.01f : 0;
            splashSize = rain.value(SPLASH_SIZE) * 0.01f;
            drops = Math.max(1, Math.round(rain.value(DENSITY) * 0.095f));
            tint = rain.renderedColor();
            radius = Math.min(MAX_RADIUS, world.weatherRenderState.radius);
            var sky = world.skyRenderState.skyColor;
            skyLight = sky == null ? 0.62f : Mth.clamp(0.36f + sky.y() * 0.78f, 0.36f, 1);
        }

        float brightness(ColumnInstance column) {
            float local = (column.lightCoords() >> 4 & 15) / 15f;
            return Math.max(skyLight, 0.4f + local * 0.6f);
        }

        int color(float brightness, float opacity) {
            int red = Math.round((tint >> 16 & 255) * brightness);
            int green = Math.round((tint >> 8 & 255) * brightness);
            int blue = Math.round((tint & 255) * brightness);
            return Math.round(Mth.clamp(opacity, 0, 1) * 255) << 24 | red << 16 | green << 8 | blue;
        }
    }
}
