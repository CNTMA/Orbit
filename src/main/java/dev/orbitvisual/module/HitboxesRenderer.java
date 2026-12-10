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
import dev.orbitvisual.OrbitVisual;
import dev.orbitvisual.mixin.RenderPipelinesAccess;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.util.ARGB;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;

public final class HitboxesRenderer {
    private record Box(AABB bounds, double distance, float opacity) {}
    private record Frame(List<Box> boxes, int upperColor, int lowerColor, float fill, float width, float bloom) {}

    private static final RenderStateDataKey<Frame> FRAME = RenderStateDataKey.create(() -> "Orbit player hitboxes");
    private static final RenderPipeline PIPELINE = RenderPipelinesAccess.orbitvisual$register(RenderPipeline.builder()
            .withLocation(OrbitVisual.id("pipeline/hitboxes"))
            .withVertexShader(OrbitVisual.id("core/world_particles"))
            .withFragmentShader(OrbitVisual.id("core/hitboxes"))
            .withBindGroupLayout(BindGroupLayouts.PROJECTION)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
            .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLES).withCull(false).build());

    // Corner indices use bit 0 for X, bit 1 for Y and bit 2 for Z.
    private static final int[][] FACES = {
            {0, 4, 6, 2}, {1, 3, 7, 5}, {0, 1, 5, 4}, {2, 6, 7, 3}, {0, 2, 3, 1}, {4, 5, 7, 6}
    };
    private static final int STRIDE = 24;
    private static final int MAX_VERTICES = (3 + 12) * 4;
    private static final float NEAR = .05f;

    private HitboxesRenderer() {}

    public static void initialize(HitboxesModule module) {
        LevelExtractionEvents.END_EXTRACTION.register(ctx -> {
            var client = Minecraft.getInstance();
            var state = ctx.levelState();
            var camera = state.cameraRenderState;
            if (!module.enabled() || client.player == null || !camera.initialized) {
                state.setData(FRAME, null);
                return;
            }
            var boxes = new ArrayList<Box>();
            var frustum = new WeatherFrustum(camera);
            Vec3 eye = camera.pos;
            int range = module.range();
            for (var player : ctx.level().players()) {
                if ((camera.isFirstPerson && player == client.getCameraEntity()) || player.isRemoved()
                        || player.isSpectator() || player.isInvisibleTo(client.player) || !player.isAlive()) continue;
                var offset = player.getPosition(state.worldPartialTicks).subtract(player.position());
                AABB bounds = player.getBoundingBox().move(offset);
                Vec3 center = bounds.getCenter();
                double distanceSq = eye.distanceToSqr(center);
                if (distanceSq >= range * range || bounds.contains(eye)) continue;
                if (!frustum.clip((float)(center.x - eye.x), (float)(center.z - eye.z),
                        (float)bounds.getXsize() * .5f + .15f, (float)bounds.getZsize() * .5f + .15f,
                        (float)(bounds.minY - eye.y) - .15f, (float)(bounds.maxY - eye.y) + .15f)) continue;
                float fade = (float)Math.min(1, (range - Math.sqrt(distanceSq)) / Math.min(7, range * .18));
                boxes.add(new Box(bounds, distanceSq, fade * fade * (3 - 2 * fade)));
            }
            if (boxes.isEmpty()) {
                state.setData(FRAME, null);
                return;
            }
            boxes.sort(Comparator.comparingDouble(Box::distance).reversed());
            var theme = ThemeModule.active();
            int lower = ARGB.srgbLerp(.30f, 0xff000000 | theme.accent, 0xff000000 | theme.glass);
            state.setData(FRAME, new Frame(List.copyOf(boxes), theme.accent, lower,
                    module.fill(), module.edgeWidth(), module.bloom()));
        });
    }

    public static void render(RenderTarget target, LevelRenderState world) {
        var frame = world.getData(FRAME);
        if (frame == null || target.getDepthTextureView() == null || target.height < 1) return;
        var pipeline = RenderSystem.getCompiledPipelineNullable(PIPELINE);
        if (pipeline == null) return;
        var encoder = RenderSystem.getDevice().createCommandEncoder();
        GpuBufferSlice geometry;
        int vertices;
        try (var mapped = encoder.transientMemory().allocateGpuMapped(frame.boxes.size() * MAX_VERTICES * STRIDE,
                4, GpuBuffer.USAGE_VERTEX)) {
            var out = mapped.data();
            var mesh = new Mesh(frame, world.cameraRenderState, target.height, out);
            for (var box : frame.boxes) mesh.write(box);
            vertices = out.position() / STRIDE;
            geometry = mapped.slice();
        }
        if (vertices == 0) return;
        var indices = WeatherQuads.prepare(vertices, true);
        try (var pass = encoder.createRenderPass(() -> "Orbit player hitboxes", target.getColorTextureView(),
                Optional.empty(), target.getDepthTextureView(), OptionalDouble.empty())) {
            pass.setPipeline(pipeline);
            pass.setUniform("Projection", RenderSystem.getProjectionMatrixBuffer());
            pass.setVertexBuffer(0, geometry);
            WeatherQuads.draw(pass, vertices, indices);
        }
    }

    private static final class Mesh {
        private final Frame frame;
        private final CameraRenderState camera;
        private final ByteBuffer out;
        private final Vector3f[] corner = new Vector3f[8];
        private final Vector3f start = new Vector3f(), end = new Vector3f();
        private final float pixelScale, extent;

        Mesh(Frame frame, CameraRenderState camera, int height, ByteBuffer out) {
            this.frame = frame;
            this.camera = camera;
            this.out = out;
            for (int i = 0; i < corner.length; i++) corner[i] = new Vector3f();
            extent = 2 + 7 * frame.bloom;
            // A stable screen-space rim stays visible when the player is several chunks away.
            pixelScale = Math.max(.75f, height / 900f) * frame.width * extent
                    / (height * Math.max(.01f, Math.abs(camera.projectionMatrix.m11())));
        }

        void write(Box box) {
            var b = box.bounds;
            Vec3 eye = camera.pos;
            for (int i = 0; i < 8; i++) {
                double x = ((i & 1) == 0 ? b.minX : b.maxX) - eye.x;
                double y = ((i & 2) == 0 ? b.minY : b.maxY) - eye.y;
                double z = ((i & 4) == 0 ? b.minZ : b.maxZ) - eye.z;
                camera.viewRotationMatrix.transformPosition((float)x, (float)y, (float)z, corner[i]);
            }
            if (frame.fill > 0) {
                if (eye.x < b.minX) face(0, box); else if (eye.x > b.maxX) face(1, box);
                if (eye.y < b.minY) face(2, box); else if (eye.y > b.maxY) face(3, box);
                if (eye.z < b.minZ) face(4, box); else if (eye.z > b.maxZ) face(5, box);
            }
            for (int i = 0; i < 8; i++) {
                for (int axis = 1; axis <= 4; axis <<= 1)
                    if ((i & axis) == 0) edge(i, i | axis, box.opacity);
            }
        }

        private int color(int cornerIndex) {
            return (cornerIndex & 2) == 0 ? frame.lowerColor : frame.upperColor;
        }

        private void face(int side, Box box) {
            float opacity = box.opacity * frame.fill * (side < 2 ? .82f : 1);
            for (int i : FACES[side]) {
                var p = corner[i];
                vertex(p.x, p.y, p.z, (i & 2) == 0 ? 0 : 1, -1, color(i), opacity);
            }
        }

        private void edge(int from, int to, float opacity) {
            start.set(corner[from]);
            end.set(corner[to]);
            if (start.z >= -NEAR && end.z >= -NEAR) return;
            int colorStart = color(from), colorEnd = color(to);
            if (start.z > -NEAR) {
                float t = (-NEAR - start.z) / (end.z - start.z);
                start.lerp(end, t);
                colorStart = ARGB.srgbLerp(t, colorStart, colorEnd);
            } else if (end.z > -NEAR) {
                float t = (-NEAR - end.z) / (start.z - end.z);
                end.lerp(start, t);
                colorEnd = ARGB.srgbLerp(t, colorEnd, colorStart);
            }
            float dx = end.x / -end.z - start.x / -start.z;
            float dy = end.y / -end.z - start.y / -start.z;
            float length = (float)Math.hypot(dx, dy);
            if (length < 1e-6f) return;
            float nx = -dy / length * pixelScale, ny = dx / length * pixelScale;
            rim(start, -nx, -ny, -extent, colorStart, opacity);
            rim(end, -nx, -ny, -extent, colorEnd, opacity);
            rim(end, nx, ny, extent, colorEnd, opacity);
            rim(start, nx, ny, extent, colorStart, opacity);
        }

        private void rim(Vector3f p, float nx, float ny, float u, int color, float opacity) {
            vertex(p.x + nx * -p.z, p.y + ny * -p.z, p.z, u, frame.bloom, color, opacity);
        }

        private void vertex(float x, float y, float z, float u, float v, int color, float opacity) {
            out.putFloat(x).putFloat(y).putFloat(z).putFloat(u).putFloat(v)
                    .put((byte)(color >>> 16)).put((byte)(color >>> 8)).put((byte)color)
                    .put((byte)Math.round(255 * opacity));
        }
    }
}
