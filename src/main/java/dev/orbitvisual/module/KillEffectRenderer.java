package dev.orbitvisual.module;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.pipeline.*;
import com.mojang.renderpearl.api.textures.FilterMode;
import dev.orbitvisual.OrbitVisual;
import dev.orbitvisual.mixin.RenderPipelinesAccess;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;

import static dev.orbitvisual.module.KillEffectModule.Mode;

public final class KillEffectRenderer {
    private static final RenderStateDataKey<List<KillEffectModule.Frame>> FRAMES = RenderStateDataKey.create(() -> "Orbit kills");
    private static final Identifier FALLBACK = OrbitVisual.id("textures/effect/target4.png");
    private static final RenderPipeline PIPELINE = RenderPipelinesAccess.orbitvisual$register(RenderPipeline.builder()
            .withLocation(OrbitVisual.id("pipeline/kill_effect")).withVertexShader(OrbitVisual.id("core/kill_effect"))
            .withFragmentShader(OrbitVisual.id("core/kill_effect")).withBindGroupLayout(BindGroupLayouts.PROJECTION)
            .withBindGroupLayout(BindGroupLayout.builder().withUniform("KillFx", UniformType.UNIFORM_BUFFER).build())
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0).withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
            .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLES).withCull(false).build());

    private KillEffectRenderer() {}
    public static void initialize(KillEffectModule module) {
        ClientTickEvents.END_CLIENT_TICK.register(module::advance);
        LevelExtractionEvents.END_EXTRACTION.register(ctx -> {
            var state = ctx.levelState();
            state.setData(FRAMES, module.frames(ctx.level(), state.worldPartialTicks));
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
            frames.sort(Comparator.comparingDouble(f -> -f.effect().origin().distanceToSqr(camera.pos)));
        }
        for (var frame : frames) draw(target, camera, frame, pipeline);
    }
    private static void draw(RenderTarget target, CameraRenderState camera, KillEffectModule.Frame frame,
                             com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline pipeline) {
        var e = frame.effect();
        var offset = e.origin().subtract(camera.pos).toVector3f();
        int layers = e.mode() == Mode.GLITCH ? 6 : 1;
        int vertices = (e.model() == null ? 0 : layers * e.model().vertices()) + (e.mode() == Mode.RAGDOLL ? 0 : 4);
        var device = RenderSystem.getDevice();
        var encoder = device.createCommandEncoder();
        GpuBufferSlice mesh, uniforms;
        try (var mapped = encoder.transientMemory().allocateGpuMapped(vertices * 24, 4, GpuBuffer.USAGE_VERTEX)) {
            var out = mapped.data();
            if (e.model() != null) body(out, offset, frame, layers);
            if (e.mode() != Mode.RAGDOLL) billboard(out, offset, camera, frame);
            mesh = mapped.slice();
        }
        try (var mapped = encoder.transientMemory().allocateGpuMapped(96,
                device.getDeviceInfo().limits().minUniformOffsetAlignment(), GpuBuffer.USAGE_UNIFORM)) {
            Std140Builder.intoBuffer(mapped.data()).putMat4f(camera.viewRotationMatrix)
                    .putVec4(offset.x, offset.y, offset.z, e.height())
                    .putVec4(e.mode().ordinal(), frame.progress(), e.seed(), e.model() != null && e.model().texture() != null ? 1 : 0);
            uniforms = mapped.slice();
        }
        var textureId = e.model() != null && e.model().texture() != null ? e.model().texture() : FALLBACK;
        var texture = Minecraft.getInstance().getTextureManager().getTexture(textureId).getTextureView();
        var indices = WeatherQuads.prepare(vertices, true);
        try (var pass = encoder.createRenderPass(() -> "Orbit kill effect", target.getColorTextureView(), Optional.empty(),
                target.getDepthTextureView(), OptionalDouble.empty())) {
            pass.setPipeline(pipeline);
            pass.setUniform("Projection", RenderSystem.getProjectionMatrixBuffer());
            pass.setUniform("KillFx", uniforms);
            pass.setUniform("Sampler0", texture, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
            pass.setVertexBuffer(0, mesh);
            WeatherQuads.draw(pass, vertices, indices);
        }
    }
    private static void body(ByteBuffer out, Vector3f origin, KillEffectModule.Frame frame, int layers) {
        var e = frame.effect();
        float t = frame.progress(), h = e.height();
        var transform = new Matrix4f();
        var point = new Vector3f();
        for (int layer = layers - 1; layer >= 0; layer--) {
            for (int i = 0; i < e.model().parts().size(); i++) {
                var part = e.model().parts().get(i);
                transform.translation(origin);
                switch (e.mode()) {
                    case RAGDOLL -> transform.mul(frame.bones()[i]);
                    case ASCEND -> transform.translate(0, h * (t * .48f + 2.9f * t * t), 0).rotateY(t * .44f);
                    case FREEZE -> {
                        float blast = Math.clamp((t - .56f) / .44f, 0, 1);
                        var center = part.center();
                        float angle = i * 2.4f + e.seed() * 6;
                        transform.translate(center.x + (float)Math.cos(angle) * blast * h * .65f,
                                center.y + h * blast * (.35f - .62f * blast),
                                center.z + (float)Math.sin(angle) * blast * h * .65f)
                                .rotateXYZ(blast * (i % 3 - 1), blast * 1.8f, blast).scale(1 - .86f * blast)
                                .translate(-center.x, -center.y, -center.z);
                    }
                    case GLITCH -> {
                        int beat = (int)(t * 18);
                        float jump = (float)Math.sin(beat * 11.7 + layer * 3.13 + e.seed() * 31);
                        float shift = layer >= 4 ? (layer == 4 ? -.13f : .13f) : jump * (.035f + .22f * t * t);
                        transform.translate(shift * h, 0, jump * h * .055f);
                    }
                }
                for (var v : part.mesh()) {
                    transform.transformPosition(v.x(), v.y(), v.z(), point);
                    vertex(out, point, 4 + layer * 2 + v.u(), v.v(), v.light());
                }
            }
        }
    }
    private static void billboard(ByteBuffer out, Vector3f origin, CameraRenderState camera, KillEffectModule.Frame frame) {
        var e = frame.effect();
        float t = frame.progress(), h = Math.max(.85f, Math.max(e.height(), e.width() * .78f));
        float w = h, vertical = h, lift = h * .54f;
        switch (e.mode()) {
            case BLACK_HOLE -> { w = vertical = h * (1.0f + .12f * t); lift = h * .63f; }
            case PHOENIX -> { w = h * 1.17f; vertical = h * .94f; lift = h * (.56f + 1.5f * t * t); }
            case ASCEND -> { w = h * .86f; vertical = h * 2.0f; lift = vertical; }
            case FREEZE -> { w = h * .92f; vertical = h * .79f; lift = h * .64f; }
            case GLITCH -> { w = h * .79f; vertical = h * .63f; }
        }
        var right = camera.orientation.transform(new Vector3f(w, 0, 0));
        var up = camera.orientation.transform(new Vector3f(0, vertical, 0));
        var center = origin.add(0, lift, 0, new Vector3f());
        var p = new Vector3f();
        for (int i = 0; i < 4; i++) {
            int x = i == 1 || i == 2 ? 1 : -1;
            int y = i < 2 ? -1 : 1;
            p.set(center).fma(x, right).fma(y, up);
            vertex(out, p, x, y, 1);
        }
    }
    private static void vertex(ByteBuffer out, Vector3f p, float u, float v, float light) {
        byte l = (byte)Math.round(light * 255);
        out.putFloat(p.x).putFloat(p.y).putFloat(p.z).putFloat(u).putFloat(v).put(l).put(l).put(l).put((byte)255);
    }
}
