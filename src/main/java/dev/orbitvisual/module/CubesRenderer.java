package dev.orbitvisual.module;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.pipeline.*;
import dev.orbitvisual.OrbitVisual;
import dev.orbitvisual.mixin.RenderPipelinesAccess;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.awt.Color;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Random;

public final class CubesRenderer {
    private record Frame(int count, float radius, float size, float glow, int color, double time) {}
    private static final RenderStateDataKey<Frame> FRAME = RenderStateDataKey.create(() -> "Orbit floating cubes");
    private static final RenderPipeline PIPELINE = RenderPipelinesAccess.orbitvisual$register(RenderPipeline.builder()
            .withLocation(OrbitVisual.id("pipeline/cubes")).withVertexShader(OrbitVisual.id("core/world_particles"))
            .withFragmentShader(OrbitVisual.id("core/cubes")).withBindGroupLayout(BindGroupLayouts.PROJECTION)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
            .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLES).withCull(false).build());

    private static final int[] FACES = {0,2,3,1, 4,5,7,6, 0,4,6,2, 1,3,7,5, 0,1,5,4, 2,6,7,3};
    private static Cube[] cubes;
    private static long[] order;
    private static double lastTick = Double.NaN, time;

    private CubesRenderer() {}

    public static void initialize(CubesModule module) {
        cubes = new Cube[module.sliders().getFirst().max()];
        order = new long[cubes.length];
        for (int i = 0; i < cubes.length; i++) cubes[i] = new Cube(i);
        LevelExtractionEvents.END_EXTRACTION.register(ctx -> {
            var state = ctx.levelState();
            var player = Minecraft.getInstance().player;
            if (!module.enabled() || player == null) {
                lastTick = Double.NaN;
                state.setData(FRAME, null);
                return;
            }
            double tick = player.tickCount + (double)state.worldPartialTicks;
            double elapsed = tick - lastTick;
            if (elapsed >= 0 && elapsed < 40) time += elapsed * module.value(3) / 2000.0;
            lastTick = tick;
            int color = Color.HSBtoRGB(module.value(5) / 360f, .86f, 1);
            state.setData(FRAME, new Frame(module.value(0), module.value(1), module.value(2) * .01f,
                    module.value(4) * .01f, color, time));
        });
    }

    public static void render(RenderTarget target, LevelRenderState world) {
        var frame = world.getData(FRAME);
        var camera = world.cameraRenderState;
        if (frame == null || !camera.initialized || target.getDepthTextureView() == null) return;
        var pipeline = RenderSystem.getCompiledPipelineNullable(PIPELINE);
        if (pipeline == null) return;
        int visible = 0;
        for (int i = 0; i < frame.count; i++) {
            var cube = cubes[i];
            if (cube.locate(frame, camera)) order[visible++] = ((long)Float.floatToRawIntBits(-cube.center.z) << 32) | i;
        }
        if (visible == 0) return;
        Arrays.sort(order, 0, visible);
        int vertices = visible * (frame.glow > 0 ? 28 : 24);
        var encoder = RenderSystem.getDevice().createCommandEncoder();
        GpuBufferSlice slice;
        try (var mapped = encoder.transientMemory().allocateGpuMapped(vertices * 24, 4, GpuBuffer.USAGE_VERTEX)) {
            var out = mapped.data();
            for (int i = visible - 1; i >= 0; i--) cubes[(int)order[i]].write(out, frame, camera);
            slice = mapped.slice();
        }
        var indices = WeatherQuads.prepare(vertices, true);
        try (var pass = encoder.createRenderPass(() -> "Orbit floating cubes", target.getColorTextureView(),
                Optional.empty(), target.getDepthTextureView(), OptionalDouble.empty())) {
            pass.setPipeline(pipeline);
            pass.setUniform("Projection", RenderSystem.getProjectionMatrixBuffer());
            pass.setVertexBuffer(0, slice);
            WeatherQuads.draw(pass, vertices, indices);
        }
    }

    private static final class Cube {
        private final double x0, y0, z0, phase, speed, scale;
        private final Vector3f center = new Vector3f();
        private final Vector3f[] corner = new Vector3f[8];
        private final Quaternionf spin = new Quaternionf();
        private float half, opacity;

        Cube(int index) {
            var rng = new Random(0x35fe9982L + index * 0x9E3779B97F4A7C15L);
            x0 = rng.nextDouble();
            y0 = rng.nextDouble();
            z0 = rng.nextDouble();
            phase = rng.nextDouble() * Math.TAU;
            speed = .55 + rng.nextDouble() * .75;
            scale = .65 + rng.nextDouble() * .8;
            Arrays.setAll(corner, i -> new Vector3f());
        }

        boolean locate(Frame frame, CameraRenderState cam) {
            double t = frame.time * speed, radius = frame.radius, height = radius * .52;
            // Select the nearest periodic copy of this world-space cube. It fades before wrapping.
            double x = wrap(2 * radius * x0 - cam.pos.x + .46 * Math.sin(t * .38 + phase), 2 * radius);
            double y = wrap(2 * height * y0 - cam.pos.y + .46 * Math.sin(t * .65 + phase * 3), 2 * height);
            double z = wrap(2 * radius * z0 - cam.pos.z + .40 * Math.cos(t * .32 + phase), 2 * radius);
            double distance = Math.sqrt(x * x + y * y + z * z);
            half = (float)(frame.size * scale * .5);
            opacity = (float)(Math.clamp((radius - distance) / (radius * .19), 0, 1)
                    * Math.clamp((height - Math.abs(y)) / (height * .26), 0, 1)
                    * Math.clamp((distance - half * 2 - .25) / .7, 0, 1));
            if (opacity < .01f) return false;
            cam.viewRotationMatrix.transformPosition((float)x, (float)y, (float)z, center);
            float margin = half * 3.6f, depth = -center.z;
            return depth > .06f && Math.abs(center.x * cam.projectionMatrix.m00()) < depth + margin * 2
                    && Math.abs(center.y * cam.projectionMatrix.m11()) < depth + margin * 2;
        }

        void write(ByteBuffer out, Frame frame, CameraRenderState cam) {
            if (frame.glow > 0) {
                float r = half * 3.6f;
                int alpha = Math.round(255 * opacity * frame.glow);
                vertex(out, center.x - r, center.y - r, center.z, 3, -1, frame.color, alpha);
                vertex(out, center.x + r, center.y - r, center.z, 5, -1, frame.color, alpha);
                vertex(out, center.x + r, center.y + r, center.z, 5, 1, frame.color, alpha);
                vertex(out, center.x - r, center.y + r, center.z, 3, 1, frame.color, alpha);
            }
            double t = frame.time * speed;
            spin.rotationXYZ((float)(phase + .37 * t), (float)(phase * 2 + .58 * t), (float)(phase * 3 - .23 * t));
            for (int i = 0; i < 8; i++) {
                var p = corner[i].set((i & 1) == 0 ? -half : half, (i & 2) == 0 ? -half : half, (i & 4) == 0 ? -half : half);
                cam.viewRotationMatrix.transformDirection(spin.transform(p)).add(center);
            }
            int alpha = Math.round(255 * opacity);
            for (int i = 0; i < FACES.length; i++) {
                var p = corner[FACES[i]];
                int k = i % 4;
                vertex(out, p.x, p.y, p.z, k == 1 || k == 2 ? 1 : -1, k < 2 ? -1 : 1, frame.color, alpha);
            }
        }

        private static double wrap(double x, double period) { return x - period * Math.floor(x / period + .5); }
    }

    private static void vertex(ByteBuffer out, float x, float y, float z, float u, float v, int rgb, int alpha) {
        out.putFloat(x).putFloat(y).putFloat(z).putFloat(u).putFloat(v)
                .put((byte)(rgb >>> 16)).put((byte)(rgb >>> 8)).put((byte)rgb).put((byte)alpha);
    }
}
