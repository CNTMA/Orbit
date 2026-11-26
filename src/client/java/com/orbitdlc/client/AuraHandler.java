package com.orbitdlc.client;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * Draws crystals in a ring around the entity Aura is targeting. The ring slides up and down the
 * target's body, with two fading ghost rings behind it. It is a 2D overlay: world points are
 * projected to the screen by hand, so it needs no render-pipeline code (first person view).
 */
final class AuraHandler {
    private static final int CRYSTALS = 12;
    private static final int LAYERS = 3;

    private static LivingEntity shown;
    private static float fade;
    private static long lastFrame;

    private AuraHandler() {
    }

    /** Call every frame with Aura's current target (null if none). */
    static void render(GuiGraphicsExtractor graphics, DeltaTracker delta, LivingEntity target) {
        long now = System.nanoTime();
        float dt = lastFrame == 0 ? 0f : Mth.clamp((now - lastFrame) / 1.0e9f, 0f, 0.1f);
        lastFrame = now;

        if (target != null) {
            shown = target;
            fade = Math.min(1f, fade + dt * 5f);
        } else {
            fade = Math.max(0f, fade - dt * 4f);
            if (fade == 0f) {
                shown = null;
            }
        }
        Minecraft mc = Minecraft.getInstance();
        Entity camera = mc.getCameraEntity();
        if (shown == null || !shown.isAlive() || camera == null || mc.level == null) {
            return;
        }

        float pt = delta.getGameTimeDeltaPartialTick(false);
        Vec3 cam = camera.getEyePosition(pt);
        Vec3 forward = Vec3.directionFromRotation(camera.getViewXRot(pt), camera.getViewYRot(pt));
        Vec3 right = forward.cross(new Vec3(0, 1, 0)).normalize();
        Vec3 up = right.cross(forward);
        double focal = (graphics.guiHeight() * 0.5) / Math.tan(Math.toRadians(mc.options.fov().get()) * 0.5);

        Vec3 base = shown.getPosition(pt);
        double radius = shown.getBbWidth() * 0.5 + 0.55;
        double height = shown.getBbHeight();
        double time = now / 1.0e9;
        int rgb = OrbitTheme.accent() & 0xFFFFFF;
        double targetDepth = base.add(0, height * 0.5, 0).subtract(cam).dot(forward);

        for (int layer = LAYERS - 1; layer >= 0; layer--) {
            // layer 0 leads, the others follow a little later in the same up/down motion
            double sweep = 0.5 + 0.5 * Math.sin((time - layer * 0.12) * 2.0);
            double y = base.y + height * (0.08 + 0.92 * sweep);
            double spin = time * 1.6 + layer * 0.15;
            float layerAlpha = 1f - 0.35f * layer;
            for (int i = 0; i < CRYSTALS; i++) {
                double angle = spin + i * (Math.PI * 2 / CRYSTALS);
                Vec3 point = new Vec3(base.x + Math.cos(angle) * radius, y, base.z + Math.sin(angle) * radius);
                Vec3 rel = point.subtract(cam);
                double depth = rel.dot(forward);
                if (depth < 0.1) {
                    continue;
                }
                int sx = (int) (graphics.guiWidth() * 0.5 + rel.dot(right) / depth * focal);
                int sy = (int) (graphics.guiHeight() * 0.5 - rel.dot(up) / depth * focal);
                int size = (int) Mth.clamp(focal * 0.05 / depth, 2, 10);
                // crystals behind the target are dimmer so the ring reads as going around it
                float alpha = fade * layerAlpha * (depth > targetDepth ? 0.45f : 1f);
                crystal(graphics, sx, sy, Math.max(2, size - layer), rgb, alpha);
            }
        }
    }

    /** A small vertical diamond with a brighter core. */
    private static void crystal(GuiGraphicsExtractor graphics, int x, int y, int size, int rgb, float alpha) {
        int outer = ((int) (alpha * 230) << 24) | rgb;
        int core = ((int) (alpha * 170) << 24) | 0xFFFFFF;
        for (int dy = -size; dy <= size; dy++) {
            int half = Math.max(0, (int) ((size - Math.abs(dy)) * 0.55));
            graphics.fill(x - half, y + dy, x + half + 1, y + dy + 1, outer);
            int coreHalf = (int) (half * 0.4);
            if (Math.abs(dy) < size * 0.6) {
                graphics.fill(x - coreHalf, y + dy, x + coreHalf + 1, y + dy + 1, core);
            }
        }
    }
}