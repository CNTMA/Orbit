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
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.lang.ref.WeakReference;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.Optional;
import java.util.OptionalDouble;

import static dev.orbitvisual.module.SnowModule.Slider.*;

public final class SnowRenderer {
    private static final String VIEW = "SnowView";
    private static final int GRID_RADIUS = 12, VERTICAL_RADIUS = 5, VERTEX_BYTES = 24;
    private static final float STEP = 1.48f, VERTICAL_STEP = 2.12f, RADIUS = 16.3f;
    private static final int HEIGHT_WIDTH = 36;
    private static final int[] HEIGHTS = new int[HEIGHT_WIDTH * HEIGHT_WIDTH];
    private static WeakReference<ClientLevel> heightLevel = new WeakReference<>(null);
    private static long heightTick = Long.MIN_VALUE;
    private static int heightOriginX, heightOriginZ;
    private static final int MAX_VERTICES = (2 * GRID_RADIUS + 1) * (2 * GRID_RADIUS + 1) * (2 * VERTICAL_RADIUS + 1) * 6;
    private static final int GRID_WIDTH = 2 * GRID_RADIUS + 1;
    private static final float[] LOW_Y = new float[GRID_WIDTH * GRID_WIDTH], HIGH_Y = new float[LOW_Y.length];
    private static final RenderPipeline PIPELINE = RenderPipelinesAccess.orbitvisual$register(RenderPipeline.builder()
            .withLocation(OrbitVisual.id("pipeline/snowfall"))
            .withVertexShader(OrbitVisual.id("core/snowfall")).withFragmentShader(OrbitVisual.id("core/snowfall"))
            .withBindGroupLayout(BindGroupLayouts.PROJECTION)
            .withBindGroupLayout(BindGroupLayout.builder().withUniform(VIEW, UniformType.UNIFORM_BUFFER).build())
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
            .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLES).withCull(false).build());
    private static long lastFrame;
    private static double fall, drift, spin;

    private SnowRenderer() {}

    public static void initialize() {
        // Register with the shader manager before the initial resource reload.
    }

    public static boolean replacesVanillaSnow() {
        var snow = OrbitVisual.snow();
        return snow != null && snow.enabled() && snow.snowfall();
    }

    public static void render(RenderTarget target, LevelRenderState world, ClientLevel level) {
        var snow = OrbitVisual.snow();
        if (!replacesVanillaSnow() || snow.value(FLAKE_COUNT) == 0 || RenderSystem.getCompiledPipelineNullable(PIPELINE) == null) {
            lastFrame = 0;
            return;
        }
        var camera = world.cameraRenderState;
        if (!camera.initialized || target.getDepthTextureView() == null
                || camera.fogType != FogType.NONE && camera.fogType != FogType.ATMOSPHERIC) return;
        long now = System.nanoTime();
        double delta = (now - lastFrame) * 1.0e-9;
        if (lastFrame != 0 && delta < 0.5) {
            float speed = snow.value(FLAKE_SPEED) * 0.01f, wind = snow.value(WIND) * 0.01f;
            fall += delta * speed;
            drift += delta * 1.45 * wind;
            spin += delta * (0.84 * speed + 0.45 * wind);
        }
        lastFrame = now;
        Frame frame = new Frame(world, snow);
        if (!frame.fastGraphics || heightLevel.get() != level || world.gameTime != heightTick
                || frame.minX != heightOriginX || frame.minZ != heightOriginZ) {
            Arrays.fill(HEIGHTS, Integer.MIN_VALUE);
            if (heightLevel.get() != level) heightLevel = new WeakReference<>(level);
            heightTick = frame.fastGraphics ? world.gameTime : Long.MIN_VALUE;
            heightOriginX = frame.minX;
            heightOriginZ = frame.minZ;
        }
        int gx = Mth.floor((frame.eye.x - drift) / STEP);
        int gz = Mth.floor((frame.eye.z - drift * 0.37) / STEP);
        int maxVertices = MAX_VERTICES;
        if (frame.fastGraphics) {
            WeatherFrustum frustum = new WeatherFrustum(camera);
            maxVertices = 0;
            for (int i = 0; i < LOW_Y.length; i++) {
                int x = gx - GRID_RADIUS + i / GRID_WIDTH, z = gz - GRID_RADIUS + i % GRID_WIDTH;
                float dx = (float) ((x + 0.5) * STEP + drift - frame.eye.x);
                float dz = (float) ((z + 0.5) * STEP + drift * 0.37 - frame.eye.z);
                // Random offsets, sway and the complete billboard fit inside this box.
                if (dx * dx + dz * dz > (RADIUS + 1.6f) * (RADIUS + 1.6f)
                        || !frustum.clip(dx, dz, 1.3f, 1.3f, -10.0f, 10.0f)) {
                    LOW_Y[i] = Float.POSITIVE_INFINITY;
                    continue;
                }
                LOW_Y[i] = frustum.low - 0.27f;
                HIGH_Y[i] = frustum.high + 0.27f;
                int cells = 1 + Mth.ceil((HIGH_Y[i] - LOW_Y[i]) / VERTICAL_STEP);
                maxVertices += Math.min(2 * VERTICAL_RADIUS + 1, cells) * 4;
            }
            if (maxVertices == 0) return;
        }
        var device = RenderSystem.getDevice();
        var encoder = device.createCommandEncoder();
        int count;
        GpuBufferSlice vertices;
        try (var mapped = encoder.transientMemory().allocateGpuMapped(maxVertices * VERTEX_BYTES, 4, GpuBuffer.USAGE_VERTEX)) {
            var data = mapped.data();
            for (int i = 0; i < LOW_Y.length; i++) {
                if (frame.fastGraphics && LOW_Y[i] == Float.POSITIVE_INFINITY) continue;
                int x = gx - GRID_RADIUS + i / GRID_WIDTH, z = gz - GRID_RADIUS + i % GRID_WIDTH;
                emitColumn(data, level, frame, x, z, i);
            }
            count = data.position() / VERTEX_BYTES;
            vertices = mapped.slice();
        }
        if (count == 0) return;
        var indices = WeatherQuads.prepare(count, frame.fastGraphics);
        GpuBufferSlice view;
        int alignment = device.getDeviceInfo().limits().minUniformOffsetAlignment();
        try (var mapped = encoder.transientMemory().allocateGpuMapped(64, alignment, GpuBuffer.USAGE_UNIFORM)) {
            Std140Builder.intoBuffer(mapped.data()).putMat4f(camera.viewRotationMatrix);
            view = mapped.slice();
        }
        try (var pass = encoder.createRenderPass(() -> "Orbit snowflakes", target.getColorTextureView(), Optional.empty(),
                target.getDepthTextureView(), OptionalDouble.empty())) {
            pass.setPipeline(RenderSystem.getCompiledPipeline(PIPELINE));
            pass.setUniform("Projection", RenderSystem.getProjectionMatrixBuffer());
            pass.setUniform(VIEW, view);
            pass.setVertexBuffer(0, vertices);
            WeatherQuads.draw(pass, count, indices);
        }
    }

    private static void emitColumn(ByteBuffer out, ClientLevel level, Frame frame, int gx, int gz, int index) {
        int column = gx * 73428767 ^ gz * 912931;
        double drop = fall * (0.62 + 0.84 * random(column ^ 0x56ac));
        float offset = random(column ^ 0xa542) * VERTICAL_STEP;
        int middle = Mth.floor((frame.eye.y + drop - offset) / VERTICAL_STEP);
        int first = middle - VERTICAL_RADIUS, last = middle + VERTICAL_RADIUS;
        float density = frame.density;
        if (frame.fastGraphics) {
            double origin = frame.eye.y + drop - offset;
            first = Math.max(first, Mth.ceil((LOW_Y[index] + origin) / VERTICAL_STEP));
            last = Math.min(last, Mth.floor((HIGH_Y[index] + origin) / VERTICAL_STEP));
            float dx = (float) ((gx + 0.5) * STEP + drift - frame.eye.x);
            float dz = (float) ((gz + 0.5) * STEP + drift * 0.37 - frame.eye.z);
            density *= 1f - 0.52f * Mth.clamp((dx * dx + dz * dz - 36f) / 190f, 0, 1);
        }
        for (int j = first; j <= last; j++) {
            int seed = column ^ (j * 0x9e3779b9);
            if (random(seed) >= density) continue;
            float phase = (float) (spin * (0.53 + random(seed + 3) * 0.64)) + random(seed + 5) * Mth.TWO_PI;
            double x = (gx + random(seed + 17)) * (double) STEP + drift + Mth.sin(phase) * 0.31;
            double z = (gz + random(seed + 31)) * (double) STEP + drift * 0.37 + Mth.cos(phase * 0.83f) * 0.24;
            double y = j * (double) VERTICAL_STEP + offset - drop + Mth.sin(phase * 1.47f) * 0.07;
            float dx = (float) (x - frame.eye.x), dy = (float) (y - frame.eye.y), dz = (float) (z - frame.eye.z);
            float radiusSq = dx * dx + dz * dz;
            if (radiusSq >= RADIUS * RADIUS || Math.abs(dy) > 9.8f) continue;
            float depth = frame.forward.dot(dx, dy, dz);
            if (depth < 0.06f || Math.abs(frame.right.dot(dx, dy, dz)) * frame.projX > depth * 1.16f + 0.45f
                    || Math.abs(frame.up.dot(dx, dy, dz)) * frame.projY > depth * 1.16f + 0.45f) continue;
            int bx = Mth.floor(x), bz = Mth.floor(z);
            int heightIndex = (bz - frame.minZ) * HEIGHT_WIDTH + bx - frame.minX;
            int floor = HEIGHTS[heightIndex];
            if (floor == Integer.MIN_VALUE) HEIGHTS[heightIndex] = floor = level.getHeight(Heightmap.Types.MOTION_BLOCKING, bx, bz);
            if (y < floor + 0.13) continue;
            float fade = Mth.clamp((RADIUS - Mth.sqrt(radiusSq)) * 0.32f, 0, 1)
                    * Mth.clamp((9.8f - Math.abs(dy)) * 0.6f, 0, 1);
            float nearFade = Mth.clamp((dx * dx + dy * dy + dz * dz - 0.05f) * 3, 0, 1);
            float sizeRandom = random(seed + 47);
            float size = Math.max(0.0038f * depth, 0.035f + sizeRandom * sizeRandom * 0.105f);
            size = Math.min(size, 0.035f + 0.040f * depth);
            int color = frame.color(seed, fade * nearFade * (0.76f + sizeRandom * 0.24f));
            float roll = phase * (random(seed + 53) > 0.5f ? 1 : -1);
            float tilt = 0.43f + 0.57f * Math.abs(Mth.sin(phase * 0.91f));
            quad(out, frame, dx, dy, dz, size, roll, tilt, (int) (random(seed + 59) * 4), color);
        }
    }

    private static void quad(ByteBuffer out, Frame f, float x, float y, float z, float size, float roll, float tilt,
                             int shape, int color) {
        float c = Mth.cos(roll) * size, s = Mth.sin(roll) * size;
        float ax = f.right.x * c + f.up.x * s, ay = f.right.y * c + f.up.y * s, az = f.right.z * c + f.up.z * s;
        float bx = (-f.right.x * s + f.up.x * c) * tilt;
        float by = (-f.right.y * s + f.up.y * c) * tilt;
        float bz = (-f.right.z * s + f.up.z * c) * tilt;
        float u = shape * 4;
        if (f.fastGraphics) {
            // Choose the same diagonal as the two explicit triangles below.
            vertex(out, x - ax + bx, y - ay + by, z - az + bz, u - 1, 1, color);
            vertex(out, x - ax - bx, y - ay - by, z - az - bz, u - 1, -1, color);
            vertex(out, x + ax - bx, y + ay - by, z + az - bz, u + 1, -1, color);
            vertex(out, x + ax + bx, y + ay + by, z + az + bz, u + 1, 1, color);
            return;
        }
        vertex(out, x - ax - bx, y - ay - by, z - az - bz, u - 1, -1, color);
        vertex(out, x + ax - bx, y + ay - by, z + az - bz, u + 1, -1, color);
        vertex(out, x - ax + bx, y - ay + by, z - az + bz, u - 1, 1, color);
        vertex(out, x - ax + bx, y - ay + by, z - az + bz, u - 1, 1, color);
        vertex(out, x + ax - bx, y + ay - by, z + az - bz, u + 1, -1, color);
        vertex(out, x + ax + bx, y + ay + by, z + az + bz, u + 1, 1, color);
    }

    private static void vertex(ByteBuffer data, float x, float y, float z, float u, float v, int color) {
        data.putFloat(x).putFloat(y).putFloat(z).putFloat(u).putFloat(v);
        data.put((byte) (color >> 16)).put((byte) (color >> 8)).put((byte) color).put((byte) (color >>> 24));
    }

    private static float random(int seed) {
        seed = (seed ^ seed >>> 16) * 0x7feb352d;
        seed = (seed ^ seed >>> 15) * 0x846ca68b;
        return ((seed ^ seed >>> 16) & 0x00ffffff) / 16777216f;
    }

    private static final class Frame {
        final Vec3 eye;
        final boolean fastGraphics;
        final Vector3f right, up, forward;
        final float density, light, projX, projY;
        final int minX, minZ;
        final int tint;

        Frame(LevelRenderState world, SnowModule snow) {
            var camera = world.cameraRenderState;
            fastGraphics = OrbitVisual.fastGraphics();
            eye = camera.pos;
            var inverse = camera.viewRotationMatrix.invert(new Matrix4f());
            right = inverse.transformDirection(1, 0, 0, new Vector3f()).normalize();
            up = inverse.transformDirection(0, 1, 0, new Vector3f()).normalize();
            forward = inverse.transformDirection(0, 0, -1, new Vector3f()).normalize();
            projX = Math.abs(camera.projectionMatrix.m00());
            projY = Math.abs(camera.projectionMatrix.m11());
            minX = Mth.floor(eye.x - RADIUS);
            minZ = Mth.floor(eye.z - RADIUS);
            density = snow.value(FLAKE_COUNT) * 0.01f;
            var sky = world.skyRenderState.skyColor;
            light = sky == null ? 0.78f : Mth.clamp(0.62f + sky.y() * 0.29f
                    + Math.max(0, Mth.cos(world.skyRenderState.sunAngle)) * 0.32f, 0.59f, 1);
            tint = snow.renderedColor();
        }

        int color(int seed, float opacity) {
            float shade = light * (0.92f + 0.08f * random(seed + 83));
            int r = Math.round(((tint >> 16 & 255) * 0.39f + 155.55f) * shade);
            int g = Math.round(((tint >> 8 & 255) * 0.39f + 155.55f) * shade);
            int b = Math.round(((tint & 255) * 0.39f + 155.55f) * shade);
            return Math.round(255 * opacity) << 24 | r << 16 | g << 8 | b;
        }
    }
}
