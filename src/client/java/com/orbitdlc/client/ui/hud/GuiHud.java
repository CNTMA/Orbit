package com.orbitdlc.client.ui.hud;

import brokke.cc.util.animation.Animation;
import brokke.cc.util.animation.Easing;
import com.orbitdlc.OrbitDLC;
import com.orbitdlc.client.media.MusicPlayer;
import com.orbitdlc.client.module.Category;
import com.orbitdlc.client.module.Module;
import com.orbitdlc.client.module.misc.Animations;
import com.orbitdlc.client.social.OrbitStaff;
import com.orbitdlc.client.ui.ClickGui;
import com.orbitdlc.client.ui.ModuleSettings;
import com.orbitdlc.client.ui.OrbitTheme;
import com.orbitdlc.client.ui.hud.HudActivity.Badge;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.EntityHitResult;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;

import static com.orbitdlc.client.ui.hud.HudLook.*;

public final class GuiHud extends Module {
    private static final DateTimeFormatter CLOCK_FORMAT = DateTimeFormatter.ofPattern("HH:mm");
    private static final Pill KEYBINDS = new Pill(HudIcon.KEYBOARD, "Keybinds");
    private static final Pill STAFF = new Pill(HudIcon.PING, "Staff");
    private static final Pill POTIONS = new Pill(HudIcon.POTIONS, "Potions");
    private final HudActivity activity = new HudActivity();
    private final HudVitals vitals = new HudVitals();
    private final HudMotion<Pill> pills = new HudMotion<>();
    private final HudMotion<Pill> notices = new HudMotion<>();
    private final HudMotion<Table> tables = new HudMotion<>();
    private final HudMotion<Row> rows = new HudMotion<>();
    private final HudMotion<Target> targets = new HudMotion<>();
    private final HudMotion<MusicPlayer.Track> tracks = new HudMotion<>();
    private final Animation slotSlide = new Animation();
    private final Animation targetHealth = new Animation();
    private final Animation hotbarReveal = new Animation();
    private record Table(Pill title, int width) {}
    private record Target(String name, String health, float fill) {}
    private LivingEntity previousTarget;
    private net.minecraft.client.player.LocalPlayer lastPlayer;
    private boolean slotInitialized;
    private boolean animateHud = true;
    private boolean survivalBars = true;
    private int hotbarTop = Integer.MAX_VALUE;
    private int hotbarCenter;
    private static final net.minecraft.resources.Identifier MUSIC_COVER = OrbitDLC.id("music_cover");
    private String coverSource;
    private boolean coverReady;
    private final MusicPlayer music = new MusicPlayer();

    @Override
    protected void onEnable() {
        slotInitialized = false;
        previousTarget = null;
    }

    @Override
    protected void onDisable() {
        stopMusic();
        activity.clear();
        previousTarget = null;
    }

    enum Widget {
        BRAND("Session status"), EFFECTS("Effects"), BINDS("Keybinds"), STAFF("Staff list"),
        TARGET("Target health"), HOTBAR("Hotbar"), POSITION("Coordinates"), FPS("FPS"),
        CLOCK("Local time"), SPEED("Movement speed"), BIOME("Biome"), MUSIC("Music Player"),
        PING("Ping"), COOLDOWNS("Cooldowns"), QUICK_KEYS("Quick keys"), NOTIFICATIONS("Notifications");

        final String label;

        Widget(String label) {
            this.label = label;
        }
    }

    private static final EnumSet<Widget> OLD_DEFAULTS = EnumSet.range(Widget.BRAND, Widget.HOTBAR);
    private static final EnumSet<Widget> NEW_WIDGETS = EnumSet.of(Widget.STAFF, Widget.PING, Widget.COOLDOWNS,
            Widget.QUICK_KEYS, Widget.NOTIFICATIONS);
    private final EnumSet<Widget> visible = EnumSet.complementOf(EnumSet.of(Widget.MUSIC, Widget.BIOME));

    @Override
    public com.google.gson.JsonObject saveSettings() {
        var settings = super.saveSettings();
        var widgets = new com.google.gson.JsonArray();
        visible.forEach(widget -> widgets.add(widget.name()));
        settings.add("widgets", widgets);
        settings.addProperty("hudLayout", 1);
        settings.addProperty("animateHud", animateHud);
        settings.addProperty("survivalBars", survivalBars);
        return settings;
    }

    @Override
    public void loadSettings(com.google.gson.JsonObject settings) {
        animateHud = !settings.has("animateHud") || settings.get("animateHud").getAsBoolean();
        survivalBars = !settings.has("survivalBars") || settings.get("survivalBars").getAsBoolean();
        if (!settings.has("widgets")) return;
        var configured = settings.getAsJsonArray("widgets");
        var widgets = EnumSet.noneOf(Widget.class);
        for (var widget : Widget.values()) {
            if (configured.contains(new com.google.gson.JsonPrimitive(widget.name()))) widgets.add(widget);
        }
        if (!settings.has("hudLayout")) {
            if (widgets.equals(OLD_DEFAULTS)) widgets.addAll(EnumSet.of(Widget.CLOCK, Widget.POSITION, Widget.SPEED));
            if (widgets.contains(Widget.BRAND)) widgets.add(Widget.FPS);
            widgets.addAll(NEW_WIDGETS);
        }
        if (!widgets.contains(Widget.MUSIC)) stopMusic();
        visible.clear();
        visible.addAll(widgets);
    }

    public ModuleSettings settings(net.minecraft.client.gui.screens.Screen parent) {
        return new ModuleSettings("HUD", parent) {
            @Override
            protected void init() {
                var widgets = Widget.values();
                int height = choicesAt(Arrays.stream(widgets).map(widget -> widget.label).toList(),
                        index -> visible.contains(widgets[index]), index -> {
                            Widget widget = widgets[index];
                            if (!visible.remove(widget)) visible.add(widget);
                            else if (widget == Widget.MUSIC) stopMusic();
                        }, 0);
                toggleAt("HUD animations", height + 2, () -> animateHud, () -> animateHud = !animateHud);
                toggleAt("Survival bars", height + 25, () -> survivalBars, () -> survivalBars = !survivalBars);
            }

            @Override
            protected String summary() {
                return "Widgets · " + visible.size() + " / " + Widget.values().length;
            }
        };
    }

    public GuiHud() {
        super("gui", Category.VISUALS);
    }

    @Override
    public String description() {
        return "OrbitDLC HUD. Right-click to choose visible widgets.";
    }

    public void registerHud() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (isEnabled()) activity.tick(client, visible.contains(Widget.NOTIFICATIONS));
        });
        HudElementRegistry.replaceElement(VanillaHudElements.MOB_EFFECTS, vanilla -> (graphics, delta) -> {
            var client = Minecraft.getInstance();
            if (!draws(client, Widget.EFFECTS)) vanilla.extractRenderState(graphics, delta);
        });
        for (var element : List.of(VanillaHudElements.HEALTH_BAR, VanillaHudElements.ARMOR_BAR,
                VanillaHudElements.FOOD_BAR, VanillaHudElements.AIR_BAR, VanillaHudElements.MOUNT_HEALTH)) {
            HudElementRegistry.replaceElement(element, vanilla -> (graphics, delta) -> {
                var client = Minecraft.getInstance();
                if (!replacesVitals(client) || !HudVitals.survival(client)) vanilla.extractRenderState(graphics, delta);
            });
        }
        HudElementRegistry.replaceElement(VanillaHudElements.EXPERIENCE_LEVEL, vanilla -> (graphics, delta) -> {
            if (!replacesVitals(Minecraft.getInstance())) vanilla.extractRenderState(graphics, delta);
        });
        HudElementRegistry.replaceElement(VanillaHudElements.INFO_BAR, vanilla -> (graphics, delta) -> {
            var client = Minecraft.getInstance();
            if (!replacesVitals(client)) {
                vanilla.extractRenderState(graphics, delta);
            } else if (HudVitals.context(client) == HudVitals.Context.LOCATOR) {
                shiftedElement(graphics, 29, 9, () -> vanilla.extractRenderState(graphics, delta));
            }
        });
        HudElementRegistry.replaceElement(VanillaHudElements.HELD_ITEM_TOOLTIP, vanilla -> (graphics, delta) -> {
            var client = Minecraft.getInstance();
            if (replacesVitals(client)) {
                shiftedElement(graphics, HudVitals.survival(client) ? 59 : 45, 15,
                        () -> vanilla.extractRenderState(graphics, delta));
            } else vanilla.extractRenderState(graphics, delta);
        });
        HudElementRegistry.replaceElement(VanillaHudElements.HOTBAR, vanilla -> (graphics, delta) -> {
            var client = Minecraft.getInstance();
            resetForPlayer(client);
            hotbarTop = Integer.MAX_VALUE;
            boolean custom = draws(client, Widget.HOTBAR);
            animate(hotbarReveal, custom ? 1f : 0f, plays(Animations.Part.HOTBAR), 7f);
            float opacity = hotbarReveal.value();
            if (!custom) {
                vanilla.extractRenderState(graphics, delta);
            }
            if (client.player == null || client.player.isSpectator() || opacity <= 0.02f) return;
            HudDrag.updateFrame(client, graphics);
            graphics.pose().pushMatrix();
            try {
                graphics.pose().scale(HudDrag.scale());
                hotbar(graphics, client, opacity);
            } finally {
                graphics.pose().popMatrix();
            }
        });
        HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR, OrbitDLC.id("hud"), (graphics, delta) -> {
            var client = Minecraft.getInstance();
            resetForPlayer(client);
            HudDrag.updateFrame(client, graphics);
            HudDrag.beginPanels();
            if (client.player != null && !client.player.isSpectator()) {
                graphics.pose().pushMatrix();
                graphics.pose().scale(HudDrag.scale());
                try {
                    if (isEnabled()) submitPanels(client);
                    paintPanels(graphics, client);
                } finally {
                    graphics.pose().popMatrix();
                }
            }
        });
    }

    private boolean replacesVitals(Minecraft client) {
        return survivalBars && client.gameMode != null && client.getCameraEntity() == client.player
                && draws(client, Widget.HOTBAR);
    }

    private void shiftedElement(GuiGraphicsExtractor graphics, int vanillaHeight, int gap, Runnable extract) {
        if (hotbarTop == Integer.MAX_VALUE) {
            extract.run();
            return;
        }
        float x = hotbarCenter * HudDrag.scale() - graphics.guiWidth() / 2f;
        float y = hotbarTop * HudDrag.scale() - gap - (graphics.guiHeight() - vanillaHeight);
        graphics.pose().pushMatrix();
        try {
            graphics.pose().translate(x, y);
            extract.run();
        } finally {
            graphics.pose().popMatrix();
        }
    }

    private void resetForPlayer(Minecraft client) {
        if (lastPlayer == client.player) return;
        lastPlayer = client.player;
        pills.clear();
        notices.clear();
        tables.clear();
        rows.clear();
        targets.clear();
        tracks.clear();
        hotbarReveal.set(0f);
        vitals.reset();
        previousTarget = null;
        slotInitialized = false;
    }

    private boolean plays(Animations.Part part) {
        return animateHud && (!Animations.INSTANCE.isEnabled() || Animations.plays(part));
    }

    private static void animate(Animation animation, float value, boolean animated, float speed) {
        if (animated) animation.animate(value, 0f, speed, Easing.CUBIC_OUT);
        else animation.set(value);
    }

    private boolean draws(Minecraft client, Widget widget) {
        return isEnabled() && visible.contains(widget) && client.player != null && !client.player.isSpectator();
    }

    public void moduleToggled(Module module, String displayName) {
        if (module != this && isEnabled() && visible.contains(Widget.NOTIFICATIONS) && Minecraft.getInstance().player != null) {
            activity.notice(module.isEnabled() ? HudActivity.CHECK : HudActivity.INFO,
                    displayName, module.isEnabled() ? "enabled" : "disabled");
        }
    }

    private void hotbar(GuiGraphicsExtractor graphics, Minecraft client, float opacity) {
        int slot = 20;
        int barWidth = slot * 9 + 8;
        int x = (HudDrag.width() - barWidth) / 2;
        int y = HudDrag.height() - slot - 6;
        var layout = replacesVitals(client) ? vitals.layout(client, animateHud) : null;
        int vitalsHeight = layout == null ? 0 : layout.height();
        hotbarTop = y - vitalsHeight + Math.round(13 * (1f - opacity));
        hotbarCenter = x + barWidth / 2;
        y = hotbarTop + vitalsHeight;
        panel(graphics, x, hotbarTop, barWidth, slot + 6 + vitalsHeight, opacity);
        if (vitalsHeight > 0) {
            vitals.draw(graphics, client, layout, x, hotbarTop + 2, barWidth, opacity);
            shape(graphics, x + 8, y, barWidth - 16, 1, 1, alpha(0x603A3741, opacity));
        }
        var inventory = client.player.getInventory();
        int selected = inventory.getSelectedSlot();
        if (!slotInitialized) {
            slotSlide.set(selected);
            slotInitialized = true;
        }
        animate(slotSlide, selected, plays(Animations.Part.SLOT), 8f);
        for (int i = 0; i < 9; i++) {
            shape(graphics, x + 4 + slot * i, y + 3, slot - 2, slot, 5, alpha(0x30292929, opacity));
        }
        int highlight = x + 4 + Math.round(slot * Math.clamp(slotSlide.value(), 0f, 8f));
        shape(graphics, highlight, y + 3, slot - 2, slot, 5, alpha(0xFF33303A, opacity));
        shape(graphics, highlight + 4, y + slot + 1, slot - 10, 1, 1, alpha(OrbitTheme.accent(), opacity));
        for (int i = 0; i < 9; i++) {
            int cell = x + 4 + slot * i;
            var stack = inventory.getItem(i);
            int itemX = cell + (slot - 18) / 2;
            int itemY = y + (slot - 16) / 2 + 3;
            graphics.pose().pushMatrix();
            graphics.pose().translate(itemX + 8, itemY + 8).scale(opacity).translate(-itemX - 8, -itemY - 8);
            graphics.item(stack, itemX, itemY);
            graphics.itemDecorations(client.font, stack, itemX, itemY);
            graphics.pose().popMatrix();
        }
    }

    private void submitPanels(Minecraft client) {
        stats(client);
        if (visible.contains(Widget.BINDS)) {
            var keyRows = HudActivity.keyRows(client);
            if (!keyRows.isEmpty() || editing(client)) submitTable("keys", KEYBINDS, keyRows, HudDrag.Widget.KEYS,
                    MARGIN, Math.round(HudDrag.height() * 0.41f), 92, animateHud);
        }
        if (visible.contains(Widget.STAFF)) staff(client);
        if (visible.contains(Widget.EFFECTS)) potions(client);
        if (visible.contains(Widget.TARGET)) target(client);
        else previousTarget = null;
        if (visible.contains(Widget.MUSIC)) submitMusic(client);
        if (visible.contains(Widget.COOLDOWNS)) {
            centerStrip(client, HudDrag.Widget.COOLDOWNS, activity.cooldowns(), MARGIN);
        }
        if (visible.contains(Widget.QUICK_KEYS)) {
            int safeBottom = (int) Math.ceil((client.player.getAbilities().instabuild ? 30 : 59) / HudDrag.scale());
            int y = HudDrag.height() - Math.max(30, safeBottom) - CHIP - GAP;
            if (replacesVitals(client) && hotbarTop != Integer.MAX_VALUE) y = Math.min(y, hotbarTop - CHIP - 22);
            centerStrip(client, HudDrag.Widget.SHORTCUTS, HudActivity.quickKeys(client), Math.max(MARGIN, y));
        }
        if (visible.contains(Widget.NOTIFICATIONS)) notifications(client);
    }

    private void staff(Minecraft client) {
        var tracked = OrbitStaff.names();
        if (tracked.isEmpty() && !editing(client)) return;

        var onlineNames = new HashSet<String>();
        if (client.getConnection() != null) {
            for (var info : client.getConnection().getOnlinePlayers()) {
                if (info.getProfile() != null && info.getProfile().name() != null) {
                    onlineNames.add(info.getProfile().name().toLowerCase(Locale.ROOT));
                }
            }
        }

        var staffRows = tracked.stream()
                .sorted(Comparator.comparing((String n) -> !onlineNames.contains(n.toLowerCase(Locale.ROOT)))
                        .thenComparing(String::compareToIgnoreCase))
                .limit(8)
                .map(name -> {
                    boolean online = onlineNames.contains(name.toLowerCase(Locale.ROOT));
                    return new Row(HudIcon.PING, name, online ? "Online" : "", online ? "ON" : "OFF");
                })
                .toList();

        submitTable("staff", STAFF, staffRows, HudDrag.Widget.STAFF,
                MARGIN, Math.round(HudDrag.height() * 0.24f), 96, animateHud);
    }

    private void paintPanels(GuiGraphicsExtractor graphics, Minecraft client) {
        var font = client.font;
        pills.draw(animateHud, (content, x, y, width, opacity) ->
                pill(graphics, font, content, Math.round(x), animatedY(y, opacity), Math.round(width), opacity));
        tables.draw(animateHud, (content, x, y, height, opacity) ->
                table(graphics, font, content.title(), Math.round(x), animatedY(y, opacity), content.width(), Math.round(height), opacity));
        rows.draw(animateHud, (content, x, y, width, opacity) ->
                row(graphics, font, content, Math.round(x), animatedY(y, opacity), Math.round(width), opacity));
        targets.draw(animateHud, (content, x, y, width, opacity) ->
                paintTarget(graphics, client, content, Math.round(x), animatedY(y, opacity), opacity));
        tracks.draw(animateHud, (content, x, y, width, opacity) ->
                musicPanel(graphics, client, content, Math.round(x), animatedY(y, opacity), Math.round(width), opacity));
        notices.draw(animateHud, (content, x, y, width, opacity) -> {
            float slide = 12 * (1f - opacity);
            pill(graphics, font, content, Math.round(x + slide), animatedY(y, opacity), Math.round(width), opacity);
        });
    }

    private static int animatedY(float y, float opacity) {
        return Math.round(y + 6 * (1f - opacity));
    }

    private void stats(Minecraft client) {
        var top = new ArrayList<Badge>(4);
        if (visible.contains(Widget.BRAND)) top.add(new Badge("brand", new Pill(LOGO, "OrbitDLC")));
        if (visible.contains(Widget.FPS)) top.add(new Badge("fps", new Pill(HudIcon.FPS, Integer.toString(client.getFps()), "fps")));
        if (visible.contains(Widget.PING) && client.getConnection() != null) {
            var player = client.getConnection().getPlayerInfo(client.player.getUUID());
            if (player != null) top.add(new Badge("ping", new Pill(HudIcon.PING, Integer.toString(player.getLatency()), "ms")));
        }
        if (visible.contains(Widget.SPEED)) {
            double speed = client.player.getDeltaMovement().horizontalDistance() * 20;
            top.add(new Badge("speed", new Pill(HudIcon.SPEED, String.format(Locale.ROOT, "%.1f", speed), "bps")));
        }
        var box = HudDrag.position(HudDrag.Widget.STATUS, MARGIN, MARGIN, stripWidth(client.font, top), CHIP);
        submitStrip(client.font, "stats/", top, box.x(), box.y());
        int x = box.x();
        int y = box.y() + (top.isEmpty() ? 0 : CHIP + GAP);
        if (visible.contains(Widget.CLOCK)) {
            var clock = new Pill(HudIcon.CLOCK, CLOCK_FORMAT.format(LocalTime.now()));
            x += showPill(client.font, "clock", clock, x, y) + GAP;
        }
        if (visible.contains(Widget.POSITION)) {
            var pos = client.player.blockPosition();
            var coordinates = new Pill(HudIcon.POSITION, pos.getX() + "  " + pos.getY() + "  " + pos.getZ());
            var anchor = HudDrag.position(HudDrag.Widget.COORDS, x, y, pillWidth(client.font, coordinates), CHIP);
            x += showPill(client.font, "coordinates", coordinates, anchor.x(), anchor.y()) + GAP;
        }
        if (visible.contains(Widget.BIOME) && client.level != null) {
            var biome = client.level.getBiome(client.player.blockPosition()).unwrapKey();
            if (biome.isPresent()) showPill(client.font, "biome",
                    new Pill(HudIcon.BIOME, biome.get().identifier().getPath().replace('_', ' ')), x, y);
        }
    }

    private void potions(Minecraft client) {
        var potionRows = client.player.getActiveEffects().stream()
                .sorted(Comparator.comparing(effect -> effect.getEffect().value().getDescriptionId()))
                .limit(8).map(effect -> {
                    var description = effect.getEffect().value().getDisplayName().getString();
                    var amplifier = effect.getAmplifier();
                    String level = amplifier == 0 ? "" : Component.translatable("enchantment.level." + (amplifier + 1)).getString();
                    String time = effect.isInfiniteDuration() ? "∞" : HudActivity.minutes(Math.max(0, (effect.getDuration() + 19) / 20));
                    return new Row(HudActivity.effectIcon(effect.getEffect()), description, level, time);
                }).toList();
        if (!potionRows.isEmpty() || editing(client)) submitTable("potions", POTIONS, potionRows, HudDrag.Widget.EFFECTS,
                HudDrag.width() - MARGIN - 100, Math.round(HudDrag.height() * 0.278f), 100, plays(Animations.Part.EFFECTS));
    }

    private void submitTable(String key, Pill header, List<Row> content, HudDrag.Widget widget,
                             int x, int y, int width, boolean animated) {
        var box = HudDrag.position(widget, x, y, width, tableHeight(content.size()));
        tables.show(key, new Table(header, width), box.x(), box.y(), box.h(), animated);
        int center = box.y() + CHIP + 10;
        for (var row : content) {
            rows.show(key + "/" + row.label(), row, box.x(), center, width, animated);
            center += 12;
        }
    }

    private int showPill(net.minecraft.client.gui.Font font, String key, Pill content, int x, int y) {
        int width = pillWidth(font, content);
        pills.show(key, content, x, y, width, animateHud);
        return width;
    }

    private void submitStrip(net.minecraft.client.gui.Font font, String prefix, List<Badge> content, int x, int y) {
        for (var badge : content) x += showPill(font, prefix + badge.key(), badge.pill(), x, y) + GAP;
    }

    private void centerStrip(Minecraft client, HudDrag.Widget widget, List<Badge> content, int y) {
        if (content.isEmpty()) return;
        int width = stripWidth(client.font, content);
        var box = HudDrag.position(widget, (HudDrag.width() - width) / 2, y, width, CHIP);
        submitStrip(client.font, widget.name() + "/", content, box.x(), box.y());
    }

    private void notifications(Minecraft client) {
        var toasts = activity.notifications();
        int y = Math.round(HudDrag.height() * 0.68f);
        if (toasts.isEmpty()) {
            if (editing(client)) centerStrip(client, HudDrag.Widget.NOTIFICATIONS,
                    List.of(new Badge("preview", new Pill(HudActivity.INFO, "Notifications"))), y);
            return;
        }
        int width = toasts.stream().mapToInt(toast -> pillWidth(client.font, toast.pill())).max().orElse(0);
        var box = HudDrag.position(HudDrag.Widget.NOTIFICATIONS, (HudDrag.width() - width) / 2, y,
                width, toasts.size() * (CHIP + GAP) - GAP);
        for (int i = 0; i < toasts.size(); i++) {
            var toast = toasts.get(i);
            int pillWidth = pillWidth(client.font, toast.pill());
            notices.show(Long.toString(toast.time()), toast.pill(), box.x() + (width - pillWidth) / 2,
                    box.y() + i * (CHIP + GAP), pillWidth, animateHud);
        }
    }

    private void target(Minecraft client) {
        LivingEntity target = client.hitResult instanceof EntityHitResult hit
                && hit.getEntity() instanceof LivingEntity living ? living : null;
        if (target == null && editing(client)) target = client.player;
        if (target == null) {
            previousTarget = null;
            return;
        }
        boolean animated = plays(Animations.Part.TARGET);
        if (target != previousTarget) {
            targetHealth.set(0f);
            previousTarget = target;
        }
        float health = Math.clamp(target.getHealth() / Math.max(1f, target.getMaxHealth()), 0f, 1f);
        animate(targetHealth, health, animated, 8f);
        var box = HudDrag.position(HudDrag.Widget.TARGET, HudDrag.width() - MARGIN - 100,
                Math.round(HudDrag.height() * 0.59f), 100, 27);
        var content = new Target(target.getDisplayName().getString(),
                String.format(Locale.ROOT, "%.0f HP", Math.ceil(target.getHealth())), targetHealth.value());
        targets.show("target", content, box.x(), box.y(), box.w(), animated);
    }

    private static void paintTarget(GuiGraphicsExtractor graphics, Minecraft client, Target target, int x, int y, float opacity) {
        panel(graphics, x, y, 100, 27, opacity);
        label(graphics, client.font, fit(client.font, target.name(), 64), x + 8, y + 9, alpha(TEXT, opacity));
        label(graphics, client.font, target.health(), x + 92 - measure(client.font, target.health()), y + 9, alpha(MUTED, opacity));
        shape(graphics, x + 8, y + 17, 84, 4, 2, alpha(0xFF332F3D, opacity));
        int fill = Math.round(84 * target.fill());
        if (fill > 0) shape(graphics, x + 8, y + 17, fill, 4, 2, alpha(OrbitTheme.accent(), opacity));
    }

    private void submitMusic(Minecraft client) {
        int width = Math.min(172, HudDrag.width() - 24);
        if (width < 122) return;
        var track = music.poll();
        updateMusicCover(client, track.cover());
        if (!track.hasTitle() && !editing(client)) return;
        var box = HudDrag.position(HudDrag.Widget.MUSIC, MARGIN, HudDrag.height() - 112, width, 62);
        tracks.show("music", track, box.x(), box.y(), width, animateHud);
    }

    private void musicPanel(GuiGraphicsExtractor graphics, Minecraft client, MusicPlayer.Track track,
                            int x, int y, int width, float opacity) {
        panel(graphics, x, y, width, 62, opacity);
        graphics.enableScissor(x + 7, y + 3, x + width - 7, y + 59);
        try {
            draw(graphics, client, "Music Player", x + 9, y + 6, alpha(OrbitTheme.accent(), opacity));
            if (coverReady) {
                image(graphics, MUSIC_COVER, x + 9, y + 20, 37, opacity);
            } else {
                shape(graphics, x + 9, y + 20, 37, 37, 6, alpha(0xFF2A2730, opacity));
                image(graphics, OrbitDLC.id("music/note.png"), x + 19, y + 30, 17, opacity);
            }
            String title = track.hasTitle() ? track.title() : track.error() ? "Media service unavailable" : "No active track";
            draw(graphics, client, title, x + 53, y + 19, alpha(TEXT, opacity));
            if (track.artist() != null) draw(graphics, client, track.artist(), x + 53, y + 30, alpha(TEXT, opacity));
            musicButton(graphics, x + 53, y + 43, 18, "previous", track.previous(), false, opacity);
            musicButton(graphics, x + 74, y + 43, 19, track.playing() ? "pause" : "play", track.toggle(), true, opacity);
            musicButton(graphics, x + 96, y + 43, 18, "next", track.next(), false, opacity);
        } finally {
            graphics.disableScissor();
        }
    }

    private void stopMusic() {
        music.stop();
        updateMusicCover(Minecraft.getInstance(), null);
    }

    private void updateMusicCover(Minecraft client, String encoded) {
        if (java.util.Objects.equals(coverSource, encoded)) return;
        var textures = client.getTextureManager();
        if (coverReady) textures.release(MUSIC_COVER);
        coverReady = false;
        coverSource = encoded;
        if (encoded == null || encoded.length() > 64_000) return;
        try {
            var pixels = com.mojang.blaze3d.platform.NativeImage.read(java.util.Base64.getDecoder().decode(encoded));
            textures.register(MUSIC_COVER, new net.minecraft.client.renderer.texture.DynamicTexture(
                    () -> "OrbitDLC music cover", pixels));
            coverReady = true;
        } catch (java.io.IOException | IllegalArgumentException ignored) {
            // Keep showing the music icon if the application supplies a malformed image.
        }
    }

    private static void musicButton(GuiGraphicsExtractor graphics, int x, int y, int w,
                                    String icon, boolean enabled, boolean primary, float opacity) {
        shape(graphics, x, y, w, 14, 5, alpha(enabled ? (primary ? 0xFF3B3344 : 0x665F5260) : 0xFF242227, opacity));
        image(graphics, OrbitDLC.id("music/" + icon + ".png"), x + (w - 10) / 2, y + 2, 10, opacity);
    }

    boolean clickMusic(HudDrag.Bounds box, double x, double y) {
        if (!isEnabled() || !visible.contains(Widget.MUSIC)) return false;
        double localX = x - box.x();
        double localY = y - box.y();
        if (localY < 43 || localY >= 57) return false;
        var track = music.current();
        if (localX >= 53 && localX < 71 && track.previous()) music.control("previous");
        else if (localX >= 74 && localX < 93 && track.toggle()) music.control("toggle");
        else if (localX >= 96 && localX < 114 && track.next()) music.control("next");
        else return false;
        return true;
    }

    private static void draw(GuiGraphicsExtractor graphics, Minecraft client, String text, int x, int y, int color) {
        label(graphics, client.font, text, x, y + 4, color);
    }

    private static boolean editing(Minecraft client) {
        return client.gui.screen() instanceof ClickGui
                || client.gui.screen() instanceof net.minecraft.client.gui.screens.ChatScreen;
    }
}