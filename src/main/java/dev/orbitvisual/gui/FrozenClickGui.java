package dev.orbitvisual.gui;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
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
import com.mojang.renderpearl.api.textures.FilterMode;
import dev.orbitvisual.OrbitVisual;
import dev.orbitvisual.mixin.RenderPipelinesAccess;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.Optional;
import java.util.OptionalDouble;

public final class FrozenClickGui {
    private static final long LIFETIME = 1_000_000_000L;
    private static final long FADE_TIME = 190_000_000L;
    private static final float DISTANCE = 2.25f;
    private static final String UNIFORM = "OrbitFrozenPanel";
    private static final int UNIFORM_BYTES = 144;
    private static final RenderPipeline PIPELINE = RenderPipelinesAccess.orbitvisual$register(RenderPipeline.builder()
            .withLocation(OrbitVisual.id("pipeline/frozen_clickgui"))
            .withVertexShader(OrbitVisual.id("core/frozen_clickgui"))
            .withFragmentShader(OrbitVisual.id("core/frozen_clickgui"))
            .withBindGroupLayout(BindGroupLayouts.PROJECTION)
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withBindGroupLayout(BindGroupLayout.builder().withUniform(UNIFORM, UniformType.UNIFORM_BUFFER).build())
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT_PREMULTIPLIED_ALPHA))
            .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
            .withCull(false).withPrimitiveTopology(PrimitiveTopology.TRIANGLE_STRIP).build());

    private static final Matrix4f shownProjection = new Matrix4f();
    private static final Matrix4f shownView = new Matrix4f();
    private static Vec3 shownEye;
    private static ClientLevel shownLevel;
    private static long closedAt;
    private static ClickGuiCapture.Snapshot snapshot;
    private static Vec3[] corners;

    private FrozenClickGui() {}

    public static void initialize() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (closedAt != 0 && !visible(client, System.nanoTime())) clear();
        });
    }

    public static void onOpen() {
        clear();
    }

    /** The world projection already includes damage tilt, camera bob, zoom, and portal effects here. */
    public static void rememberCamera(ClientLevel level, CameraRenderState camera, Matrix4f projection) {
        if (level == null || !camera.initialized) return;
        shownLevel = level;
        shownEye = camera.pos;
        shownProjection.set(projection);
        shownView.set(camera.viewRotationMatrix);
    }

    public static void onClose() {
        Minecraft client = Minecraft.getInstance();
        if (!(client.gui.screen() instanceof ClickGui gui) || client.level == null || shownLevel != client.level) {
            clear();
            return;
        }
        ClickGuiCapture.request(gui);
        closedAt = System.nanoTime();
    }

    public static void draw(RenderTarget target, CameraRenderState camera) {
        if (closedAt == 0) return;
        long now = System.nanoTime();
        if (!visible(Minecraft.getInstance(), now)) {
            clear();
            return;
        }
        if (snapshot == null) {
            snapshot = ClickGuiCapture.takeSnapshot();
            if (snapshot == null) {
                clear();
                return;
            }
            // Resolve all four pixel corners once. Subsequent camera movement only projects them.
            Matrix4f clipToView = shownProjection.invert(new Matrix4f());
            Matrix4f viewToWorld = shownView.invert(new Matrix4f());
            corners = new Vec3[] {
                    point(snapshot.left(), snapshot.top(), clipToView, viewToWorld),
                    point(snapshot.left(), snapshot.bottom(), clipToView, viewToWorld),
                    point(snapshot.right(), snapshot.top(), clipToView, viewToWorld),
                    point(snapshot.right(), snapshot.bottom(), clipToView, viewToWorld)
            };
        }
        if (target.getDepthTextureView() == null || RenderSystem.getCompiledPipelineNullable(PIPELINE) == null) return;
        float fade = Mth.clamp((closedAt + LIFETIME - now) / (float) FADE_TIME, 0, 1);
        fade *= fade * (3 - 2 * fade);
        var device = RenderSystem.getDevice();
        var encoder = device.createCommandEncoder();
        int alignment = device.getDeviceInfo().limits().minUniformOffsetAlignment();
        GpuBufferSlice uniforms;
        try (var mapped = encoder.transientMemory().allocateGpuMapped(UNIFORM_BYTES, alignment, GpuBuffer.USAGE_UNIFORM)) {
            var data = Std140Builder.intoBuffer(mapped.data()).putMat4f(camera.viewRotationMatrix);
            for (Vec3 corner : corners) {
                data.putVec4((float) (corner.x - camera.pos.x), (float) (corner.y - camera.pos.y),
                        (float) (corner.z - camera.pos.z), fade);
            }
            data.putVec4(snapshot.u0(), snapshot.v0(), snapshot.u1(), snapshot.v1());
            uniforms = mapped.slice();
        }
        try (var pass = encoder.createRenderPass(() -> "Orbit ClickGUI in world", target.getColorTextureView(),
                Optional.empty(), target.getDepthTextureView(), OptionalDouble.empty())) {
            pass.setPipeline(RenderSystem.getCompiledPipeline(PIPELINE));
            pass.setUniform("Projection", RenderSystem.getProjectionMatrixBuffer());
            pass.setUniform(UNIFORM, uniforms);
            pass.setUniform("Sampler0", snapshot.view(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
            pass.draw(4, 1, 0, 0);
        }
    }

    private static Vec3 point(float screenX, float screenY, Matrix4f clipToView, Matrix4f viewToWorld) {
        float x = 2 * screenX - 1, y = 1 - 2 * screenY;
        Vector3f near = clipToView.transformProject(x, y, 0.8f, new Vector3f());
        Vector3f direction = clipToView.transformProject(x, y, 0.2f, new Vector3f()).sub(near);
        near.fma((-DISTANCE - near.z) / direction.z, direction);
        viewToWorld.transformPosition(near);
        return shownEye.add(near.x, near.y, near.z);
    }

    private static boolean visible(Minecraft client, long now) {
        return client.gui.screen() == null && client.level == shownLevel && now - closedAt < LIFETIME;
    }

    public static void clear() {
        if (snapshot != null) snapshot.close();
        ClickGuiCapture.clear();
        snapshot = null;
        corners = null;
        shownLevel = null;
        shownEye = null;
        closedAt = 0;
    }
}
