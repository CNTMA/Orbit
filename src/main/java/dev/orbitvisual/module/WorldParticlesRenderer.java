package dev.orbitvisual.module;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.FilterMode;
import dev.orbitvisual.OrbitVisual;
import dev.orbitvisual.mixin.RenderPipelinesAccess;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.Optional;
import java.util.OptionalDouble;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

import static dev.orbitvisual.module.WorldParticlesModule.Slider.*;

public final class WorldParticlesRenderer {
    private static final Identifier ATLAS = OrbitVisual.id("textures/effect/world_particles.png");
    private static final int COLUMNS = 5, ROWS = 2, TILE_PIXELS = 128, STRIDE = 24;
    private static final RenderPipeline PIPELINE = RenderPipelinesAccess.orbitvisual$register(RenderPipeline.builder()
            .withLocation(OrbitVisual.id("pipeline/world_particles"))
            .withVertexShader(OrbitVisual.id("core/world_particles")).withFragmentShader(OrbitVisual.id("core/world_particles"))
            .withBindGroupLayout(BindGroupLayouts.PROJECTION).withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
            .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLES).withCull(false).build());
    private static final Particle[] PARTICLES = new Particle[COUNT.max];
    private static final long[] ORDER = new long[COUNT.max];
    private static double lastTick = Double.NaN, time;

    private WorldParticlesRenderer() {}

    public static void initialize() {
        for (int i = 0; i < PARTICLES.length; i++) PARTICLES[i] = new Particle(i);
    }

    public static void render(RenderTarget target, LevelRenderState world) {
        var module = OrbitVisual.worldParticles();
        if (module == null || !module.enabled()) {
            lastTick = Double.NaN;
            return;
        }
        var camera = world.cameraRenderState;
        if (!camera.initialized || target.getDepthTextureView() == null) return;
        var pipeline = RenderSystem.getCompiledPipelineNullable(PIPELINE);
        if (pipeline == null) return;

        double tick = world.gameTime + (double) world.worldPartialTicks;
        double dt = tick - lastTick;
        if (dt >= 0 && dt < 40) time += dt * module.value(SPEED) * 0.0005;
        lastTick = tick;
        int count = 0, selected = module.mode().tile();
        float radius = module.value(RADIUS), height = Math.min(7f, radius * 0.48f);
        float size = module.value(SIZE) * 0.01f;
        for (int i = 0; i < module.value(COUNT); i++) {
            var particle = PARTICLES[i];
            if (particle.locate(camera, radius, height, size, selected, time)) {
                ORDER[count++] = (long) Float.floatToRawIntBits(-particle.view.z) << 32 | i;
            }
        }
        if (count == 0) return;
        Arrays.sort(ORDER, 0, count);

        var device = RenderSystem.getDevice();
        var encoder = device.createCommandEncoder();
        int vertexCount = count * 4;
        GpuBufferSlice vertices;
        try (var mapped = encoder.transientMemory().allocateGpuMapped(vertexCount * STRIDE, 4, GpuBuffer.USAGE_VERTEX)) {
            var out = mapped.data();
            int color = module.renderedColor();
            for (int i = count - 1; i >= 0; i--) PARTICLES[(int) ORDER[i]].write(out, color);
            vertices = mapped.slice();
        }
        var indices = WeatherQuads.prepare(vertexCount, true);
        var texture = Minecraft.getInstance().getTextureManager().getTexture(ATLAS).getTextureView();
        try (var pass = encoder.createRenderPass(() -> "Orbit world particles", target.getColorTextureView(), Optional.empty(),
                target.getDepthTextureView(), OptionalDouble.empty())) {
            pass.setPipeline(pipeline);
            pass.setUniform("Projection", RenderSystem.getProjectionMatrixBuffer());
            pass.setUniform("Sampler0", texture, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
            pass.setVertexBuffer(0, vertices);
            WeatherQuads.draw(pass, vertexCount, indices);
        }
    }

    private static final class Particle {
        private final double originX, originY, originZ;
        private final float spacing, heightSpacing, phase, speed, sizeScale, rotation;
        private final int mixTile;
        private final Vector3f view = new Vector3f();
        private float roll, halfSize;
        private int tile, alpha;

        Particle(int index) {
            // Low-discrepancy offsets keep reduced particle counts distributed through the volume.
            originX = fraction(0.39 + (index + 1) * 0.8191725133961645);
            originY = fraction(0.57 + (index + 1) * 0.6710436067037893);
            originZ = fraction(0.23 + (index + 1) * 0.5497004779019703);
            var random = new java.util.Random(index * 0x9E3779B97F4A7C15L + 0x2D358DCCAA6C78A5L);
            spacing = 1f + 0.10f * random.nextFloat();
            heightSpacing = 1f + 0.12f * random.nextFloat();
            phase = random.nextFloat() * Mth.TWO_PI;
            speed = 0.55f + random.nextFloat() * 0.85f;
            sizeScale = 0.74f + random.nextFloat() * 0.52f;
            rotation = random.nextBoolean() ? 1f : -1f;
            mixTile = index % (COLUMNS * ROWS);
        }

        boolean locate(CameraRenderState camera, float radius, float height, float diameter, int selected, double seconds) {
            tile = selected < 0 ? mixTile : selected;
            double t = seconds * speed;
            float a = (float) (t * 0.72 + phase);
            double width = radius * 2.0 * spacing, vertical = height * 2.0 * heightSpacing;
            // Each slot describes a drifting lattice in world coordinates. Only its nearest copy can be visible.
            // A copy wraps beyond the faded boundary, leaving already visible particles stationary when the eye moves.
            float x = nearest(originX * width + t * 0.26 + 0.39 * Mth.sin(a) - camera.pos.x, width);
            float z = nearest(originZ * width - t * 0.14 + 0.47 * Mth.cos(a * 0.76f + phase) - camera.pos.z, width);
            float lift = height * 0.18f;
            float y = nearest(originY * vertical + t * 0.12 + 0.42 * Mth.sin(a * 1.13f - phase)
                    - camera.pos.y - lift, vertical) + lift;
            float distSq = x * x + y * y + z * z;
            if (distSq >= radius * radius || Math.abs(y - lift) >= height) return false;
            float near = Math.max(0.34f, diameter * 0.85f);
            float distance = Mth.sqrt(distSq);
            if (distance <= near) return false;
            camera.viewRotationMatrix.transformPosition(x, y, z, view);
            float depth = -view.z;
            halfSize = diameter * 0.5f * sizeScale;
            if (depth <= 0.06f || Math.abs(view.x) * Math.abs(camera.projectionMatrix.m00()) > depth * 1.20f + diameter
                    || Math.abs(view.y) * Math.abs(camera.projectionMatrix.m11()) > depth * 1.20f + diameter) return false;
            float fade = smooth((radius - distance) / (radius * 0.28f))
                    * smooth((height - Math.abs(y - lift)) / (height * 0.25f))
                    * smooth((distance - near) / (0.50f + diameter));
            float pulse = tile == WorldParticlesModule.Mode.FIREFLY.tile() ? 0.72f + 0.27f * Mth.sin(a * 2.65f)
                    : 0.92f + 0.07f * Mth.sin(a * 1.43f);
            alpha = Math.round(fade * pulse * 255f);
            if (tile == WorldParticlesModule.Mode.SNOWFLAKE.tile() || tile == WorldParticlesModule.Mode.STAR.tile()) {
                roll = phase + (float) (t * 0.28) * rotation;
            } else {
                roll = (0.12f * Mth.sin(phase) + 0.20f * Mth.sin(a)) * rotation;
            }
            return alpha > 1;
        }

        void write(ByteBuffer out, int rgb) {
            float c = Mth.cos(roll) * halfSize, s = Mth.sin(roll) * halfSize;
            float inset = 0.5f / TILE_PIXELS;
            int column = tile % COLUMNS, row = tile / COLUMNS;
            float u0 = (column + inset) / COLUMNS, u1 = (column + 1 - inset) / COLUMNS;
            float v0 = (row + inset) / ROWS, v1 = (row + 1 - inset) / ROWS;
            vertex(out, view.x - c - s, view.y - s + c, u0, v0, rgb);
            vertex(out, view.x - c + s, view.y - s - c, u0, v1, rgb);
            vertex(out, view.x + c + s, view.y + s - c, u1, v1, rgb);
            vertex(out, view.x + c - s, view.y + s + c, u1, v0, rgb);
        }

        private void vertex(ByteBuffer out, float x, float y, float u, float v, int rgb) {
            out.putFloat(x).putFloat(y).putFloat(view.z).putFloat(u).putFloat(v)
                    .put((byte) (rgb >>> 16)).put((byte) (rgb >>> 8)).put((byte) rgb).put((byte) alpha);
        }
        private static double fraction(double number) { return number - Math.floor(number); }
        private static float nearest(double delta, double period) { return (float) (delta - period * Math.floor(delta / period + 0.5)); }
        private static float smooth(float number) {
            float x = Mth.clamp(number, 0f, 1f);
            return x * x * (3f - 2f * x);
        }
    }
}
