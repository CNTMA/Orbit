package dev.orbitvisual.gui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.orbitvisual.OrbitVisual;
import dev.orbitvisual.module.HudModule;
import dev.orbitvisual.module.HudModule.Notice;
import dev.orbitvisual.module.HudModule.Widget;
import dev.orbitvisual.module.VisualModule;
import dev.orbitvisual.module.ThemeModule;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.EntityHitResult;

import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

import static dev.orbitvisual.gui.AtlasFont.ICONS;
import static dev.orbitvisual.gui.AtlasFont.MEDIUM;
import static dev.orbitvisual.gui.AtlasFont.REGULAR;

public final class HudOverlay {
    private static final Widget[] WIDGETS = Widget.values();
    private static final int TEXT = 0xffedf5ff;
    private static final int MUTED = 0xffa4b8cb;
    private static final int ROW = 28;
    private static final int MAX_EFFECTS = 8;
    private static final float VITALS_PIXEL = 1.6f;
    private static final float VITALS_PAD_X = 8, VITALS_PAD_Y = 5;
    private static final Identifier XP_TRACK = OrbitVisual.id("hud/xp_track");
    private static final Identifier XP_FILL = OrbitVisual.id("hud/xp_fill");
    private static final Map<Identifier, Identifier> VITAL_SPRITES = Map.ofEntries(
            vitalSprite("heart/full"), vitalSprite("heart/half"), vitalSprite("heart/container"),
            vitalSprite("food_full"), vitalSprite("food_half"), vitalSprite("food_empty"),
            vitalSprite("food_full_hunger"), vitalSprite("food_half_hunger"), vitalSprite("food_empty_hunger"));
    private static final EnumMap<Widget, Panel> PANELS = new EnumMap<>(Widget.class);
    private static final Roll FPS = new Roll();
    private static final TargetCard TARGET_CARD = new TargetCard();
    private static final Roll LATENCY = new Roll();
    private static final Roll ONLINE = new Roll();
    private static final Rows<MobEffectInstance> EFFECT_ROWS = new Rows<>();
    private static final Rows<VisualModule> BIND_ROWS = new Rows<>();
    private static final Rows<Notice> NOTICE_ROWS = new Rows<>();
    private static final SlotPulse[] SLOTS = new SlotPulse[9];
    private static long lastFrame;
    private static boolean glassSubmitted;
    private static Player sampledPlayer;
    private static int sampledTick;
    private static long sampledAt;
    private static List<MobEffectInstance> sampledEffects = List.of();
    private static List<VisualModule> sampledBinds = List.of();
    private static int speedTenths;
    private static String speedText = "0.0";
    private static float grid, selectedSlot = -1, speed;
    private static Layout editingLayout;
    private static Drag drag;

    static {
        for (Widget widget : Widget.values()) PANELS.put(widget, new Panel());
        for (int i = 0; i < SLOTS.length; i++) SLOTS[i] = new SlotPulse();
    }

    private HudOverlay() {}

    public interface ContextBar {
        boolean orbitvisual$experienceBar();
        boolean orbitvisual$alternateBar();
        void orbitvisual$previewVitals(GuiGraphicsExtractor graphics, Player player);
    }

    public static void initialize() {
        for (var layer : List.of(VanillaHudElements.HEALTH_BAR, VanillaHudElements.FOOD_BAR,
                VanillaHudElements.INFO_BAR, VanillaHudElements.EXPERIENCE_LEVEL)) {
            HudElementRegistry.replaceElement(layer, original -> (graphics, delta) -> vitals(layer, original, graphics, delta));
        }
    }

    public static boolean customVitals(Minecraft client) {
        return isStudio(client) || visible(client) && OrbitVisual.hud().shows(Widget.VITALS) && survivalStats(client);
    }

    private static Map.Entry<Identifier, Identifier> vitalSprite(String name) {
        return Map.entry(Identifier.withDefaultNamespace("hud/" + name), OrbitVisual.id("hud/" + name));
    }

    public static Identifier vitalsSprite(Minecraft client, Identifier vanilla) {
        return customVitals(client) ? VITAL_SPRITES.getOrDefault(vanilla, vanilla) : vanilla;
    }

    private static boolean survivalStats(Minecraft client) {
        return client.gameMode != null && client.gameMode.canHurtPlayer() && client.getCameraEntity() instanceof Player;
    }

    private static Box vitalsSize(Minecraft client) {
        var player = client.getCameraEntity() instanceof Player camera ? camera : client.player;
        int rows = Math.max(1, Mth.ceil((Math.max(player.getHealth(), player.getMaxHealth()) + Mth.ceil(player.getAbsorptionAmount())) / 20f));
        int rowStep = Math.max(3, 12 - rows);
        return dimensions(182 * VITALS_PIXEL + 2 * VITALS_PAD_X,
                (15 + (rows - 1) * rowStep) * VITALS_PIXEL + 2 * VITALS_PAD_Y);
    }

    private static float vitalsIconRow(Box size) {
        return size.h - VITALS_PAD_Y - 15 * VITALS_PIXEL;
    }

    private static void vitals(Identifier layer, HudElement original, GuiGraphicsExtractor gui, DeltaTracker delta) {
        var client = Minecraft.getInstance();
        if (!customVitals(client) || layer.equals(VanillaHudElements.INFO_BAR) && !((ContextBar) client.gui.hud).orbitvisual$experienceBar()) {
            original.extractRenderState(gui, delta);
            return;
        }
        Layout layout = Layout.of(gui.guiWidth(), gui.guiHeight());
        var hud = OrbitVisual.hud();
        Box size = vitalsSize(client);
        float factor = fitScale(Widget.VITALS, hud, layout, size);
        Box box = position(Widget.VITALS, hud, layout, size.scaled(factor));
        if (layer.equals(VanillaHudElements.HEALTH_BAR)) {
            // Hearts are the first vitals layer. Submit the lens once, before the sprites and XP.
            int accent = ARGB.color(255, hud.renderedAccent());
            var g = hudGraphics(gui, client, layout, accent).transform(0, 0, box.x, box.y, factor, 1);
            glass(g, size, accent);
        }
        float iconRow = box.y + vitalsIconRow(size) * factor;
        float pixel = VITALS_PIXEL * layout.scale * factor;
        var pose = gui.pose();
        pose.pushMatrix();
        try {
            pose.translate((box.x + VITALS_PAD_X * factor) * layout.scale, iconRow * layout.scale).scale(pixel, pixel);
            if (layer.equals(VanillaHudElements.INFO_BAR)) {
                experience(gui, client.player.experienceProgress);
            } else if (layer.equals(VanillaHudElements.EXPERIENCE_LEVEL)) {
                level(gui, client, client.player.experienceLevel);
            } else {
                // Vanilla computes half hearts, absorption, debuffs, blinking and mount visibility.
                pose.translate(-(gui.guiWidth() / 2 - 91), -(gui.guiHeight() - 39));
                original.extractRenderState(gui, delta);
            }
        } finally {
            pose.popMatrix();
        }
    }

    private static void experience(GuiGraphicsExtractor gui, float fraction) {
        gui.blitSprite(RenderPipelines.GUI_TEXTURED, XP_TRACK, 0, 10, 182, 5);
        int progress = Mth.clamp((int) (fraction * 183), 0, 182);
        if (progress > 0) gui.blitSprite(RenderPipelines.GUI_TEXTURED, XP_FILL, 182, 5, 0, 0, 0, 10, progress, 5);
    }

    private static void level(GuiGraphicsExtractor gui, Minecraft client, int value) {
        if (value <= 0) return;
        String text = Integer.toString(value);
        float scale = Math.min(1, 19f / client.font.width(text));
        gui.pose().translate(91, 0).scale(scale, scale);
        gui.centeredText(client.font, text, 0, 0, 0xff9ee65a);
    }

    private static void studioVitals(GuiGraphicsExtractor gui, OrbitGraphics g, Box box, Minecraft client) {
        g.pushPose(VITALS_PAD_X, vitalsIconRow(box), 16 * VITALS_PIXEL);
        try {
            ((ContextBar) client.gui.hud).orbitvisual$previewVitals(gui, client.player);
            experience(gui, client.player.experienceProgress);
            level(gui, client, client.player.experienceLevel);
        } finally {
            gui.pose().popMatrix();
        }
    }

    private static boolean isStudio(Minecraft client) {
        return client.gui.screen() instanceof HudStudioScreen;
    }

    public static boolean visible(Minecraft client) {
        HudModule hud = OrbitVisual.hud();
        return hud != null && (hud.enabled() || isStudio(client)) && canRender(client);
    }

    public static boolean needsBackdrop(Minecraft client) {
        // Live vitals are extracted by vanilla before our other widgets reset glassSubmitted.
        return customVitals(client) || glassSubmitted && canRender(client);
    }

    public static void onTargetHit(Minecraft client, LivingEntity victim) {
        HudModule hud = OrbitVisual.hud();
        if (hud == null || !hud.enabled() || !hud.shows(Widget.TARGET) || !canRender(client)
                || client.gui.screen() != null || victim == client.player) return;
        if (TARGET_CARD.shows(victim) || client.hitResult instanceof EntityHitResult hit && hit.getEntity() == victim) {
            TARGET_CARD.hit(victim, System.nanoTime() / 1_000_000L);
        }
    }

    private static boolean canRender(Minecraft client) {
        var screen = client.gui.screen();
        return client.player != null && client.gui.overlay() == null && (isStudio(client)
                || !client.gui.hud.isHidden() && (screen == null || screen instanceof ChatScreen || screen instanceof ClickGui));
    }

    public static boolean replaces(Minecraft client, Widget widget) {
        HudModule hud = OrbitVisual.hud();
        return hud != null && canRender(client) && ((hud.enabled() && hud.shows(widget)) || PANELS.get(widget).alpha > 0.10f)
                && (widget != Widget.HOTBAR || !client.player.isSpectator());
    }

    public static void extract(GuiGraphicsExtractor graphics, DeltaTracker tracker) {
        glassSubmitted = false;
        Minecraft client = Minecraft.getInstance();
        if (!canRender(client)) {
            finishEditing();
            if (lastFrame != 0) resetMotion();
            return;
        }

        HudModule hud = OrbitVisual.hud();
        HudStudioScreen studio = client.gui.screen() instanceof HudStudioScreen editor ? editor : null;
        if (studio == null && !hud.enabled() && lastFrame == 0) return;
        Layout layout = Layout.of(graphics.guiWidth(), graphics.guiHeight());
        editingLayout = studio != null ? layout : null;
        Frame frame = new Frame(client, hud);
        float seconds = lastFrame == 0 ? 1f / 60 : Mth.clamp((frame.now - lastFrame) / 1000f, 0, 0.05f);
        lastFrame = frame.now;
        selectedSlot = selectedSlot < 0 ? client.player.getInventory().getSelectedSlot()
                : Motion.approach(selectedSlot, client.player.getInventory().getSelectedSlot(), seconds, 17);
        speed = Motion.approach(speed, (float) client.player.getDeltaMovement().horizontalDistance() * 20, seconds, 12);
        grid = Motion.approach(grid, studio != null && hud.gridVisible() ? 1 : 0, seconds, 17);
        var g = hudGraphics(graphics, client, layout, frame.accent);
        if (studio != null && hud.gridVisible()) {
            g.hudGrid(layout.width, layout.height, hud.gridStep(), frame.accent, grid);
            if (drag != null) snapGuides(g, layout, PANELS.get(drag.widget).target, frame.accent);
        }

        boolean animating = false;
        Widget selected = studio == null ? null : studio.selected();
        for (int i = 0; i < WIDGETS.length + (selected == null ? 0 : 1); i++) {
            Widget widget = i == WIDGETS.length ? selected : WIDGETS[i];
            if (widget == selected && i < WIDGETS.length) continue;
            Panel panel = PANELS.get(widget);
            Box size = studio != null || hud.enabled() && hud.shows(widget) ? size(widget, frame, studio != null) : null;
            if (size != null) panel.factor = fitScale(widget, hud, layout, size);
            Box target = size == null ? null : position(widget, hud, layout, size.scaled(panel.factor));
            if (studio == null && widget == Widget.VITALS) {
                panel.target = panel.box = target;
                continue;
            }
            if (studio != null) {
                panel.target = panel.box = target;
                panel.alpha = target == null ? 0 : 1;
            } else {
                panel.advance(target, frame.now, seconds, widget.ordinal());
            }
            if (panel.alpha <= 0.001f || panel.box == null) continue;
            animating = true;
            Box box = panel.box.confined(layout);
            float visibility = Motion.ease(panel.alpha);
            float zoom = 0.96f + visibility * 0.04f;
            float vertical = (visibility - 1) * 9;
            if (widget == Widget.HOTBAR) vertical *= -1;
            OrbitGraphics part = g.transform(box.x + box.w / 2, box.y + box.h / 2, 0, vertical, zoom, visibility)
                    .transform(0, 0, box.x, box.y, panel.factor, 1);
            Box content = dimensions(box.w / panel.factor, box.h / panel.factor);
            // Notices have individual animated strips, and TargetCard owns its own lens.
            if (widget != Widget.NOTICES && widget != Widget.TARGET) glass(part, content, frame.accent);
            switch (widget) {
                case WATERMARK -> watermark(part, content, frame);
                case EFFECTS -> effects(graphics, part, content, frame, seconds);
                case BINDS -> binds(part, content, frame, seconds);
                case NOTICES -> notices(part, content, frame, seconds);
                case COORDINATES -> coordinates(part, content, frame);
                case INVENTORY -> inventory(graphics, part, content, frame);
                case HOTBAR -> hotbar(graphics, part, content, frame);
                case VITALS -> studioVitals(graphics, part, content, client);
                case TARGET -> {
                    if (frame.target != null) {
                        glassSubmitted = true;
                        TARGET_CARD.draw(part, frame.target, seconds, frame.now);
                    }
                }
            }
            if (studio != null) {
                if (!hud.shows(widget)) g.round(box.x, box.y, box.w, box.h, 6, 0x660a1018);
                editOutline(g, box, frame.accent, widget == selected ? 1 : .47f, widget == selected ? 1 : 0);
            }
        }
        if (studio == null && !hud.enabled() && !animating) resetMotion();
    }

    private static OrbitGraphics hudGraphics(GuiGraphicsExtractor graphics, Minecraft client, Layout layout, int accent) {
        var window = client.getWindow();
        return new OrbitGraphics(graphics, 0, 0, layout.scale, 1,
                GlassBackdrop.prepare(window.getWidth(), window.getHeight()), accent, ThemeModule.active().glass);
    }

    private static float fitScale(Widget widget, HudModule hud, Layout layout, Box size) {
        return Math.min(hud.scale(widget), Math.min(layout.width / size.w, layout.height / size.h));
    }

    private static Box position(Widget widget, HudModule hud, Layout layout, Box size) {
        HudModule.Position position = hud.position(widget);
        float maxX = layout.width - size.w;
        float maxY = layout.height - size.h;
        float x = maxX * position.x();
        float y = maxY * position.y();
        if (hud.usesDefaultPosition(widget)) {
            switch (widget) {
                case WATERMARK -> y = layout.height * (32f / 1080);
                case EFFECTS -> { x = layout.width * (32f / 1920); y = layout.height * (304f / 1080); }
                case BINDS -> { x = layout.width * (387f / 1920); y = layout.height * (304f / 1080); }
                case NOTICES -> y = layout.height * (671f / 1080);
                case COORDINATES -> { x = 16; y = layout.height - 104; }
                case INVENTORY -> { x = maxX - 24; y = layout.height * (737f / 1080); }
                case HOTBAR -> {
                    var client = Minecraft.getInstance();
                    y = layout.height - size.h;
                    if (hud.shows(Widget.VITALS) && survivalStats(client)
                            && hud.usesDefaultPosition(Widget.VITALS) && !alternateLayout(client)) {
                        Box vitals = vitalsSize(client);
                        y -= vitals.h * fitScale(Widget.VITALS, hud, layout, vitals) + 16;
                    }
                }
                case VITALS -> {
                    var client = Minecraft.getInstance();
                    y = layout.height - size.h - 6;
                    if (alternateLayout(client))
                        y = Math.min(y, layout.height - 42 / layout.scale - size.h);
                    else if (!hud.shows(Widget.HOTBAR))
                        y = Math.min(y, layout.height - 23 / layout.scale - size.h);
                    else if (isStudio(client) && (!hud.shows(Widget.VITALS) || !survivalStats(client))
                            && hud.usesDefaultPosition(Widget.HOTBAR)) {
                        // Keep the real hotbar anchored in place when only the editor can see the vitals.
                        Box hotbar = hotbarSize(client.player.getOffhandItem());
                        y -= hotbar.h * fitScale(Widget.HOTBAR, hud, layout, hotbar) + 10;
                    }
                }
            }
        }
        return new Box(x, y, size.w, size.h).confined(layout);
    }

    private static boolean alternateLayout(Minecraft client) {
        return client.player.isPassenger() || ((ContextBar) client.gui.hud).orbitvisual$alternateBar();
    }

    private static Box size(Widget widget, Frame frame, boolean editing) {
        return switch (widget) {
            case WATERMARK -> dimensions(316, 34);
            case EFFECTS -> frame.effects.isEmpty() && !editing ? null : dimensions(230, 32 + Math.max(1, frame.effects.size()) * ROW);
            case BINDS -> frame.binds.isEmpty() && !editing ? null : dimensions(204, 32 + Math.max(1, frame.binds.size()) * ROW);
            case NOTICES -> frame.notices.isEmpty() && !editing ? null
                    : dimensions(frame.notices.stream().map(HudOverlay::noticeWidth).max(Float::compare).orElse(266f),
                            Math.max(1, frame.notices.size()) * 39 - 5);
            case COORDINATES -> dimensions(340, 34);
            case INVENTORY -> dimensions(296, 95);
            case HOTBAR -> !editing && frame.client.player.isSpectator() ? null : hotbarSize(frame.offhand);
            case VITALS -> editing || survivalStats(frame.client) ? vitalsSize(frame.client) : null;
            case TARGET -> frame.target == null ? null : dimensions(TargetCard.WIDTH, TargetCard.HEIGHT);
        };
    }

    private static Box dimensions(float width, float height) { return new Box(0, 0, width, height); }

    private static Box hotbarSize(ItemStack offhand) { return dimensions(offhand.isEmpty() ? 370 : 416, 48); }

    private static void watermark(OrbitGraphics g, Box b, Frame f) {
        symbol(g, 0, b.x + 12, b.y + 8, 18, f.accent);
        MEDIUM.draw(g, "Orbit", b.x + 35, b.y + 17, 14, TEXT);
        separator(g, b.x + 83, b.y + 9);
        symbol(g, 5, b.x + 90, b.y + 10, 15, f.accent);
        stat(g, b.x + 113, b.y, FPS, f.client.getFps(), "fps", 50, f.now, 700);
        separator(g, b.x + 165, b.y + 9);
        symbol(g, 6, b.x + 173, b.y + 9, 15, f.accent);
        stat(g, b.x + 193, b.y, LATENCY, f.latency, "ms", 36, f.now, 0);
        separator(g, b.x + 228, b.y + 9);
        symbol(g, 7, b.x + 237, b.y + 9, 15, f.accent);
        stat(g, b.x + 258, b.y, ONLINE, f.online, "онлайн", 53, f.now, 0);
    }

    private static void stat(OrbitGraphics g, float x, float y, Roll roll, int value, String unit, float width, long now, long interval) {
        roll.update(value, now, interval);
        float progress = Motion.out((now - roll.changedAt) / 155f);
        var area = g.clipped(x - 1, y + 9, width, 17, 1);
        if (progress < 1) {
            var old = area.transform(x, y, 0, -progress * 8, 1, (1 - progress) * (1 - progress));
            MEDIUM.draw(old, roll.old, x, y + 17, 14, TEXT);
        }
        var current = area.transform(x, y, 0, (1 - progress) * 8, 1, progress);
        MEDIUM.draw(current, roll.value, x, y + 17, 14, TEXT);
        float unitX = x + Mth.lerp(progress, MEDIUM.width(roll.old, 14), MEDIUM.width(roll.value, 14)) + 2;
        REGULAR.draw(area, unit, unitX, y + 18, 11, MUTED);
    }

    private static void number(OrbitGraphics g, float x, float y, String number, String unit) {
        MEDIUM.draw(g, number, x, y + 17, 14, TEXT);
        REGULAR.draw(g, unit, x + MEDIUM.width(number, 14) + 2, y + 18, 11, MUTED);
    }

    private static void separator(OrbitGraphics g, float x, float y) {
        g.round(x, y, 1, 16, 0.5f, 0x495b83aa);
    }

    private static void effects(GuiGraphicsExtractor gui, OrbitGraphics g, Box b, Frame f, float seconds) {
        listHeader(g, b, "Potions", 10, f.accent);
        EFFECT_ROWS.update(f.effects, effect -> effect.getEffect(), seconds);
        if (EFFECT_ROWS.empty() && editingLayout != null) REGULAR.draw(g, "Нет эффектов", b.x + 13, b.y + 44, 13, MUTED);
        var body = g.clipped(b.x + 1, b.y + 30, b.w - 2, b.h - 31, 1);
        for (var entry : EFFECT_ROWS.entries.values()) {
            MobEffectInstance effect = entry.value;
            float y = b.y + 45 + entry.row * ROW;
            float alpha = Motion.ease(entry.alpha);
            var row = body.transform(b.x, y, (alpha - 1) * 5, 0, 1, alpha);
            if (y + 6 < b.y + b.h) sprite(gui, row, Hud.getMobEffectSprite(effect.getEffect()), b.x + 12, y - 8, 16);
            String name = effect.getEffect().value().getDisplayName().getString();
            if (effect.getAmplifier() > 0) name += " " + (effect.getAmplifier() + 1);
            MEDIUM.draw(row, MEDIUM.fit(name, 14, 121), b.x + 35, y, 14, TEXT);
            float end = b.x + b.w - 15;
            row.roundGradient(end - 53, y - 9, 53, 18, 5, 0x70375476, 0x551e3450);
            float time = effect.isInfiniteDuration() ? 1 : (effect.getDuration() % 80) / 80f;
            dial(row, end - 43, y, time, f.accent);
            MEDIUM.centered(row, duration(effect), end - 18, y, 12, TEXT);
        }
    }

    private static void binds(OrbitGraphics g, Box b, Frame f, float seconds) {
        listHeader(g, b, "Key binds", 11, f.accent);
        BIND_ROWS.update(f.binds, module -> module, seconds);
        if (BIND_ROWS.empty() && editingLayout != null) REGULAR.draw(g, "Нет биндов", b.x + 13, b.y + 44, 13, MUTED);
        var body = g.clipped(b.x + 1, b.y + 30, b.w - 2, b.h - 31, 1);
        for (var entry : BIND_ROWS.entries.values()) {
            VisualModule module = entry.value;
            float y = b.y + 45 + entry.row * ROW;
            float alpha = Motion.ease(entry.alpha);
            var row = body.transform(b.x, y, (alpha - 1) * 5, 0, 1, alpha);
            symbol(row, module instanceof ThemeModule ? 4 : 1, b.x + 12, y - 8, 16,
                    module.enabled() || module instanceof ThemeModule ? f.accent : MUTED);
            MEDIUM.draw(row, module.name(), b.x + 34, y, 14, TEXT);
            String key = InputConstants.Type.KEYBOARD.getOrCreate(module.key()).getDisplayName().getString().toUpperCase(Locale.ROOT);
            float cap = Mth.clamp(MEDIUM.width(key, 13) + 11, 24, 58);
            float x = b.x + b.w - 13 - cap;
            row.roundGradient(x, y - 9, cap, 18, 5, 0x75385779, 0x551c334c);
            MEDIUM.centered(row, MEDIUM.fit(key, 13, cap - 8), x + cap / 2, y, 13, TEXT);
        }
    }

    private static void listHeader(OrbitGraphics g, Box b, String title, int icon, int accent) {
        MEDIUM.draw(g, title, b.x + 12, b.y + 19, 15, TEXT);
        symbol(g, icon, b.x + b.w - 30, b.y + 10, 16, accent);
    }

    private static float noticeWidth(Notice notice) {
        return Math.max(263, 93 + MEDIUM.width("Функция " + notice.module() + " " + noticeVerb(notice), 13));
    }

    private static String noticeVerb(Notice notice) {
        return notice.enabled() ? "активирована" : "отключена";
    }

    private static void notices(OrbitGraphics g, Box b, Frame f, float seconds) {
        NOTICE_ROWS.update(f.notices, notice -> notice, seconds);
        if (f.notices.isEmpty()) {
            if (editingLayout != null) {
                glass(g, b, f.accent);
                information(g, b.x + 16, b.y + 17, f.accent);
                MEDIUM.draw(g, "Уведомления", b.x + 36, b.y + 17, 14, TEXT);
            }
            return;
        }
        for (var entry : NOTICE_ROWS.entries.values()) {
            Notice notice = entry.value;
            long age = f.now - notice.at();
            float remaining = Math.max(0, 1 - age / (float) HudModule.NOTICE_LIFETIME);
            float enter = Motion.out(age / 320f);
            float leave = Motion.ease(remaining * 7);
            if (leave <= 0) continue;
            float w = noticeWidth(notice);
            float x = b.x + (b.w - w) / 2;
            float y = b.y + entry.row * 39;
            var strip = g.transform(x + w / 2, y + 17, 0, (1 - enter) * 13 - (1 - leave) * 6,
                    0.91f + enter * 0.09f, enter * leave);
            glass(strip, new Box(x, y, w, 34), f.accent);
            information(strip, x + 17, y + 16, f.accent);
            String prefix = "Функция ";
            MEDIUM.draw(strip, prefix, x + 39, y + 16, 13, TEXT);
            float nameX = x + 39 + MEDIUM.width(prefix, 13);
            MEDIUM.draw(strip, notice.module(), nameX, y + 16, 13, f.accent);
            MEDIUM.draw(strip, " " + noticeVerb(notice), nameX + MEDIUM.width(notice.module(), 13), y + 16, 13, TEXT);
            float toggle = notice.enabled() ? Motion.out((age - 70) / 260f) : 1 - Motion.out((age - 70) / 260f);
            float toggleX = x + w - 42;
            strip.glow(toggleX - 5, y + 2, 40, 27, ARGB.color(Math.round(toggle * 148), f.accent));
            strip.roundGradient(toggleX, y + 9, 31, 14, 7, ARGB.srgbLerp(toggle, 0xff455b71, f.accent),
                    ARGB.srgbLerp(toggle, 0xff25394f, ARGB.srgbLerp(0.42f, f.accent, 0xff15304f)));
            strip.round(toggleX + 3 + toggle * 13, y + 11, 12, 10, 5, TEXT);
            strip.round(x + 5, y + 31, (w - 10) * Math.min(enter, remaining), 1.6f, 0.8f, f.accent);
        }
    }

    private static void coordinates(OrbitGraphics g, Box b, Frame f) {
        var player = f.client.player;
        var pos = player.blockPosition();
        String coordinates = "x: " + pos.getX() + "  y: " + pos.getY() + "  z: " + pos.getZ();
        glyph(g, "y", b.x + 18, b.y + 17, 16, f.accent);
        float size = Math.min(14, 137 * 14 / MEDIUM.width(coordinates, 14));
        MEDIUM.draw(g, coordinates, b.x + 34, b.y + 17, size, TEXT);
        separator(g, b.x + 175, b.y + 9);
        glyph(g, "g", b.x + 192, b.y + 17, 14, f.accent);
        int tenths = Math.round(speed * 10);
        if (speedTenths != tenths) {
            speedTenths = tenths;
            speedText = tenths / 10 + "." + tenths % 10;
        }
        number(g, b.x + 206, b.y, speedText, "б/с");
        separator(g, b.x + 260, b.y + 9);
        symbol(g, 9, b.x + 267, b.y + 8, 18, f.accent);
        var server = f.client.getCurrentServer();
        String name = server == null ? "Single" : MEDIUM.fit(server.name, 12, 42);
        MEDIUM.draw(g, name, b.x + 291, b.y + 17, 13, TEXT);
    }

    private static void inventory(GuiGraphicsExtractor gui, OrbitGraphics g, Box b, Frame f) {
        var inventory = f.client.player.getInventory();
        for (int row = 0; row < 3; row++) {
            float y = b.y + 4 + row * 29;
            for (int column = 0; column < 9; column++) {
                float x = b.x + 5 + column * 32;
                if (column > 0) g.roundGradient(x, y + 5, 1.5f, 19, 0.75f, 0x38456d91, 0x18394d65);
                item(gui, g, f.client, inventory.getItem(9 + row * 9 + column), x + 5, y + 4, 22);
            }
        }
    }

    private static void hotbar(GuiGraphicsExtractor gui, OrbitGraphics g, Box b, Frame f) {
        var inventory = f.client.player.getInventory();
        float start = b.x + 5;
        if (!f.offhand.isEmpty()) {
            g.round(start + 1, b.y + 4, 39, 39, 7, 0x55426381);
            item(gui, g, f.client, f.offhand, start + 7, b.y + 10, 26);
            start += 46;
        }
        float selector = start + selectedSlot * 40;
        g.roundGradient(selector, b.y + 3, 40, 41, 7, ARGB.color(84, f.accent), ARGB.color(34, f.accent));
        g.round(selector + 6, b.y + 4.5f, 28, 1.3f, .65f, ARGB.color(126, f.accent));
        g.round(selector + 9, b.y + 40, 22, 2, 1, f.accent);
        for (int i = 0; i < 9; i++) {
            ItemStack stack = inventory.getItem(i);
            float bump = SLOTS[i].update(stack, f.now);
            float size = 27 + bump * 5;
            item(gui, g, f.client, stack, start + i * 40 + 20 - size / 2, b.y + 23 - size / 2, size);
        }
    }

    private static void glass(OrbitGraphics g, Box b, int accent) {
        glassSubmitted = true;
        g.hudGlass(b.x, b.y, b.w, b.h, accent);
    }

    private static void sprite(GuiGraphicsExtractor gui, OrbitGraphics g, net.minecraft.resources.Identifier texture,
                               float x, float y, float size) {
        g.pushPose(x, y, size);
        try {
            gui.blitSprite(RenderPipelines.GUI_TEXTURED, texture, 0, 0, 16, 16, g.tinted(0xffffffff));
        } finally {
            gui.pose().popMatrix();
        }
    }

    private static void item(GuiGraphicsExtractor gui, OrbitGraphics g, Minecraft mc, ItemStack item, float x, float y, float size) {
        if (item.isEmpty()) return;
        g.pushPose(x, y, size);
        try {
            gui.item(item, 0, 0);
            gui.itemDecorations(mc.font, item, 0, 0);
        } finally {
            gui.pose().popMatrix();
        }
    }

    private static String duration(MobEffectInstance effect) {
        if (effect.isInfiniteDuration()) return "∞";
        long seconds = Math.max(0, effect.getDuration()) / 20;
        return "%d:%02d".formatted(seconds / 60, seconds % 60);
    }

    private static void symbol(OrbitGraphics g, int index, float x, float y, float size, int accent) {
        g.glow(x - 6, y - 6, size + 12, size + 12, ARGB.color(103, accent));
        if (index == 10) {
            dial(g, x + size / 2, y + size / 2, 0.82f, accent);
            for (int i = 0; i < 4; i++) {
                float dotX = x + 2 + i % 2 * (size - 7);
                float dotY = y + 2 + i / 2 * (size - 7);
                g.round(dotX, dotY, 3, 3, 1.5f, accent);
            }
        } else if (index == 11) {
            for (int i = 0; i < 4; i++) {
                float dotX = x + 1 + i % 2 * (size - 6);
                float dotY = y + 1 + i / 2 * (size - 6);
                g.round(dotX, dotY, 4, 4, 1.4f, accent);
            }
            g.round(x + size / 2 - 2, y + size / 2 - 2, 4, 4, 1.3f, accent);
        } else {
            g.icon(index, x, y, size, accent);
        }
    }

    private static void glyph(OrbitGraphics g, String icon, float x, float y, float size, int accent) {
        g.glow(x - 13, y - 13, 26, 26, ARGB.color(114, accent));
        ICONS.centered(g, icon, x, y, size, accent);
    }

    private static void information(OrbitGraphics g, float x, float y, int accent) {
        g.glow(x - 14, y - 14, 28, 28, ARGB.color(117, accent));
        g.round(x - 7, y - 7, 14, 14, 7, accent);
        g.round(x - 5.4f, y - 5.4f, 10.8f, 10.8f, 5.4f, 0xff0a2133);
        g.round(x - 0.8f, y - 3.3f, 1.6f, 1.6f, 0.8f, accent);
        g.round(x - 0.8f, y - 0.5f, 1.6f, 4, 0.8f, accent);
    }

    private static void dial(OrbitGraphics g, float x, float y, float amount, int accent) {
        g.round(x - 5.5f, y - 5.5f, 11, 11, 5.5f, ARGB.color(92, accent));
        g.round(x - 3.9f, y - 3.9f, 7.8f, 7.8f, 3.9f, 0xff152b42);
        float radius = 4.7f;
        int steps = Math.max(1, (int) Math.ceil(amount * 10));
        float lastX = x;
        float lastY = y - radius;
        for (int step = 1; step <= steps; step++) {
            float angle = Math.min(amount, step / 10f) * Mth.TWO_PI;
            float nextX = x + Mth.sin(angle) * radius;
            float nextY = y - Mth.cos(angle) * radius;
            if (nextX != lastX || nextY != lastY) g.line(lastX, lastY, nextX, nextY, 1.5f, accent);
            lastX = nextX;
            lastY = nextY;
        }
    }

    private static void editOutline(OrbitGraphics g, Box b, int accent, float gridAlpha, float lift) {
        int color = ARGB.color(Math.round(gridAlpha * (118 + lift * 137)), accent);
        float length = 8 + lift * 10;
        for (int corner = 0; corner < 4; corner++) {
            boolean right = (corner & 1) != 0;
            boolean bottom = (corner & 2) != 0;
            float x = b.x + (right ? b.w + 3 : -3);
            float y = b.y + (bottom ? b.h + 3 : -3);
            g.line(x, y, x + (right ? -length : length), y, 1.5f, color);
            g.line(x, y, x, y + (bottom ? -length : length), 1.5f, color);
        }
    }

    private static void snapGuides(OrbitGraphics g, Layout layout, Box target, int accent) {
        if (target == null) return;
        int color = ARGB.color(113, accent);
        g.round(target.x, 0, 1, layout.height, 0.5f, color);
        g.round(0, target.y, layout.width, 1, 0.5f, color);
        editOutline(g, target, accent, 0.55f, 1);
    }

    public record Bounds(float x, float y, float width, float height) {}

    public static Bounds bounds(Widget widget) {
        Box box = PANELS.get(widget).target;
        if (box == null || editingLayout == null || !isStudio(Minecraft.getInstance())) return null;
        float s = editingLayout.scale;
        return new Bounds(box.x * s, box.y * s, box.w * s, box.h * s);
    }

    public static HudModule.Position studioPosition(Widget widget) {
        HudModule hud = OrbitVisual.hud();
        Box box = PANELS.get(widget).target;
        if (!hud.usesDefaultPosition(widget) || box == null || editingLayout == null) return hud.position(widget);
        return new HudModule.Position(box.x / Math.max(1, editingLayout.width - box.w),
                box.y / Math.max(1, editingLayout.height - box.h));
    }

    public static boolean press(MouseButtonEvent event) {
        var client = Minecraft.getInstance();
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT || editingLayout == null
                || !(client.gui.screen() instanceof HudStudioScreen studio)) return false;
        float x = (float) (event.x() / editingLayout.scale);
        float y = (float) (event.y() / editingLayout.scale);
        for (int i = WIDGETS.length; i >= 0; i--) {
            Widget widget = i == WIDGETS.length ? studio.selected() : WIDGETS[i];
            if (widget == null) continue;
            Box box = PANELS.get(widget).target;
            if (box == null || !ClickGui.inside(x, y, box.x, box.y, box.w, box.h)) continue;
            studio.select(widget);
            drag = new Drag(widget, x - box.x, y - box.y);
            return true;
        }
        return false;
    }

    public static boolean drag(MouseButtonEvent event) {
        if (drag == null || editingLayout == null || !isStudio(Minecraft.getInstance())
                || event.button() != InputConstants.MOUSE_BUTTON_LEFT) return false;
        Box box = PANELS.get(drag.widget).target;
        if (box == null) return false;
        float travelX = editingLayout.width - box.w;
        float travelY = editingLayout.height - box.h;
        HudModule hud = OrbitVisual.hud();
        float x = snap((float) (event.x() / editingLayout.scale) - drag.grabX, travelX, hud);
        float y = snap((float) (event.y() / editingLayout.scale) - drag.grabY, travelY, hud);
        hud.move(drag.widget, x / Math.max(1, travelX), y / Math.max(1, travelY));
        return true;
    }

    private static float snap(float value, float limit, HudModule hud) {
        float end = Math.max(0, limit);
        if (hud.snapToGrid() && value < end) value = Math.round(value / hud.gridStep()) * hud.gridStep();
        return Mth.clamp(value, 0, end);
    }

    public static boolean release(MouseButtonEvent event) {
        if (drag == null || event.button() != InputConstants.MOUSE_BUTTON_LEFT) return false;
        finishEditing();
        return true;
    }

    public static void finishEditing() {
        if (drag == null) return;
        drag = null;
        OrbitVisual.hud().save();
    }

    public static void leaveStudio() {
        finishEditing();
        resetMotion();
    }

    private static void resetMotion() {
        TARGET_CARD.clear();
        sampledPlayer = null;
        sampledEffects = List.of();
        sampledBinds = List.of();
        lastFrame = 0;
        grid = 0;
        speed = 0;
        selectedSlot = -1;
        editingLayout = null;
        PANELS.values().forEach(Panel::reset);
        EFFECT_ROWS.entries.clear();
        BIND_ROWS.entries.clear();
        NOTICE_ROWS.entries.clear();
    }

    private record Layout(float scale, float width, float height) {
        static Layout of(float width, float height) {
            float scale = Math.min(width / 1920, height / 1080);
            return new Layout(scale, width / scale, height / scale);
        }
    }

    private record Box(float x, float y, float w, float h) {
        Box scaled(float factor) { return new Box(x, y, w * factor, h * factor); }
        Box confined(Layout layout) {
            return new Box(Mth.clamp(x, 0, Math.max(0, layout.width - w)), Mth.clamp(y, 0, Math.max(0, layout.height - h)), w, h);
        }
    }
    private record Drag(Widget widget, float grabX, float grabY) {}

    private static final class Panel {
        Box target, box;
        long opened;
        float alpha, factor = 1;

        void advance(Box next, long now, float seconds, int order) {
            if (target == null && next != null && alpha <= 0.001f) {
                opened = now;
                box = next;
            }
            target = next;
            if (next != null) {
                int delay = order * 19;
                alpha = Motion.approach(alpha, now - opened >= delay ? 1 : 0, seconds, 14);
                box = new Box(Motion.approach(box.x, next.x, seconds, 18), Motion.approach(box.y, next.y, seconds, 18),
                        next.w, Motion.approach(box.h, next.h, seconds, 19));
            } else {
                alpha = Motion.approach(alpha, 0, seconds, 17);
            }
        }

        void reset() {
            target = box = null;
            alpha = 0;
        }
    }

    private static final class Roll {
        String value, old;
        long changedAt;

        void update(int next, long now, long interval) {
            String text = Integer.toString(next);
            if (value == null) {
                value = old = text;
                changedAt = now - 210;
            } else if (!value.equals(text) && now - changedAt >= interval) {
                old = value;
                value = text;
                changedAt = now;
            }
        }
    }

    private static final class SlotPulse {
        Item item;
        int count;
        long changedAt;

        float update(ItemStack stack, long now) {
            if (item != stack.getItem() || count != stack.getCount()) {
                changedAt = item == null ? 0 : now;
                item = stack.getItem();
                count = stack.getCount();
            }
            float t = (now - changedAt) / 260f;
            return t < 1 ? Mth.sin(t * Mth.PI) * (1 - t * 0.45f) : 0;
        }
    }

    private static final class Rows<T> {
        final LinkedHashMap<Object, AnimatedRow<T>> entries = new LinkedHashMap<>();

        void update(List<T> values, Function<T, ?> key, float seconds) {
            entries.values().forEach(row -> row.present = false);
            for (int i = 0; i < values.size(); i++) {
                T value = values.get(i);
                AnimatedRow<T> row = entries.computeIfAbsent(key.apply(value), ignored -> new AnimatedRow<>());
                row.present = true;
                row.value = value;
                row.row = row.alpha == 0 ? i + 0.4f : Motion.approach(row.row, i, seconds, 19);
            }
            entries.values().removeIf(row -> {
                row.alpha = Motion.approach(row.alpha, row.present ? 1 : 0, seconds, 16);
                return !row.present && row.alpha < 0.01f;
            });
        }

        boolean empty() { return entries.isEmpty(); }
    }

    private static final class AnimatedRow<T> {
        T value;
        boolean present;
        float row, alpha;
    }

    private static final class Frame {
        final Minecraft client;
        final int accent, latency, online;
        final long now = System.nanoTime() / 1_000_000L;
        final ItemStack offhand;
        final LivingEntity target;
        final List<MobEffectInstance> effects;
        final List<VisualModule> binds;
        final List<Notice> notices;

        Frame(Minecraft client, HudModule hud) {
            this.client = client;
            accent = ARGB.color(255, hud.renderedAccent());
            var connection = client.getConnection();
            var playerInfo = connection == null ? null : connection.getPlayerInfo(client.player.getUUID());
            latency = playerInfo == null ? 0 : playerInfo.getLatency();
            online = connection == null ? 1 : connection.getOnlinePlayers().size();
            offhand = client.player.getOffhandItem();
            if (isStudio(client)) {
                target = TARGET_CARD.resolve(client.player, client.level, now);
            } else if (hud.enabled() && hud.shows(Widget.TARGET)) {
                target = TARGET_CARD.resolve(OrbitVisual.targetHud().hudTarget(client), client.level, now);
            } else {
                TARGET_CARD.clear();
                target = null;
            }
            if (sampledPlayer != client.player || sampledTick != client.player.tickCount || now - sampledAt >= 50) {
                sampledPlayer = client.player;
                sampledTick = client.player.tickCount;
                sampledAt = now;
                var activeEffects = client.player.getActiveEffects();
                sampledEffects = activeEffects.isEmpty() ? List.of() : activeEffects.stream().filter(MobEffectInstance::showIcon)
                        .sorted(Comparator.comparingInt(MobEffectInstance::getDuration).reversed().thenComparing(effect -> effect.getEffect().value().getDescriptionId()))
                        .limit(MAX_EFFECTS).toList();
                sampledBinds = OrbitVisual.modules().stream().filter(module -> module.key() != VisualModule.NO_KEY).toList();
            }
            effects = sampledEffects;
            binds = sampledBinds;
            notices = hud.notices(now);
        }
    }
}
