package dev.orbitvisual.module;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.pipeline.*;
import dev.orbitvisual.OrbitVisual;
import dev.orbitvisual.mixin.RenderPipelinesAccess;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import org.joml.Vector3f;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;

import static dev.orbitvisual.module.TotemEffectModule.Mode;

public final class TotemEffectRenderer {
    private static final RenderStateDataKey<List<TotemEffectModule.Frame>> FRAMES =
            RenderStateDataKey.create(() -> "Orbit totem effects");
    private static final RenderPipeline PIPELINE = RenderPipelinesAccess.orbitvisual$register(RenderPipeline.builder()
            .withLocation(OrbitVisual.id("pipeline/totem_effect"))
            .withVertexShader(OrbitVisual.id("core/totem_effect")).withFragmentShader(OrbitVisual.id("core/totem_effect"))
            .withBindGroupLayout(BindGroupLayouts.PROJECTION).withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
            .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLES).withCull(false).build());

    private static final int MAX_QUADS = 30;

    private TotemEffectRenderer() {}

    public static void initialize(TotemEffectModule module) {
        ClientTickEvents.END_CLIENT_TICK.register(module::advance);
        LevelExtractionEvents.END_EXTRACTION.register(ctx -> {
            var state = ctx.levelState();
            state.setData(FRAMES, module.frames(ctx.level(), state.worldPartialTicks, state.cameraRenderState.isFirstPerson));
        });
    }

    public static void render(RenderTarget target, LevelRenderState world) {
        var frames = world.getData(FRAMES);
        var camera = world.cameraRenderState;
        if (frames == null || frames.isEmpty() || !camera.initialized || target.getDepthTextureView() == null) return;
        var pipeline = RenderSystem.getCompiledPipelineNullable(PIPELINE);
        if (pipeline == null) return;
        if (frames.size() > 1) {
            frames = new ArrayList<>(frames);
            frames.sort(Comparator.comparingDouble(f -> f.firstPerson() ? 0 : -f.origin().distanceToSqr(camera.pos)));
        }
        var encoder = RenderSystem.getDevice().createCommandEncoder();
        GpuBufferSlice vertices;
        int count;
        try (var mapped = encoder.transientMemory().allocateGpuMapped(frames.size() * MAX_QUADS * 4 * 24, 4, GpuBuffer.USAGE_VERTEX)) {
            var buffer = mapped.data();
            var mesh = new Mesh(buffer, camera);
            for (var frame : frames) mesh.write(frame);
            count = buffer.position() / 24;
            vertices = mapped.slice();
        }
        if (count == 0) return;
        var indices = WeatherQuads.prepare(count, true);
        try (var pass = encoder.createRenderPass(() -> "Orbit totem revival", target.getColorTextureView(),
                Optional.empty(), target.getDepthTextureView(), OptionalDouble.empty())) {
            pass.setPipeline(pipeline);
            pass.setUniform("Projection", RenderSystem.getProjectionMatrixBuffer());
            pass.setVertexBuffer(0, vertices);
            WeatherQuads.draw(pass, count, indices);
        }
    }

    private static final class Mesh {
        private final ByteBuffer out;
        private final CameraRenderState camera;
        private final Vector3f base = new Vector3f(), point = new Vector3f(), previous = new Vector3f();
        private final Vector3f xAxis = new Vector3f(), up = new Vector3f(), zAxis = new Vector3f();
        private final Vector3f horizontal = new Vector3f(), vertical = new Vector3f();
        private byte clock, seed, mode, local;
        private float scale;

        Mesh(ByteBuffer out, CameraRenderState camera) { this.out = out; this.camera = camera; }

        void write(TotemEffectModule.Frame f) {
            var t = f.progress();
            if (t <= 0 || t >= 1) return;
            clock = (byte)Math.round(t * 255);
            seed = (byte)Math.round(f.seed() * 255);
            mode = (byte)f.mode().ordinal();
            local = (byte)(f.firstPerson() ? 255 : 0);
            if (f.firstPerson()) {
                // Use projected dimensions so the flourish remains beside the crosshair at any FOV.
                float depth = .80f;
                float halfHeight = depth / Math.max(.1f, Math.abs(camera.projectionMatrix.m11()));
                float halfWidth = depth / Math.max(.1f, Math.abs(camera.projectionMatrix.m00()));
                base.set(-.58f * halfWidth, -.34f * halfHeight, -depth);
                scale = Math.min(.255f * halfHeight, .23f * halfWidth);
                xAxis.set(1, 0, 0); up.set(0, 1, 0); zAxis.set(0, -.32f, .50f);
            } else {
                var p = f.origin();
                camera.viewRotationMatrix.transformPosition((float)(p.x-camera.pos.x), (float)(p.y-camera.pos.y),
                        (float)(p.z-camera.pos.z), base);
                scale = Math.clamp(Math.max(f.height(), f.width() * .82f), .80f, 4.5f);
                if (base.z > scale * 3 || -base.z > 128) return;
                camera.viewRotationMatrix.transformDirection(xAxis.set(1,0,0));
                camera.viewRotationMatrix.transformDirection(up.set(0,1,0));
                camera.viewRotationMatrix.transformDirection(zAxis.set(0,0,1));
            }
            // The ring lies in the world X/Z plane; sparks pass in front of and behind the survivor.
            point.set(base).fma(scale * .035f, up);
            float radius = scale * (f.mode() == Mode.EXPLOSION ? 1.8f : .91f);
            quad(point, horizontal.set(xAxis).mul(radius), vertical.set(zAxis).mul(radius), 1);
            float size, lift;
            switch (f.mode()) {
                case PHOENIX -> { size = 1.04f; lift = .64f + t * (1.2f + .3f * t); }
                case EXPLOSION -> { size = 1.22f; lift = .57f + t * .16f; }
                case SOUL -> { size = .66f; lift = .75f + t * 1.58f; }
                default -> throw new AssertionError(f.mode());
            }
            point.set(base).fma(scale * lift, up);
            if (f.mode() == Mode.SOUL) point.fma(scale * .16f * (float)Math.sin(t*5.7 + f.seed()*3), xAxis);
            point.z += scale * .09f;
            quad(point, horizontal.set(size*scale,0,0), vertical.set(0,size*scale,0), 0);

            int particles = f.mode() == Mode.EXPLOSION ? MAX_QUADS - 2 : 18;
            for (int i = 0; i < particles; i++) {
                double phase = i * 2.39996323 + f.seed() * Math.TAU;
                double variation = .5 + .5*Math.sin(i * 48.57 + f.seed()*17);
                float start = (float)variation * (f.mode() == Mode.EXPLOSION ? .13f : .39f);
                float age = (t - start) / (1 - start);
                if (age <= 0) continue;
                locate(point, f.mode(), age, phase, variation);
                locate(previous, f.mode(), Math.max(0, age - .035f), phase, variation);
                float dx = point.x - previous.x, dy = point.y - previous.y;
                float length = Math.max(.0001f, (float)Math.sqrt(dx*dx + dy*dy));
                float width = scale * (.024f + .015f*(float)variation) * (1-age) * Math.min(1,age*18);
                float streak = width * (f.mode() == Mode.EXPLOSION ? 3.6f : 1.9f);
                horizontal.set(dy / length * width, -dx / length * width, 0);
                vertical.set(dx / length * streak, dy / length * streak, 0);
                quad(point, horizontal, vertical, 2);
            }
        }

        private void locate(Vector3f dest, Mode kind, float t, double a, double v) {
            double radius, height;
            switch (kind) {
                case EXPLOSION -> {
                    radius = (.51 + v * 1.04) * t * (2-t);
                    height = .57 + (Math.sin(a*4.3)*.52 + .75) * t * (2-t) - .74*t*t;
                }
                case PHOENIX -> {
                    radius = .22 + .70*v + .13*t;
                    a += .68*t;
                    height = .45 + .62*v + (1.4 + .44*v)*t;
                }
                case SOUL -> {
                    radius = (.32+.37*v) * (1-.76*t);
                    a += t * (3.4+1.6*v);
                    height = .18 + .4*v + t*(1.9+.3*v);
                }
                default -> throw new AssertionError(kind);
            }
            dest.set(base).fma((float)(Math.cos(a)*radius)*scale, xAxis).fma((float)height*scale, up)
                    .fma((float)(Math.sin(a)*radius)*scale, zAxis);
        }

        private void quad(Vector3f c, Vector3f h, Vector3f v, int layer) {
            for (int i=0; i<4; i++) {
                int x = i == 1 || i == 2 ? 1 : -1, y = i < 2 ? -1 : 1;
                out.putFloat(c.x+x*h.x+y*v.x).putFloat(c.y+x*h.y+y*v.y).putFloat(c.z+x*h.z+y*v.z)
                        .putFloat(layer*4+x).putFloat(y).put(clock).put(seed).put(mode).put(local);
            }
        }
    }
}
