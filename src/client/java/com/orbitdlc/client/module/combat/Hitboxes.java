package com.orbitdlc.client.module.combat;

import com.google.gson.JsonObject;
import com.orbitdlc.OrbitDLC;
import com.orbitdlc.client.module.Category;
import com.orbitdlc.client.module.Module;
import com.orbitdlc.client.module.misc.Optimization;
import com.orbitdlc.client.ui.ClickGui;
import com.orbitdlc.client.ui.ModuleSettings;
import com.orbitdlc.client.ui.OrbitTheme;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Matrix4f;
import org.joml.Vector4f;

import java.util.IdentityHashMap;
import java.util.Map;

public final class Hitboxes extends Module {
    private static final float HIDE_SECONDS = 0.28f;
    private static final float SHOW_SECONDS = 0.16f;
    private final Matrix4f projection = new Matrix4f();
    private final Vector4f clip = new Vector4f();
    private final float[] x = new float[8];
    private final float[] y = new float[8];
    private final Map<LivingEntity, Visibility> visibility = new IdentityHashMap<>();
    private ClientLevel lastLevel;
    private long lastFrameTime;
    private long frame;
    private int bloom = 50;

    private static final class Visibility {
        float progress = 1f;
        long frame;
    }

    public Hitboxes() { super("hitboxes", Category.VISUALS); }

    public void registerHud() {
        HudElementRegistry.addLast(OrbitDLC.id("hitboxes"), (graphics, delta) -> {
            var client = Minecraft.getInstance();
            var player = client.player;
            if (!isEnabled() || player == null || client.level == null || client.gui.screen() != null) {
                clearVisibility();
                return;
            }
            if (lastLevel != client.level) {
                clearVisibility();
                lastLevel = client.level;
            }
            long now = System.nanoTime();
            float elapsed = lastFrameTime == 0 ? 0f : (now - lastFrameTime) * 1e-9f;
            lastFrameTime = now;
            frame++;
            float tick = delta.getGameTimeDeltaPartialTick(false);
            var camera = client.gameRenderer.mainCamera();
            camera.getViewRotationProjectionMatrix(projection);
            var frustum = Optimization.frustum(camera);
            for (var target : client.level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(32),
                    entity -> entity != player && entity.isAlive() && !entity.isSpectator()
                            && !entity.isInvisibleTo(player) && entity.distanceToSqr(player) <= 1024)) {
                if (frustum != null && !frustum.isVisible(target.getBoundingBox().inflate(0.5))) continue;
                boolean visible = player.hasLineOfSight(target);
                var fade = visibility.get(target);
                if (fade == null) {
                    if (!visible) continue;
                    fade = new Visibility();
                    visibility.put(target, fade);
                } else {
                    fade.progress = Math.clamp(fade.progress + (visible ? elapsed / SHOW_SECONDS : -elapsed / HIDE_SECONDS), 0f, 1f);
                }
                fade.frame = frame;
                float opacity = fade.progress * fade.progress * (3f - 2f * fade.progress);
                if (opacity > 0f) draw(graphics, camera.position(), target, tick, opacity);
            }
            visibility.values().removeIf(fade -> fade.frame != frame);
        });
    }

    private void clearVisibility() {
        visibility.clear();
        lastLevel = null;
        lastFrameTime = 0;
    }

    @Override protected void onDisable() { clearVisibility(); }

    private void draw(GuiGraphicsExtractor graphics, net.minecraft.world.phys.Vec3 cameraPosition,
                      LivingEntity target, float tick, float opacity) {
        var box = target.getBoundingBox().move(target.getPosition(tick).subtract(target.position())
                .subtract(cameraPosition));
        for (int i = 0; i < 8; i++) {
            projection.transform(clip.set((float) ((i & 1) == 0 ? box.minX : box.maxX),
                    (float) ((i & 2) == 0 ? box.minY : box.maxY),
                    (float) ((i & 4) == 0 ? box.minZ : box.maxZ), 1f));
            if (clip.w <= 0.05f) return;
            x[i] = (0.5f + 0.5f * clip.x / clip.w) * graphics.guiWidth();
            y[i] = (0.5f - 0.5f * clip.y / clip.w) * graphics.guiHeight();
        }

        int color = OrbitTheme.accent();
        if (bloom > 0) {
            for (int spread = 5; spread >= 1; spread--) {
                int alpha = Math.round(bloom * (6 - spread) * 0.065f * opacity);
                if (alpha != 0) drawEdges(graphics, spread, (alpha << 24) | (color & 0xFFFFFF));
            }
        }
        int alpha = Math.round((color >>> 24) * opacity);
        if (alpha != 0) drawEdges(graphics, 0, (alpha << 24) | (color & 0xFFFFFF));
    }

    private void drawEdges(GuiGraphicsExtractor graphics, int spread, int color) {
        for (int axis = 1; axis <= 4; axis *= 2) {
            for (int i = 0; i < 8; i++) {
                if ((i & axis) != 0) continue;
                int end = i | axis;
                float dx = x[end] - x[i], dy = y[end] - y[i];
                int length = Math.round((float) Math.hypot(dx, dy));
                if (length == 0) continue;
                var pose = graphics.pose();
                pose.pushMatrix();
                try {
                    pose.translate(x[i], y[i]);
                    pose.rotate((float) Math.atan2(dy, dx));
                    graphics.fill(-spread, -spread, length + spread, spread + 1, color);
                } finally {
                    pose.popMatrix();
                }
            }
        }
    }

    @Override
    public String description() { return "Draws nearby visible entities' hitboxes with an adjustable glow."; }

    @Override
    public JsonObject saveSettings() {
        var settings = super.saveSettings();
        settings.addProperty("bloom", bloom);
        return settings;
    }

    @Override
    public void loadSettings(JsonObject settings) {
        bloom = settings.has("bloom") ? Math.clamp(settings.get("bloom").getAsInt(), 0, 100) : 50;
    }

    public ModuleSettings settings(ClickGui parent) {
        return new ModuleSettings("Hitboxes", parent) {
            @Override
            protected void init() {
                slider("Bloom", "%", 0, 0, 100, () -> bloom, value -> bloom = value);
            }
        };
    }
}
