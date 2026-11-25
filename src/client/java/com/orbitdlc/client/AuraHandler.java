package com.orbitdlc.client;

import brokke.cc.util.animation.Animation;
import brokke.cc.util.animation.Easing;
import brokke.cc.util.render.display.rounded.RoundedRectRenderState;
import com.orbitdlc.OrbitDLC;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

public final class AuraHandler {
    private static final AuraHandler INSTANCE = new AuraHandler();

    private final Animation visibility = new Animation();
    private LivingEntity lastTarget;
    private boolean registered;

    private int crystals = 14;
    private float radiusPadding = 0.42f;
    private float waveSpeed = 2.8f;
    private float orbitSpeed = 2.4f;

    private AuraHandler() {}

    public static AuraHandler getInstance() {
        return INSTANCE;
    }

    public void register() {
        if (registered) return;
        registered = true;
        HudElementRegistry.attachElementAfter(
                VanillaHudElements.HOTBAR,
                OrbitDLC.id("aura_target_crystals"),
                this::extractHud
        );
    }

    private void extractHud(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.gui.hud.isHidden()) return;

        float delta = deltaTracker.getGameTimeDeltaPartialTick(false);

        Aura aura = Aura.getInstance();
        LivingEntity current = (aura.isEnabled() && aura.isTargetEspEnabled())
                ? aura.getTarget()
                : null;

        if (current != null && current.isAlive()) {
            lastTarget = current;
            visibility.animate(1f, delta, 8f, Easing.CUBIC_OUT);
        } else {
            visibility.animate(0f, delta, 8f, Easing.CUBIC_OUT);
            if (visibility.value() <= 0.01f) {
                lastTarget = null;
                return;
            }
        }

        if (lastTarget == null) return;

        float alphaFactor = Math.clamp(visibility.value(), 0f, 1f);
        if (alphaFactor <= 0.01f) return;

        Object camera = resolveCamera(mc);
        Vec3 camPos = resolveCameraPos(camera, mc);
        float camYaw = resolveCameraYaw(camera, mc);
        float camPitch = resolveCameraPitch(camera, mc);
        if (camPos == null) return;

        double ex = Mth.lerp(delta, lastTarget.xo, lastTarget.getX());
        double ey = Mth.lerp(delta, lastTarget.yo, lastTarget.getY());
        double ez = Mth.lerp(delta, lastTarget.zo, lastTarget.getZ());

        double width = lastTarget.getBbWidth() * 0.5 + radiusPadding;
        double height = lastTarget.getBbHeight();

        double time = Util.getMillis() / 1000.0;
        // Плавное движение кольца по Y от ног к голове цели
        double wave = (Math.sin(time * waveSpeed) + 1.0) * 0.5;
        double baseY = ey + 0.12 + wave * Math.max(0.2, height - 0.24);
        double angleOffset = time * orbitSpeed;

        Matrix4f proj = resolveProjectionMatrix(mc, delta);
        Matrix4f projView = null;
        if (proj != null) {
            Matrix4f view = new Matrix4f()
                    .rotationX((float) Math.toRadians(camPitch))
                    .rotateY((float) Math.toRadians(camYaw + 180.0f));
            projView = new Matrix4f(proj).mul(view);
        }

        int guiW = graphics.guiWidth();
        int guiH = graphics.guiHeight();
        int accent = OrbitTheme.accent();
        int rgb = accent & 0x00FFFFFF;

        for (int i = 0; i < crystals; i++) {
            double theta = angleOffset + (Math.PI * 2.0 * i) / crystals;
            double yRipple = Math.sin(theta * 2.0 + time * 3.5) * 0.07;

            double wx = ex + Math.cos(theta) * width - camPos.x;
            double wy = baseY + yRipple - camPos.y;
            double wz = ez + Math.sin(theta) * width - camPos.z;

            int sx;
            int sy;
            float depth;

            if (projView != null) {
                Vector4f clip = new Vector4f((float) wx, (float) wy, (float) wz, 1.0f).mul(projView);
                if (clip.w <= 0.05f) continue;

                float ndcX = clip.x / clip.w;
                float ndcY = clip.y / clip.w;
                if (ndcX < -1.25f || ndcX > 1.25f || ndcY < -1.25f || ndcY > 1.25f) continue;

                sx = Math.round((ndcX * 0.5f + 0.5f) * guiW);
                sy = Math.round((0.5f - ndcY * 0.5f) * guiH);
                depth = clip.w;
            } else {
                ScreenPoint pt = projectFallback(wx, wy, wz, camYaw, camPitch, guiW, guiH);
                if (pt == null) continue;
                sx = pt.x;
                sy = pt.y;
                depth = pt.depth;
            }

            int size = Math.clamp(Math.round(34f / Math.max(0.5f, depth)), 4, 11);
            int pulse = Math.round(25f * (float) Math.sin(time * 4.5 + i));
            int a = Math.clamp(Math.round((230 + pulse) * alphaFactor), 0, 255);
            int color = (a << 24) | rgb;

            // Кристаллик: центральный ромб/овал + верхняя и нижняя вершины
            RoundedRectRenderState.submit(graphics, sx - size / 2, sy - size / 2, size, size, Math.max(1, size / 2), color);
            int tip = Math.max(2, size / 2);
            RoundedRectRenderState.submit(graphics, sx - tip / 2, sy - size - tip / 2, tip, tip, 1, (a << 24) | 0xFFFFFF);
            RoundedRectRenderState.submit(graphics, sx - tip / 2, sy + size / 2, tip, tip, 1, color);
        }
    }

    private record ScreenPoint(int x, int y, float depth) {}

    private static ScreenPoint projectFallback(double dx, double dy, double dz,
                                               float yawDeg, float pitchDeg,
                                               int guiW, int guiH) {
        double yaw = Math.toRadians(-yawDeg);
        double pitch = Math.toRadians(-pitchDeg);

        double cosYaw = Math.cos(yaw);
        double sinYaw = Math.sin(yaw);
        double rx = dx * cosYaw - dz * sinYaw;
        double rz0 = dx * sinYaw + dz * cosYaw;

        double cosPitch = Math.cos(pitch);
        double sinPitch = Math.sin(pitch);
        double ry = dy * cosPitch - rz0 * sinPitch;
        double rz = dy * sinPitch + rz0 * cosPitch;

        // В Minecraft вперёд по оси -Z после поворота камеры
        double forward = -rz;
        if (forward <= 0.1) return null;

        double fov = Math.toRadians(Minecraft.getInstance().options.fov().get());
        double tanHalfFov = Math.tan(fov * 0.5);
        double aspect = (double) guiW / Math.max(1, guiH);

        double screenX = (-rx / (forward * tanHalfFov * aspect)) * 0.5 + 0.5;
        double screenY = (0.5 - (ry / (forward * tanHalfFov)) * 0.5);

        int sx = (int) Math.round(screenX * guiW);
        int sy = (int) Math.round(screenY * guiH);
        if (sx < -64 || sx > guiW + 64 || sy < -64 || sy > guiH + 64) return null;
        return new ScreenPoint(sx, sy, (float) forward);
    }

    private static Object resolveCamera(Minecraft mc) {
        for (String name : new String[]{"getMainCamera", "camera", "getCamera"}) {
            try {
                Method m = mc.gameRenderer.getClass().getMethod(name);
                Object cam = m.invoke(mc.gameRenderer);
                if (cam != null) return cam;
            } catch (Throwable ignored) {}
        }
        return null;
    }

    private static Vec3 resolveCameraPos(Object camera, Minecraft mc) {
        if (camera != null) {
            for (String name : new String[]{"getPosition", "position"}) {
                try {
                    Method m = camera.getClass().getMethod(name);
                    Object res = m.invoke(camera);
                    if (res instanceof Vec3 vec) return vec;
                } catch (Throwable ignored) {}
            }
            for (Field f : camera.getClass().getDeclaredFields()) {
                if (f.getType() == Vec3.class) {
                    try {
                        f.setAccessible(true);
                        Object res = f.get(camera);
                        if (res instanceof Vec3 vec) return vec;
                    } catch (Throwable ignored) {}
                }
            }
        }
        return mc.player != null ? mc.player.getEyePosition() : null;
    }

    private static float resolveCameraYaw(Object camera, Minecraft mc) {
        if (camera != null) {
            for (String name : new String[]{"getYRot", "yRot"}) {
                try {
                    Method m = camera.getClass().getMethod(name);
                    return (float) m.invoke(camera);
                } catch (Throwable ignored) {}
            }
        }
        return mc.player != null ? mc.player.getYRot() : 0f;
    }

    private static float resolveCameraPitch(Object camera, Minecraft mc) {
        if (camera != null) {
            for (String name : new String[]{"getXRot", "xRot"}) {
                try {
                    Method m = camera.getClass().getMethod(name);
                    return (float) m.invoke(camera);
                } catch (Throwable ignored) {}
            }
        }
        return mc.player != null ? mc.player.getXRot() : 0f;
    }

    private static Matrix4f resolveProjectionMatrix(Minecraft mc, float partialTick) {
        try {
            Method m = mc.gameRenderer.getClass().getMethod("getProjectionMatrix", float.class);
            Object res = m.invoke(mc.gameRenderer, partialTick);
            if (res instanceof Matrix4f mat) return mat;
        } catch (Throwable ignored) {}
        return null;
    }
}