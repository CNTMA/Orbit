package com.orbitdlc.client.module.visual;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.orbitdlc.client.module.Category;
import com.orbitdlc.client.module.Module;
import com.orbitdlc.client.render.VisualColor;
import com.orbitdlc.client.ui.ModuleSettings;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.List;

public final class KillEffect extends Module {
    public static final KillEffect INSTANCE = new KillEffect();
    static final int LIMIT = 4;
    private static final long CREDIT_WINDOW = 2_000_000_000L;

    enum Style {
        BLACK_HOLE("Black Hole"), GLITCH("Glitch"), RAGDOLL("Ragdoll");
        final String label;
        Style(String label) { this.label = label; }
    }

    private record Credit(boolean own, long time) {}
    private record Death(LivingEntity player, long time) {}

    private final HashMap<Integer, Credit> credits = new HashMap<>();
    private final HashMap<Integer, Death> deaths = new HashMap<>();
    private final ArrayDeque<KillGhost> ghosts = new ArrayDeque<>();
    private final KillEffectScene scene = new KillEffectScene();
    private ClientLevel world;
    private Style style = Style.BLACK_HOLE;
    private VisualColor color = VisualColor.ORIGINAL;
    private int duration = 1900;
    private int size = 110;
    private int intensity = 100;
    private int force = 90;
    private boolean trails = true;
    private boolean includeMobs;

    private KillEffect() { super("kill_effect", Category.VISUALS); }

    @Override public String description() {
        return "Black hole, glitch, or ragdoll on a confirmed player kill.";
    }

    public void observeDamage(ClientboundDamageEventPacket packet) {
        var client = Minecraft.getInstance();
        if (!isEnabled() || client.player == null || client.level == null) return;
        syncWorld(client.level);
        if (client.level.getEntity(packet.entityId()) instanceof LivingEntity victim && validTarget(victim, client)) {
            credits.put(victim.getId(), new Credit(packet.sourceCauseId() == client.player.getId(), System.nanoTime()));
        }
    }

    public void observeDeath(LivingEntity victim) {
        var client = Minecraft.getInstance();
        if (!isEnabled() || client.player == null || !validTarget(victim, client) || victim.level() != client.level) return;
        syncWorld(client.level);
        deaths.putIfAbsent(victim.getId(), new Death(victim, System.nanoTime()));
    }

    public void tick(Minecraft client) {
        syncWorld(client.level);
        if (!isEnabled() || world == null || client.player == null) return;
        long now = System.nanoTime();
        credits.entrySet().removeIf(entry -> now - entry.getValue().time() >= CREDIT_WINDOW);
        for (var entry : credits.entrySet()) {
            if (entry.getValue().own() && world.getEntity(entry.getKey()) instanceof LivingEntity victim
                    && validTarget(victim, client) && victim.isDeadOrDying() && ghosts.stream().noneMatch(ghost -> ghost.id() == victim.getId())) {
                deaths.putIfAbsent(victim.getId(), new Death(victim, now));
            }
        }
        for (var iterator = deaths.entrySet().iterator(); iterator.hasNext();) {
            var entry = iterator.next();
            var death = entry.getValue();
            var credit = credits.get(entry.getKey());
            // The death event and damage packet can arrive in either order.
            if (now - death.time() < 45_000_000L) continue;
            if (credit == null && now - death.time() < 240_000_000L) continue;
            iterator.remove();
            credits.remove(entry.getKey());
            if (credit != null && credit.own()
                    && ghosts.stream().noneMatch(ghost -> ghost.id() == death.player().getId())) {
                if (ghosts.size() == LIMIT) ghosts.removeFirst();
                var victim = death.player();
                Vec3 impulse = victim.position().subtract(client.player.position()).multiply(1, 0, 1).normalize();
                int rgb = color.isOriginal() ? (style == Style.GLITCH ? 0x5AF3FF : 0xAD62FF) : color.renderColor();
                ghosts.addLast(new KillGhost(victim, style, now, duration / 1000f, size / 100f,
                        intensity / 100f, force / 100f, trails, rgb, impulse));
            }
        }
    }

    private boolean validTarget(LivingEntity victim, Minecraft client) {
        return victim != client.player && (victim instanceof AbstractClientPlayer || includeMobs && victim instanceof Mob);
    }

    public boolean replacesCorpse(int id) {
        if (!isEnabled() || world == null || ghosts.isEmpty()) return false;
        var entity = world.getEntity(id);
        return entity != null && ghosts.stream().anyMatch(ghost -> ghost.isModelFor(entity) && ghost.age() < ghost.duration());
    }

    public void submit(CameraRenderState camera, SubmitNodeCollector collector) {
        if (!isEnabled() || world == null || ghosts.isEmpty()) return;
        ghosts.removeIf(ghost -> ghost.age() >= ghost.duration());
        for (var ghost : ghosts) ghost.submit(world, camera, collector);
    }

    public void render(RenderTarget target, Camera camera) {
        if (!isEnabled() || ghosts.isEmpty()) return;
        var visible = ghosts.stream().filter(ghost -> ghost.style() != Style.RAGDOLL && ghost.age() < ghost.duration()).toList();
        if (!visible.isEmpty()) scene.render(target, camera, visible);
    }

    private void syncWorld(ClientLevel level) {
        if (level == world) return;
        credits.clear();
        deaths.clear();
        ghosts.clear();
        world = level;
    }

    @Override protected void onDisable() { close(); }

    public void close() {
        syncWorld(null);
        scene.close();
    }

    @Override public JsonObject saveSettings() {
        var json = super.saveSettings();
        json.addProperty("style", style.name());
        json.addProperty("color", color.name());
        json.addProperty("duration", duration);
        json.addProperty("size", size);
        json.addProperty("intensity", intensity);
        json.addProperty("force", force);
        json.addProperty("trails", trails);
        json.addProperty("includeMobs", includeMobs);
        return json;
    }

    @Override public void loadSettings(JsonObject json) {
        style = json.has("style") ? Style.valueOf(json.get("style").getAsString()) : Style.BLACK_HOLE;
        color = VisualColor.load(json);
        duration = number(json, "duration", 1900, 850, 4200);
        size = number(json, "size", 110, 55, 220);
        intensity = number(json, "intensity", 100, 35, 155);
        force = number(json, "force", 90, 20, 180);
        trails = !json.has("trails") || json.get("trails").getAsBoolean();
        includeMobs = json.has("includeMobs") && json.get("includeMobs").getAsBoolean();
    }

    private static int number(JsonObject json, String key, int fallback, int min, int max) {
        return json.has(key) ? Math.clamp(json.get(key).getAsInt(), min, max) : fallback;
    }

    public ModuleSettings settings(Screen parent) {
        return new ModuleSettings("KillEffect", parent) {
            @Override protected void init() {
                int y = choicesAt(List.of("Black Hole", "Glitch", "Ragdoll"),
                        index -> style.ordinal() == index, index -> style = Style.values()[index], 0);
                chip("Color · " + color.label, 1, button -> {
                    color = color.next();
                    button.setMessage(Component.literal("Color · " + color.label));
                });
                y = Math.max(y + 24, 49);
                slider("Duration", " ms", y, 850, 4200, () -> duration, v -> duration = v);
                slider("Effect size", "%", y + 22, 55, 220, () -> size, v -> size = v);
                slider("FX intensity", "%", y + 44, 35, 155, () -> intensity, v -> intensity = v);
                slider("Ragdoll force", "%", y + 66, 20, 180, () -> force, v -> force = v);
                toggleAt("Extra trails", y + 88, () -> trails, () -> trails = !trails);
                toggleAt("Include mobs", y + 110, () -> includeMobs, () -> includeMobs = !includeMobs);
            }
        };
    }
}