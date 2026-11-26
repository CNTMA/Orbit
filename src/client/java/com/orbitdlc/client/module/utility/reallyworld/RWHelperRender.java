package com.orbitdlc.client.module.utility.reallyworld;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Map;

public final class RWHelperRender {
    private static final int SEGMENTS = 96;
    private static final float[] CIRCLE_X = new float[SEGMENTS + 1];
    private static final float[] CIRCLE_Z = new float[SEGMENTS + 1];
    private static final int WHITE = 0xFFFFFFFF;
    private static final int GREEN = 0xFF55FF55;
    private static final Map<String, Float> RADII = Map.of(
            "sphere_chaos", 8f, "sphere_light", 16f, "anti_elytra", 16f,
            "dark_pulse", 16f, "ogorodnik", 16f, "ogorod_skull", 16f);

    static {
        for (int index = 0; index <= SEGMENTS; index++) {
            double angle = Math.TAU * index / SEGMENTS;
            CIRCLE_X[index] = (float) Math.cos(angle);
            CIRCLE_Z[index] = (float) Math.sin(angle);
        }
    }

    private LocalPlayer previousPlayer;
    private float radius;
    private float lastItemRadius;
    private long lastFrame;

    public void submit(PoseStack pose, Vec3 camera, SubmitNodeCollector collector) {
        var helper = RWHelper.INSTANCE;
        var client = Minecraft.getInstance();
        var player = client.player;
        if (!helper.showsRange() || player == null || client.level == null) {
            previousPlayer = null;
            return;
        }
        if (player != previousPlayer) {
            radius = 0;
            lastItemRadius = 0;
            lastFrame = 0;
            previousPlayer = player;
        }

        String offhand = RWHelper.itemId(player.getOffhandItem());
        float target = helper.onCooldown(offhand) ? 0 : RADII.getOrDefault(offhand, 0f);
        if (target > 0) lastItemRadius = target;
        long now = System.nanoTime();
        double elapsed = lastFrame == 0 ? 1.0 / 60 : (now - lastFrame) / 1_000_000_000.0;
        lastFrame = now;
        radius += (target - radius) * (float) (1 - Math.exp(-elapsed * (target == 0 ? 14 : 10)));
        if (radius > 0.05f) {
            float partial = client.getDeltaTracker().getGameTimeDeltaPartialTick(false);
            var center = player.getPosition(partial).subtract(camera).add(0, 0.025, 0);
            double threshold = lastItemRadius * lastItemRadius;
            boolean nearby = client.level.players().stream()
                    .anyMatch(other -> other != player && other.distanceToSqr(player) <= threshold);
            submitRing(pose, collector, center, radius, nearby ? GREEN : WHITE);
        }

        if (!helper.onCooldown(RWHelper.TRAP)
                && RWHelper.TRAP.equals(RWHelper.itemId(player.getMainHandItem()))) {
            var pos = player.blockPosition();
            var bounds = new AABB(pos.getX() - 2, pos.getY(), pos.getZ() - 2,
                    pos.getX() + 3, pos.getY() + 4, pos.getZ() + 3);
            boolean nearby = client.level.players().stream()
                    .anyMatch(other -> other != player && bounds.contains(other.position()));
            var relative = bounds.deflate(0.01).move(-camera.x, -camera.y, -camera.z);
            submitBox(pose, collector, relative, nearby ? GREEN : WHITE);
        }
    }

    private static void submitRing(PoseStack pose, SubmitNodeCollector collector, Vec3 center,
                                   float radius, int color) {
        float ringWidth = Math.max(0.7f, radius * 0.1f);
        float pulseWidth = Math.max(0.5f, radius * 0.06f);
        float phase = (System.currentTimeMillis() % 1800L) / 1800f;
        float pulseRadius = radius * (0.1f + 0.9f * phase);
        float fade = 1f - phase;
        int rgb = color & 0x00FFFFFF;
        int ringColor = rgb | (217 << 24);
        int pulseColor = rgb | (Math.round(140 * fade * fade) << 24);
        pose.pushPose();
        pose.translate(center.x, center.y, center.z);
        collector.submitCustomGeometry(pose, RenderTypes.debugQuads(), (ring, vertices) -> {
            ringStrip(ring, vertices, Math.max(0, radius - ringWidth), radius, rgb, ringColor);
            ringStrip(ring, vertices, radius, radius + ringWidth * 0.7f, ringColor, rgb);
            ringStrip(ring, vertices, Math.max(0, pulseRadius - pulseWidth), pulseRadius, rgb, pulseColor);
            ringStrip(ring, vertices, pulseRadius, pulseRadius + pulseWidth, pulseColor, rgb);
        });
        pose.popPose();
    }

    private static void ringStrip(PoseStack.Pose pose, VertexConsumer vertices, float inner, float outer,
                                  int innerColor, int outerColor) {
        for (int index = 0; index < SEGMENTS; index++) {
            int next = index + 1;
            vertices.addVertex(pose, CIRCLE_X[index] * inner, 0, CIRCLE_Z[index] * inner).setColor(innerColor);
            vertices.addVertex(pose, CIRCLE_X[index] * outer, 0, CIRCLE_Z[index] * outer).setColor(outerColor);
            vertices.addVertex(pose, CIRCLE_X[next] * outer, 0, CIRCLE_Z[next] * outer).setColor(outerColor);
            vertices.addVertex(pose, CIRCLE_X[next] * inner, 0, CIRCLE_Z[next] * inner).setColor(innerColor);
        }
    }

    public static void submitBox(PoseStack pose, SubmitNodeCollector collector, AABB box, int color) {
        collector.submitCustomGeometry(pose, RenderTypes.lines(), (outline, vertices) -> {
            for (int axis = 1; axis <= 4; axis <<= 1) {
                for (int corner = 0; corner < 8; corner++) {
                    if ((corner & axis) != 0) continue;
                    for (int end = corner; end <= (corner | axis); end += axis) {
                        float x = (float) ((end & 1) == 0 ? box.minX : box.maxX);
                        float y = (float) ((end & 2) == 0 ? box.minY : box.maxY);
                        float z = (float) ((end & 4) == 0 ? box.minZ : box.maxZ);
                        vertices.addVertex(outline, x, y, z).setColor(color).setLineWidth(2)
                                .setNormal(outline, axis == 1 ? 1 : 0, axis == 2 ? 1 : 0, axis == 4 ? 1 : 0);
                    }
                }
            }
        });
    }
}
