package dev.orbitvisual.module;

import com.mojang.blaze3d.buffers.Std140Builder;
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
import net.minecraft.util.ARGB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.nio.ByteBuffer;
import java.util.Optional;
import java.util.OptionalDouble;

public final class TrailsRenderer {
    private static final RenderStateDataKey<TrailsModule.Frame> FRAME = RenderStateDataKey.create(() -> "Orbit trails");
    private static final RenderPipeline PIPELINE = RenderPipelinesAccess.orbitvisual$register(RenderPipeline.builder()
            .withLocation(OrbitVisual.id("pipeline/trails"))
            .withVertexShader(OrbitVisual.id("core/target_effect")).withFragmentShader(OrbitVisual.id("core/trails"))
            .withBindGroupLayout(BindGroupLayouts.PROJECTION)
            .withBindGroupLayout(BindGroupLayout.builder().withUniform("TargetView", UniformType.UNIFORM_BUFFER).build())
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
            .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLES).withCull(false).build());

    private static final int LANES = 3, MAX_STARS_PER_SEGMENT = 4, STRIDE = 24;
    private static final Vec3 UP = new Vec3(0, 1, 0);

    private TrailsRenderer() {}

    public static void initialize(TrailsModule module) {
        ClientTickEvents.END_CLIENT_TICK.register(module::tick);
        LevelExtractionEvents.END_EXTRACTION.register(ctx -> {
            var state = ctx.levelState();
            boolean visible = module.firstPerson() || !state.cameraRenderState.isFirstPerson;
            state.setData(FRAME, visible ? module.frame(ctx.level(), state.worldPartialTicks) : null);
        });
    }

    public static void render(RenderTarget target, LevelRenderState world) {
        var frame = world.getData(FRAME);
        var camera = world.cameraRenderState;
        if (frame == null || !camera.initialized || target.getDepthTextureView() == null) return;
        var pipeline = RenderSystem.getCompiledPipelineNullable(PIPELINE);
        if (pipeline == null) return;
        var device = RenderSystem.getDevice();
        var encoder = device.createCommandEncoder();
        int segments = frame.samples().size() - 1;
        int maxQuads = segments * (2 * LANES + (frame.density() == 0 ? 0 : MAX_STARS_PER_SEGMENT));
        GpuBufferSlice vertices;
        int count;
        try (var mapped = encoder.transientMemory().allocateGpuMapped(maxQuads * 4 * STRIDE, 4, GpuBuffer.USAGE_VERTEX)) {
            var out = mapped.data();
            new Mesh(out, frame, camera).write();
            count = out.position() / STRIDE;
            vertices = mapped.slice();
        }
        if (count == 0) return;
        GpuBufferSlice view;
        try (var mapped = encoder.transientMemory().allocateGpuMapped(64,
                device.getDeviceInfo().limits().minUniformOffsetAlignment(), GpuBuffer.USAGE_UNIFORM)) {
            Std140Builder.intoBuffer(mapped.data()).putMat4f(camera.viewRotationMatrix);
            view = mapped.slice();
        }
        var indices = WeatherQuads.prepare(count, true);
        try (var pass = encoder.createRenderPass(() -> "Orbit star trails", target.getColorTextureView(),
                Optional.empty(), target.getDepthTextureView(), OptionalDouble.empty())) {
            pass.setPipeline(pipeline);
            pass.setUniform("Projection", RenderSystem.getProjectionMatrixBuffer());
            pass.setUniform("TargetView", view);
            pass.setVertexBuffer(0, vertices);
            WeatherQuads.draw(pass, count, indices);
        }
    }

    private record Section(Vec3 left, Vec3 ridge, Vec3 right, float distance, int alpha) {}

    private static final class Mesh {
        private final ByteBuffer out;
        private final TrailsModule.Frame frame;
        private final Vec3 eye, cameraRight, cameraUp;

        Mesh(ByteBuffer out, TrailsModule.Frame frame, CameraRenderState camera) {
            this.out = out;
            this.frame = frame;
            eye = camera.pos;
            cameraRight = new Vec3(camera.orientation.transform(new Vector3f(1, 0, 0)));
            cameraUp = new Vec3(camera.orientation.transform(new Vector3f(0, 1, 0)));
        }

        void write() {
            var points = frame.samples();
            var previous = points.getFirst();
            Section[] edges = new Section[LANES];
            for (int lane = 0; lane < LANES; lane++) edges[lane] = section(previous, lane);
            for (int i = 1; i < points.size(); i++) {
                var point = points.get(i);
                if (point.tick() > frame.now()) {
                    point = previous.between(point, (frame.now() - previous.tick()) / (point.tick() - previous.tick()));
                }
                boolean moving = point.distance() - previous.distance() > .0001;
                for (int lane = 0; lane < LANES; lane++) {
                    var end = section(point, lane);
                    if (moving && end.alpha > 1) ribbon(edges[lane], end, lane);
                    edges[lane] = end;
                }
                if (moving && frame.density() > 0) stars(previous, point);
                previous = point;
            }
        }

        private double life(double tick) {
            return Math.clamp(1 - (frame.now() - tick) / frame.life(), 0, 1);
        }

        private Section section(TrailsModule.Sample p, int lane) {
            double life = life(p.tick());
            double phase = p.distance() * 1.65 + lane * Math.TAU / LANES;
            double sin = Math.sin(phase), cos = Math.cos(phase);
            var side = p.side();
            var center = p.pos().add(side.scale(.15 * sin)).add(0, .19 * cos + (1 - lane) * .065, 0);
            double half = (.155 - lane * .046) * frame.width() * Math.sqrt(life);
            double roll = .68 * sin + lane * .44;
            var across = UP.scale(Math.cos(roll) * half).add(side.scale(Math.sin(roll) * half));
            var ridge = center.add(side.scale(.26 * half * Math.cos(roll))).add(0, -.26 * half * Math.sin(roll), 0);
            int alpha = (int) (249 * life * (2 - life));
            double origin = Math.floor(frame.samples().getFirst().distance() / 256) * 256;
            return new Section(center.subtract(across), ridge, center.add(across), (float)(p.distance() - origin), alpha);
        }

        private void ribbon(Section a, Section b, int lane) {
            int color = ARGB.srgbLerp(lane * .37f, frame.color(), frame.secondary());
            vertex(a.left, -1, a.distance, color, a.alpha);
            vertex(b.left, -1, b.distance, color, b.alpha);
            vertex(b.ridge, 0, b.distance, color, b.alpha);
            vertex(a.ridge, 0, a.distance, color, a.alpha);
            vertex(a.ridge, 0, a.distance, color, a.alpha);
            vertex(b.ridge, 0, b.distance, color, b.alpha);
            vertex(b.right, 1, b.distance, color, b.alpha);
            vertex(a.right, 1, a.distance, color, a.alpha);
        }

        private void stars(TrailsModule.Sample a, TrailsModule.Sample b) {
            // Distance-based seeds keep the same star anchored while its two endpoints age.
            int density = frame.density();
            long first = (long)Math.floor(a.distance() * density) + 1;
            long last = Math.min((long)Math.floor(b.distance() * density), first + MAX_STARS_PER_SEGMENT - 1);
            for (long index = first; index <= last; index++) {
                double f = (index / (double)density - a.distance()) / (b.distance() - a.distance());
                var p = a.between(b, f);
                double life = life(p.tick()), age = (frame.now() - p.tick()) * .05;
                double angle = index * 2.399963, dy = Math.sin(angle * 2.71);
                var center = p.pos().add(p.side().scale(Math.cos(angle) * (.21 + age * .19)))
                        .add(0, .30 * dy + age * (.08 + .07 * dy), 0);
                double twinkle = .5 + .5 * Math.sin(angle + age * 6);
                double size = (.078 + .058 * twinkle) * frame.starSize() * Math.sqrt(life);
                double roll = angle + age * .65, x = size * Math.cos(roll), y = size * Math.sin(roll);
                var horizontal = cameraRight.scale(x).add(cameraUp.scale(y));
                var vertical = cameraUp.scale(x).subtract(cameraRight.scale(y));
                int alpha = (int)(life * (172 + 83 * twinkle));
                int color = (index & 1) == 0 ? frame.color() : frame.secondary();
                int shape = index % 3 == 0 ? 8 : 4;
                vertex(center.subtract(horizontal).subtract(vertical), shape-1, -1, color, alpha);
                vertex(center.add(horizontal).subtract(vertical), shape+1, -1, color, alpha);
                vertex(center.add(horizontal).add(vertical), shape+1, 1, color, alpha);
                vertex(center.subtract(horizontal).add(vertical), shape-1, 1, color, alpha);
            }
        }

        private void vertex(Vec3 p, float u, float v, int rgb, int alpha) {
            out.putFloat((float)(p.x - eye.x)).putFloat((float)(p.y - eye.y)).putFloat((float)(p.z - eye.z))
                    .putFloat(u).putFloat(v).put((byte)(rgb >>> 16)).put((byte)(rgb >>> 8)).put((byte)rgb).put((byte)alpha);
        }
    }
}
