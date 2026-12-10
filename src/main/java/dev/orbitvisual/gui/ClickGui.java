package dev.orbitvisual.gui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.orbitvisual.module.AmbienceModule;
import dev.orbitvisual.module.AnimationsModule;
import dev.orbitvisual.module.BeautifulModule;
import dev.orbitvisual.module.FTHelperModule;
import dev.orbitvisual.module.CheaterRadarModule;
import dev.orbitvisual.module.DiscordRpcModule;
import dev.orbitvisual.module.WorldLyricsModule;
import dev.orbitvisual.module.Cosmetics;
import dev.orbitvisual.module.HudModule;
import dev.orbitvisual.module.HoldMyItemsModule;
import dev.orbitvisual.module.JumCirclesModule;
import dev.orbitvisual.module.OptimizationModule;
import dev.orbitvisual.module.PvPTweaksModule;
import dev.orbitvisual.module.RainModule;
import dev.orbitvisual.module.ShaderHandsModule;
import dev.orbitvisual.module.ShaderSkyModule;
import dev.orbitvisual.module.SnowModule;
import dev.orbitvisual.module.TargetHudModule;
import dev.orbitvisual.module.HitboxesModule;
import dev.orbitvisual.module.NameTagsModule;
import dev.orbitvisual.module.ThemeModule;
import dev.orbitvisual.module.TrailsModule;
import dev.orbitvisual.module.CubesModule;
import dev.orbitvisual.module.KillEffectModule;
import dev.orbitvisual.module.TotemEffectModule;
import dev.orbitvisual.module.SwingAnimationsModule;
import dev.orbitvisual.module.ThemeModule.Preset;
import dev.orbitvisual.module.VisualModule;
import dev.orbitvisual.module.ViewmodelModule;
import dev.orbitvisual.module.WetWorldModule;
import dev.orbitvisual.module.WorldParticlesModule;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;

import java.util.Locale;
import java.util.List;

import static dev.orbitvisual.gui.AtlasFont.ICONS;
import static dev.orbitvisual.gui.AtlasFont.MEDIUM;
import static dev.orbitvisual.gui.AtlasFont.REGULAR;
import static dev.orbitvisual.module.VisualModule.NO_KEY;

public final class ClickGui extends Screen {
    private static final float PANEL_WIDTH = 902;
    private static final float PANEL_HEIGHT = 599;
    private static final float CARD_X = 213;
    private static final float CARD_Y = 77;
    private static final float CARD_WIDTH = 330;
    private static final float COLUMN_STEP = 335;
    private static final float CARD_HEIGHT = 41;
    private static final float ROW_STEP = 55;
    private static final float LIST_HEIGHT = 498;
    private static final float SCROLL_X = 888;
    private static final float SETTINGS_GAP = 12;
    private static final float SETTINGS_X = PANEL_WIDTH + SETTINGS_GAP;
    private static final float SETTINGS_Y = 0;
    private static final float SETTINGS_HEADER = 40;
    private static final float SETTINGS_CONTENT_Y = SETTINGS_Y + SETTINGS_HEADER;
    static final float SETTINGS_CONTENT_SPACE = PANEL_HEIGHT - SETTINGS_CONTENT_Y - 14;
    private static final long OPEN_TIME = 220_000_000L;
    private static final int TEXT = 0xfff5f6f7;
    private static final int LABEL = 0xe9f0f2f1;
    private static final int MUTED = 0xa6e4e9e9;
    private static final int CARD = 0x36060910;
    private static final int PILL = 0x55060a11;

    private final List<Card> cards;
    private final KeyMapping menu;
    private final Screen parent;
    private final MenuTextField search;
    private final ThemeModule theme;
    private final ThemeGallery themeGallery;
    private final CosmeticsGallery cosmeticsGallery;
    private Preset renderedTheme;
    private int accent, glass, previousAccent, previousGlass;
    private float themeProgress = 1;
    private final long openedAt = System.nanoTime();
    private long lastFrame = openedAt;
    private Category category = Category.VISUAL;
    private float activeTab = category.ordinal();
    private Card expanded;
    private Card details;
    private VisualModule binding;
    private float expansion;
    private float dock;
    private float listScroll, listTarget;
    private boolean draggingScroll;
    private float thumbGrab;

    public ClickGui(AmbienceModule ambience, AnimationsModule animations, RainModule rain, HudModule hud, ShaderHandsModule shaderHands,
                    ShaderSkyModule shaderSky, WetWorldModule wetWorld, SnowModule snow, TargetHudModule targetHud,
                    HitboxesModule hitboxes, NameTagsModule nameTags,
                    JumCirclesModule jumCircles, HoldMyItemsModule holdMyItems, WorldParticlesModule worldParticles,
                    TrailsModule trails, CubesModule cubes, KillEffectModule killEffect, SwingAnimationsModule swingAnimations,
                    TotemEffectModule totemEffect, ViewmodelModule viewmodel, BeautifulModule beautiful,
                    PvPTweaksModule pvpTweaks, FTHelperModule ftHelper, CheaterRadarModule cheaterRadar, OptimizationModule optimization,
                    DiscordRpcModule discordRpc, WorldLyricsModule worldLyrics, ThemeModule theme, Cosmetics cosmetics, KeyMapping menu, Screen parent) {
        super(Component.literal("Orbit ClickGUI"));
        this.parent = parent;
        this.menu = menu;
        this.theme = theme;
        themeGallery = new ThemeGallery(theme);
        cosmeticsGallery = new CosmeticsGallery(cosmetics);
        renderedTheme = theme.selected();
        accent = renderedTheme.accent;
        glass = renderedTheme.glass;
        cards = List.of(new Card(ambience, new AmbienceSettings(ambience, font)), new Card(rain, new RainSettings(rain, font)),
                new Card(hud, new HudSettings(hud, font)), new Card(shaderHands, new ShaderHandsSettings(shaderHands, font)),
                new Card(shaderSky, new ShaderSkySettings(shaderSky)), new Card(wetWorld, new WetWorldSettings(wetWorld)),
                new Card(snow, new SnowSettings(snow, font)), new Card(targetHud, new TargetHudSettings(targetHud)),
                new Card(jumCircles, new JumCirclesSettings(jumCircles, font)),
                new Card(holdMyItems, new HoldMyItemsSettings(holdMyItems)),
                new Card(worldParticles, new WorldParticlesSettings(worldParticles, font)),
                new Card(viewmodel, new SliderSettings(viewmodel)), new Card(beautiful, new SliderSettings(beautiful)),
                new Card(worldLyrics, new WorldLyricsSettings(worldLyrics)),
                new Card(trails, new TrailsSettings(trails)),
                new Card(cubes, new SliderSettings(cubes)),
                new Card(killEffect, new ModePicker<>("Эффект убийства", KillEffectModule.Mode.values(),
                        killEffect::mode, killEffect::setMode, m -> m.label, m -> m.color)),
                new Card(swingAnimations, new SwingAnimationsSettings(swingAnimations)),
                new Card(totemEffect, new ModePicker<>("Эффект тотема", TotemEffectModule.Mode.values(),
                        totemEffect::mode, totemEffect::setMode, m -> m.label, m -> m.color)),
                new Card(hitboxes, new SliderSettings(hitboxes)),
                new Card(nameTags, new SliderSettings(nameTags)),
                new Card(animations, new AnimationsSettings(animations)),
                new Card(pvpTweaks, new PvPTweaksSettings(pvpTweaks), Category.COMBAT),
                new Card(ftHelper, new SliderSettings(ftHelper), Category.COMBAT),
                new Card(cheaterRadar, new SliderSettings(cheaterRadar), Category.COMBAT),
                new Card(optimization, new OptimizationSettings(optimization), Category.OTHER),
                new Card(discordRpc, null, Category.OTHER));
        search = new MenuTextField(font, "Поиск модулей", 48);
        search.setResponder(query -> {
            resetScroll();
            if (expanded != null && !visible(expanded)) hideSettings();
            if (binding != null && binding != theme
                    && cards.stream().noneMatch(card -> card.module == binding && visible(card))) binding = null;
        });
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean isInputCaptured() {
        return search.isFocused() || binding != null || expanded != null && expanded.settings.capturesInput();
    }

    @Override
    public void added() {
        super.added();
        if (parent == null) FrozenClickGui.onOpen();
    }

    @Override
    public void onClose() {
        if (minecraft.gui.screen() != this) return;
        if (parent == null) {
            FrozenClickGui.onClose();
            super.onClose();
        } else {
            minecraft.gui.setScreen(parent);
        }
    }

    @Override
    public void removed() {
        ClickGuiCapture.discardFrame(this);
        blurSettings();
        for (Card card : cards) card.module.save();
        super.removed();
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {}

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        long now = System.nanoTime();
        float visibility = openness(now);
        var window = minecraft.getWindow();
        float seconds = Math.min(0.1f, (now - lastFrame) / 1_000_000_000f);
        lastFrame = now;
        activeTab = Motion.approach(activeTab, category.ordinal(), seconds, 19);
        expansion = Motion.approach(expansion, details == expanded && expanded != null ? 1 : 0, seconds, 24);
        if (expansion < 0.02f && details != expanded) {
            details = expanded;
            expansion = 0;
        }
        dock = Motion.approach(dock, expanded != null || details != null ? 1 : 0, seconds, 24);
        for (Card card : cards) if (card.settings != null) card.settings.advance(seconds);
        advanceTheme(seconds);

        Layout layout = layout(visibility);
        if (parent != null) OrbitTitleMenu.drawBackground(graphics, width, height);
        var backdrop = parent == null ? GlassBackdrop.prepare(window.getWidth(), window.getHeight())
                : OrbitTitleMenu.backdropTexture();
        OrbitGraphics panel = new OrbitGraphics(graphics, layout.x, layout.y, layout.scale, visibility, backdrop, accent, glass);
        float mx = layout.localX(mouseX);
        float my = layout.localY(mouseY);
        if (parent == null) ClickGuiCapture.beginFrame(this, graphics);
        try {
            panel.glass(0, 0, PANEL_WIDTH, PANEL_HEIGHT, true);
            drawSidebar(panel, mx, my);
            drawHeader(panel);
            if (category == Category.THEME) {
                themeGallery.draw(panel, mx, my, seconds);
            } else if (category == Category.COSMETICS) {
                cosmeticsGallery.draw(panel, mx, my, seconds);
            } else {
                drawModules(panel, mx, my, seconds);
                drawSettings(panel, mx, my);
            }
        } finally {
            if (parent == null) ClickGuiCapture.endFrame(graphics);
        }
    }

    private void advanceTheme(float seconds) {
        if (renderedTheme != theme.selected()) {
            renderedTheme = theme.selected();
            previousAccent = accent;
            previousGlass = glass;
            themeProgress = 0;
        }
        if (themeProgress >= 1) return;
        themeProgress = Math.min(1, themeProgress + seconds * 5);
        float progress = Motion.ease(themeProgress);
        accent = ARGB.srgbLerp(progress, previousAccent, renderedTheme.accent);
        glass = ARGB.srgbLerp(progress, previousGlass, renderedTheme.glass);
    }

    private void drawSidebar(OrbitGraphics g, float mx, float my) {
        g.icon(0, 74, 12, 40, g.accent(149));
        g.round(16, 77 + activeTab * 46, 158, 37, 11, g.accent(71));
        for (Category tab : Category.values()) {
            float y = 77 + tab.ordinal() * 46;
            float proximity = 1 - Math.min(1, Math.abs(activeTab - tab.ordinal()));
            if (tab != category && inside(mx, my, 16, y, 158, 37)) {
                g.round(16, y, 158, 37, 11, 0x1af4ffff);
            }
            int color = ARGB.srgbLerp(proximity, MUTED, g.accent());
            g.icon(tab.icon, 24, y + 8, 21, color);
            MEDIUM.draw(g, tab.title, 51, y + 18, 14, color);
        }

        if (category.listsModules()) {
            g.round(16, 477, 158, 33, 10, search.isFocused() ? g.surface(106) : 0x52090909);
            ICONS.centered(g, "G", 31, 493, 13, MUTED);
            if (search.getValue().isEmpty() && !search.isFocused()) {
                REGULAR.centered(g, "Ctrl + F", 94, 493, 17, 0x8bdae0dc);
            } else {
                search.draw(g, 47, 477, 105, 33, "");
                if (!search.getValue().isEmpty()) ICONS.centered(g, "$", 163, 493, 11, MUTED);
            }
        }

        if (minecraft.player != null) {
            var player = minecraft.player;
            g.face(player.getSkin().body().texturePath(), 35, 539, 42);
            MEDIUM.draw(g, MEDIUM.fit(player.getName().getString(), 14, 97), 87, 547, 14, TEXT);
            REGULAR.draw(g, "UUID: " + player.getUUID().toString().substring(0, 4), 87, 571, 12, MUTED);
        }
    }

    private void drawHeader(OrbitGraphics g) {
        if (binding == null && !category.listsModules()) return;
        String description = binding != null ? "Нажмите клавишу для " + binding.name()
                : search.getValue().isBlank() ? category.description : "Результаты поиска";
        float width = MEDIUM.width(description, 14) + 56;
        float x = 545 - width / 2;
        g.round(x, 12, width, 37, 12, g.surface(88));
        ICONS.centered(g, "B", x + 22, 30, 15, g.accent());
        MEDIUM.draw(g, description, x + 43, 30, 14, TEXT);
    }

    private void drawModules(OrbitGraphics g, float mx, float my, float seconds) {
        var visible = visibleCards();
        if (visible.isEmpty()) {
            REGULAR.centered(g, search.getValue().isBlank() ? "Здесь пока нет модулей" : "Ничего не найдено", 545, 318, 16, MUTED);
            return;
        }
        float limit = scrollLimit(visible.size());
        listTarget = Mth.clamp(listTarget, 0, limit);
        listScroll = Motion.approach(listScroll, listTarget, seconds, 16);
        OrbitGraphics list = g.clipped(CARD_X, CARD_Y, COLUMN_STEP + CARD_WIDTH, LIST_HEIGHT, 1);
        boolean overList = inList(mx, my);
        for (int i = 0; i < visible.size(); i++) {
            Card card = visible.get(i);
            float x = cardX(i);
            float y = cardY(i);
            if (y + CARD_HEIGHT <= CARD_Y || y >= CARD_Y + LIST_HEIGHT) continue;
            card.enabledAmount = Motion.approach(card.enabledAmount, card.module.enabled() ? 1 : 0, seconds, 19);
            card.hover = Motion.approach(card.hover, overList && inside(mx, my, x, y, CARD_WIDTH, CARD_HEIGHT) ? 1 : 0, seconds, 20);
            drawCard(list, card, x, y);
        }
        if (limit > 0) {
            float height = thumbHeight(limit);
            float top = CARD_Y + listScroll / limit * (LIST_HEIGHT - height);
            boolean hot = draggingScroll || inside(mx, my, SCROLL_X - 6, CARD_Y, 15, LIST_HEIGHT);
            g.round(SCROLL_X, CARD_Y, 4, LIST_HEIGHT, 2, 0x4c0c1620);
            g.roundGradient(SCROLL_X, top, 4, height, 2, g.accent(hot ? 215 : 155), g.accent(hot ? 167 : 113));
        }
    }

    private void drawSettings(OrbitGraphics g, float mx, float my) {
        if (details != null && visible(details) && expansion > 0) {
            float height = (SETTINGS_HEADER + details.settings.height()) * expansion;
            if (height <= 7) return;
            g.glass(SETTINGS_X, SETTINGS_Y, CARD_WIDTH, height, false);
            OrbitGraphics clipped = g.clipped(SETTINGS_X, SETTINGS_Y, CARD_WIDTH, height, Math.min(1, expansion * 2));
            MEDIUM.draw(clipped, details.module.name(), SETTINGS_X + 16, SETTINGS_Y + 19, 16, TEXT);
            ICONS.centered(clipped, "$", SETTINGS_X + 306, SETTINGS_Y + 19, 12, MUTED);
            clipped.round(SETTINGS_X + 13, SETTINGS_CONTENT_Y - 4, CARD_WIDTH - 26, 1, 0.5f, 0x2dcedeeb);
            details.settings.draw(clipped, SETTINGS_X, SETTINGS_CONTENT_Y, mx, my);
            ColorSetting color = details.settings.color();
            if (color != null) color.drawPopup(g, SETTINGS_X, SETTINGS_CONTENT_Y);
        }
    }

    private void drawCard(OrbitGraphics g, Card card, float x, float y) {
        int base = expanded == card ? g.accent(70) : CARD;
        g.round(x, y, CARD_WIDTH, CARD_HEIGHT, 12, ARGB.srgbLerp(card.hover, base, g.surface(113)));
        g.icon(card.category == Category.COMBAT ? Category.COMBAT.icon : 1, x + 13, y + 11, 20,
                ARGB.srgbLerp(card.enabledAmount, LABEL, g.accent()));
        REGULAR.draw(g, card.module.name(), x + 40, y + 20, 16, LABEL);
        if (card.settings != null) g.chevron(x + 200, y + 20, details == card ? expansion : 0, MUTED);
        boolean waiting = binding == card.module;
        String label = waiting ? "…" : keyName(card.module.key());
        g.round(x + 219, y + 9, 53, 23, 7, waiting ? g.accent(103) : PILL);
        REGULAR.centered(g, REGULAR.fit(label, 14, 48), x + 245.5f, y + 20, 14, waiting ? g.accent() : LABEL);
        g.toggle(x + 280, y + 12, card.enabledAmount);
    }

    private static float cardX(int index) { return CARD_X + index % 2 * COLUMN_STEP; }

    private float cardY(int index) { return CARD_Y + index / 2 * ROW_STEP - listScroll; }

    private static float scrollLimit(int count) {
        return Math.max(0, ((count + 1) / 2 - 1) * ROW_STEP + CARD_HEIGHT - LIST_HEIGHT);
    }

    private static float thumbHeight(float limit) {
        return Math.max(28, LIST_HEIGHT * LIST_HEIGHT / (LIST_HEIGHT + limit));
    }

    private static boolean inList(float x, float y) {
        return inside(x, y, CARD_X, CARD_Y, SCROLL_X + 9 - CARD_X, LIST_HEIGHT);
    }

    private void resetScroll() {
        draggingScroll = false;
        listScroll = listTarget = 0;
    }

    private void scrollToThumb(float y, float limit) {
        float travel = LIST_HEIGHT - thumbHeight(limit);
        listScroll = listTarget = travel <= 0 ? 0 : Mth.clamp((y - CARD_Y - thumbGrab) / travel, 0, 1) * limit;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        boolean left = event.button() == InputConstants.MOUSE_BUTTON_LEFT;
        boolean middle = event.button() == InputConstants.MOUSE_BUTTON_MIDDLE;
        boolean right = event.button() == InputConstants.MOUSE_BUTTON_RIGHT;
        if (!left && !middle && !right) return false;
        Layout layout = currentLayout();
        float x = layout.localX(event.x());
        float y = layout.localY(event.y());

        if (left && category.listsModules() && inside(x, y, 16, 477, 158, 33)) {
            binding = null;
            blurSettings();
            if (x >= 152 && !search.getValue().isEmpty()) search.setValue("");
            search.point(x - 47, 105, event.hasShiftDown());
            return true;
        }
        search.setFocused(false);
        binding = null;

        for (Category tab : Category.values()) {
            if (!inside(x, y, 16, 77 + tab.ordinal() * 46, 158, 37)) continue;
            if (left || (middle && tab == Category.THEME)) {
                category = tab;
                resetScroll();
                search.setValue("");
                hideSettings();
                if (middle) binding = theme;
                return true;
            }
        }

        if (category == Category.THEME) return left && themeGallery.click(x, y);
        if (category == Category.COSMETICS) return left && cosmeticsGallery.click(x, y);
        var visible = visibleCards();
        if (inList(x, y)) {
            float limit = scrollLimit(visible.size());
            if (left && limit > 0 && x >= SCROLL_X - 6) {
                blurSettings();
                float height = thumbHeight(limit);
                float thumbTop = CARD_Y + listScroll / limit * (LIST_HEIGHT - height);
                thumbGrab = y >= thumbTop && y < thumbTop + height ? y - thumbTop : height / 2;
                draggingScroll = true;
                scrollToThumb(y, limit);
                return true;
            }
            for (int i = 0; i < visible.size(); i++) {
                if (!inside(x, y, cardX(i), cardY(i), CARD_WIDTH, CARD_HEIGHT)) continue;
                Card card = visible.get(i);
                blurSettings();
                if (left) card.module.activate();
                else if (middle) binding = card.module;
                else expanded = card.settings == null || expanded == card ? null : card;
                return true;
            }
        }
        if (left && expanded != null && details == expanded && visible(expanded)) {
            if (inside(x, y, SETTINGS_X + 294, SETTINGS_Y + 7, 24, 24)) {
                hideSettings();
                return true;
            }
            float localX = x - SETTINGS_X;
            float localY = y - SETTINGS_CONTENT_Y;
            float shownHeight = (SETTINGS_HEADER + expanded.settings.height()) * expansion - SETTINGS_HEADER;
            ColorSetting color = expanded.settings.color();
            if ((color != null && color.containsPopup(localX, localY))
                    || inside(localX, localY, 0, 0, CARD_WIDTH, shownHeight)) {
                return expanded.settings.click(localX, localY, event.hasShiftDown());
            }
        }
        blurSettings();
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        Layout layout = currentLayout();
        float x = layout.localX(mouseX);
        float y = layout.localY(mouseY);
        if (category == Category.COSMETICS) {
            if (cosmeticsGallery.scroll(x, y, vertical)) return true;
        } else if (category.listsModules() && inList(x, y) && vertical != 0 && !draggingScroll) {
            float limit = scrollLimit(visibleCards().size());
            if (limit > 0) {
                listTarget = Mth.clamp((float)(listTarget - vertical * ROW_STEP), 0, limit);
                return true;
            }
        }
        return super.mouseScrolled(mouseX, mouseY, horizontal, vertical);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        Layout layout = currentLayout();
        if (draggingScroll && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            scrollToThumb(layout.localY(event.y()), scrollLimit(visibleCards().size()));
            return true;
        }
        return expanded != null && expanded.settings.drag(layout.localX(event.x()) - SETTINGS_X, layout.localY(event.y()) - SETTINGS_CONTENT_Y);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (draggingScroll && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            draggingScroll = false;
            return true;
        }
        return expanded != null && expanded.settings.release();
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (menu.matches(event)) {
            onClose();
            return true;
        }
        if (binding != null) {
            if (event.isEscape()) {
                binding = null;
            } else if (event.key() != NO_KEY) {
                int key = event.key();
                binding.bind(key == InputConstants.KEY_BACKSPACE || key == InputConstants.KEY_DELETE ? NO_KEY : key);
                binding = null;
            }
            return true;
        }
        if (category == Category.COSMETICS && (event.isLeft() || event.isRight())) {
            cosmeticsGallery.step(event.isLeft() ? -1 : 1);
            return true;
        }
        if (category.listsModules() && event.hasControlDownWithQuirk() && event.key() == InputConstants.KEY_F) {
            blurSettings();
            search.setFocused(true);
            search.moveCursorToEnd(false);
            return true;
        }
        if (search.isFocused()) {
            if (event.isEscape() || event.isConfirmation()) {
                search.setFocused(false);
                return true;
            }
            if (search.keyPressed(event)) return true;
        }
        if (category.listsModules() && !search.isFocused() && expanded == null
                && (event.key() == InputConstants.KEY_PAGEDOWN || event.key() == InputConstants.KEY_PAGEUP)) {
            float limit = scrollLimit(visibleCards().size());
            if (limit > 0) {
                float step = LIST_HEIGHT - ROW_STEP;
                listTarget = Mth.clamp(listTarget + (event.key() == InputConstants.KEY_PAGEDOWN ? step : -step), 0, limit);
                return true;
            }
        }
        return expanded != null && expanded.settings.keyPressed(event) || super.keyPressed(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        return search.isFocused() ? search.charTyped(event)
                : expanded != null && expanded.settings.charTyped(event);
    }

    private List<Card> visibleCards() {
        return cards.stream().filter(this::visible).toList();
    }

    private boolean visible(Card card) {
        return category == card.category
                && card.module.name().toLowerCase(Locale.ROOT).contains(search.getValue().strip().toLowerCase(Locale.ROOT));
    }

    private void blurSettings() {
        if (expanded != null) expanded.settings.blur();
    }

    private void hideSettings() {
        blurSettings();
        expanded = null;
    }

    private float openness(long now) {
        return Motion.ease((now - openedAt) / (float) OPEN_TIME);
    }

    private float baseScale() {
        return Math.min(width / 1920f, height / 1055f);
    }

    private Layout currentLayout() {
        return layout(openness(System.nanoTime()));
    }

    private Layout layout(float visibility) {
        float scale = baseScale() * Mth.lerp(visibility, 0.965f, 1);
        float compositionWidth = PANEL_WIDTH + dock * (SETTINGS_GAP + CARD_WIDTH);
        return new Layout((width - compositionWidth * scale) / 2, (height - PANEL_HEIGHT * scale) / 2 + (1 - visibility) * 9 * scale,
                scale);
    }

    private static String keyName(int key) {
        return key == NO_KEY ? "NONE" : InputConstants.Type.KEYBOARD.getOrCreate(key).getDisplayName().getString().toUpperCase(Locale.ROOT);
    }

    static boolean inside(float mx, float my, float x, float y, float width, float height) {
        return mx >= x && mx < x + width && my >= y && my < y + height;
    }

    private record Layout(float x, float y, float scale) {
        float localX(double raw) { return (float) ((raw - x) / scale); }
        float localY(double raw) { return (float) ((raw - y) / scale); }
    }

    private static final class Card {
        final VisualModule module;
        final ModuleSettings settings;
        final Category category;
        float hover;
        float enabledAmount;

        Card(VisualModule module, ModuleSettings settings) {
            this(module, settings, Category.VISUAL);
        }

        Card(VisualModule module, ModuleSettings settings, Category category) {
            this.module = module;
            this.settings = settings;
            this.category = category;
            enabledAmount = module.enabled() ? 1 : 0;
        }
    }

    private enum Category {
        COMBAT("Бой", "Боевые модули.", 8),
        VISUAL("Визуал", "Модули, изменяющие внешний вид и мир.", 1),
        PLAYER("Игрок", "Модули для внешнего вида игрока.", 2),
        OTHER("Другое", "Дополнительные модули.", 3),
        COSMETICS("Косметика", "Косметические модули.", 4),
        THEME("Theme", "", 4);

        final String title;
        final String description;
        final int icon;

        boolean listsModules() { return this != THEME && this != COSMETICS; }

        Category(String title, String description, int icon) {
            this.title = title;
            this.description = description;
            this.icon = icon;
        }
    }
}
