package com.orbitdlc.client.module.combat;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import com.orbitdlc.client.module.Category;
import com.orbitdlc.client.module.Module;
import com.orbitdlc.client.ui.ModuleSettings;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.EntityHitResult;

import java.util.Arrays;

public final class TargetHud3D extends Module {
    public static final TargetHud3D INSTANCE = new TargetHud3D();
    static final int MAX_ORBS = 6;
    private static final int FADE_MS = 400;

    private Palette palette = Palette.FIRE;
    private int orbs = 3;
    private int radius = 95;
    private int speed = 100;
    private int brightness = 110;
    private int smoke = 75;
    private int hold = 2500;
    private boolean highlight = true;
    private boolean sparks = true;
    private boolean attackOnly;

    private Player target;
    private long acquiredAt;
    private long lastMarked;

    private enum Palette {
        FIRE("Огонь", 0xFF651D), VIOLET("Аметист", 0xB250FF),
        ICE("Лёд", 0x36B9FF), JADE("Изумруд", 0x32ED7E);

        final String label;
        final int rgb;

        Palette(String label, int rgb) {
            this.label = label;
            this.rgb = rgb;
        }
    }

    record Effect(Player target, float opacity, int color, int orbs, float radius,
                  float speed, float brightness, float smoke, boolean sparks, boolean highlight) {}

    private TargetHud3D() { super("target_hud_3d", Category.VISUALS); }

    @Override public String description() { return "Glowing players with orbiting fire, embers and smoke."; }

    public void register() {
        AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            var client = Minecraft.getInstance();
            if (level.isClientSide() && player == client.player && entity instanceof Player candidate) {
                acquire(client, candidate);
            }
            return InteractionResult.PASS;
        });
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> TargetHudFire.close());
    }

    private void tick(Minecraft client) {
        if (!isEnabled()) return;
        if (!attackOnly && client.gui.screen() == null && client.hitResult instanceof EntityHitResult hit
                && hit.getEntity() instanceof Player candidate) {
            acquire(client, candidate);
        }
        if (target != null && !validTarget(client, target)) target = null;
    }

    void acquire(Minecraft client, Player player) {
        if (!isEnabled() || !validTarget(client, player)) return;
        long now = System.nanoTime();
        if (target != player || (now - lastMarked) * 1e-6 > hold + FADE_MS) acquiredAt = now;
        target = player;
        lastMarked = now;
    }

    private static boolean validTarget(Minecraft client, Player player) {
        var local = client.player;
        return local != null && player != local && player.level() == client.level && player.isAlive()
                && !player.isRemoved() && !player.isSpectator() && !player.isInvisibleTo(local)
                && local.distanceToSqr(player) <= 32 * 32;
    }

    Effect effect(Minecraft client) {
        if (!isEnabled() || target == null || !validTarget(client, target)) return null;
        long now = System.nanoTime();
        float fadeOut = 1f - Math.clamp(((now - lastMarked) * 1e-6f - hold) / FADE_MS, 0f, 1f);
        if (fadeOut <= 0f) return null;
        float fadeIn = Math.clamp((now - acquiredAt) / 180_000_000f, 0f, 1f);
        float opacity = fadeIn * fadeOut;
        return new Effect(target, opacity, palette.rgb, orbs, radius / 100f, speed / 100f,
                brightness / 100f, smoke / 100f, sparks, highlight);
    }

    public void submitHighlight(PoseStack pose, SubmitNodeCollector collector, PlayerModel model, AvatarRenderState state) {
        if (!highlight || target == null || state.id != target.getId() || state.isInvisible) return;
        var effect = effect(Minecraft.getInstance());
        if (effect == null) return;
        float pulse = 0.91f + 0.09f * (float) Math.sin(state.ageInTicks * 0.14f);
        int alpha = Math.round(100 * Math.min(effect.brightness, 1.5f) * effect.opacity * pulse);
        if (alpha < 4) return;
        int color = alpha << 24 | effect.color;
        collector.submitModel(model, state, pose, RenderTypes.entityTranslucentEmissive(state.skin.body().texturePath()),
                LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, color, null, 0);
    }

    @Override protected void onDisable() {
        target = null;
        TargetHudFire.close();
    }

    @Override public JsonObject saveSettings() {
        var settings = super.saveSettings();
        settings.addProperty("palette", palette.name());
        settings.addProperty("orbs", orbs);
        settings.addProperty("radius", radius);
        settings.addProperty("speed", speed);
        settings.addProperty("brightness", brightness);
        settings.addProperty("smoke", smoke);
        settings.addProperty("hold", hold);
        settings.addProperty("highlight", highlight);
        settings.addProperty("sparks", sparks);
        settings.addProperty("attackOnly", attackOnly);
        return settings;
    }

    @Override public void loadSettings(JsonObject settings) {
        String selected = settings.has("palette") ? settings.get("palette").getAsString() : "FIRE";
        palette = Arrays.stream(Palette.values()).filter(value -> value.name().equals(selected)).findFirst().orElse(Palette.FIRE);
        orbs = setting(settings, "orbs", 3, 1, MAX_ORBS);
        radius = setting(settings, "radius", 95, 60, 180);
        speed = setting(settings, "speed", 100, 40, 200);
        brightness = setting(settings, "brightness", 110, 35, 180);
        smoke = setting(settings, "smoke", 75, 0, 100);
        hold = setting(settings, "hold", 2500, 500, 5000);
        highlight = !settings.has("highlight") || settings.get("highlight").getAsBoolean();
        sparks = !settings.has("sparks") || settings.get("sparks").getAsBoolean();
        attackOnly = settings.has("attackOnly") && settings.get("attackOnly").getAsBoolean();
    }

    private static int setting(JsonObject settings, String key, int fallback, int min, int max) {
        return Math.clamp(settings.has(key) ? settings.get(key).getAsInt() : fallback, min, max);
    }

    public ModuleSettings settings(Screen parent) {
        return new ModuleSettings("3D Target HUD", parent) {
            @Override protected String summary() { return "Ультра Красивый"; }

            @Override protected void init() {
                int y = choicesAt(Arrays.stream(Palette.values()).map(value -> value.label).toList(),
                        index -> palette.ordinal() == index, index -> palette = Palette.values()[index], 0);
                slider("Сферы", "", y, 1, MAX_ORBS, () -> orbs, value -> orbs = value);
                slider("Радиус", " см", y + 24, 60, 180, () -> radius, value -> radius = value);
                slider("Скорость", "%", y + 48, 40, 200, () -> speed, value -> speed = value);
                slider("Яркость", "%", y + 72, 35, 180, () -> brightness, value -> brightness = value);
                slider("Дым", "%", y + 96, 0, 100, () -> smoke, value -> smoke = value);
                slider("Удержание", " мс", y + 120, 500, 5000, () -> hold, value -> hold = value);
                toggleAt("Свечение игрока", y + 146, () -> highlight, () -> highlight = !highlight);
                toggleAt("Искры", y + 169, () -> sparks, () -> sparks = !sparks);
                toggleAt("Только после удара", y + 192, () -> attackOnly, () -> attackOnly = !attackOnly);
            }
        };
    }
}
