package com.orbitdlc.client.ui;

import brokke.cc.util.animation.Animation;
import brokke.cc.util.animation.Easing;
import brokke.cc.util.render.display.rounded.RoundedRectRenderState;
import com.mojang.blaze3d.platform.InputConstants;
import com.orbitdlc.client.cosmetics.CSKnives;
import com.orbitdlc.client.module.Category;
import com.orbitdlc.client.module.Module;
import com.orbitdlc.client.module.ModuleManager;
import com.orbitdlc.client.module.PlannedModule;
import com.orbitdlc.client.module.combat.*;
import com.orbitdlc.client.module.misc.Animations;
import com.orbitdlc.client.module.misc.AspectRatio;
import com.orbitdlc.client.module.misc.NoRender;
import com.orbitdlc.client.module.misc.Optimization;
import com.orbitdlc.client.module.movement.*;
import com.orbitdlc.client.module.player.*;
import com.orbitdlc.client.module.visual.*;
import com.orbitdlc.client.module.utility.UtilityModules;
import com.orbitdlc.client.module.utility.funtime.FTHelper;
import com.orbitdlc.client.module.utility.reallyworld.RWHelper;
import com.orbitdlc.client.module.world.Ambience;
import com.orbitdlc.client.module.world.BlockOverlay;
import com.orbitdlc.client.module.world.Clouds;
import com.orbitdlc.client.module.world.Nebula;
import com.orbitdlc.client.module.world.CustomFog;
import com.orbitdlc.client.module.world.RealisticSky;
import com.orbitdlc.client.module.world.Snow;
import com.orbitdlc.client.module.world.ShaderSky;
import com.orbitdlc.client.module.world.lyrics.WorldLyrics;
import com.orbitdlc.client.ui.hud.GuiHud;
import com.orbitdlc.client.ui.hud.HudDrag;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

public final class ClickGui extends Screen {
    private enum Column {
        COMBAT("Combat", "V"), MOVEMENT("Movement", "g"), PLAYER("Player", "L"),
        VISUALS("Visuals", "#"), WORLD("World", "E"), OTHER("Other", "%");

        final String label;
        final String icon;

        Column(String label, String icon) {
            this.label = label;
            this.icon = icon;
        }
    }

    private static final int ROW = 20;
    private static final int HEADER = 36;
    private static final int PADDING = 8;
    private static final int GAP = 6;
    // Figma's 1920 × 1080 frame is authored here at two pixels per layout unit.
    private static final int DESIGN_WIDTH = 960;
    private static final int DESIGN_HEIGHT = 540;
    private static final int WINDOW_WIDTH = 520;
    private static final int WINDOW_HEIGHT = 333;
    private static final List<OrbitLibrary.Tab> LIBRARY_TABS = List.of(
            OrbitLibrary.Tab.CONFIGS, OrbitLibrary.Tab.COSMETICS, OrbitLibrary.Tab.FRIENDS, OrbitLibrary.Tab.THEMES);
    private final ModuleManager modules;
    private final Screen parent;
    private final GuiHud hud;
    private final KeyMapping shortcut;
    private final Animation entrance = new Animation();
    private final Animation pageMotion = new Animation(1f);
    private final java.util.Map<String, NavigationMotion> navigationMotion = new java.util.HashMap<>();
    private final ColumnPanel[] columns = java.util.Arrays.stream(Column.values())
            .map(ColumnPanel::new).toArray(ColumnPanel[]::new);
    private final java.util.EnumMap<OrbitLibrary.Tab, OrbitLibrary> libraries =
            new java.util.EnumMap<>(OrbitLibrary.Tab.class);
    private Column category = Column.COMBAT;
    private OrbitLibrary.Tab library;
    private KeyMapping pendingBind;
    private EditBox search;
    private String query = "";
    private boolean closing;
    private boolean browserOpen, browserFocused;
    private int panelWidth, panelHeight, sidebarWidth, left, top, bodyX, bodyY, bodyWidth, bodyHeight;
    private int renderHeadingY, clientHeadingY;
    private float menuScale, menuOriginX, menuOriginY;

    private static final class ColumnPanel {
        final Column category;
        final List<AbstractWidget> controls = new ArrayList<>();
        final java.util.Set<Module> expanded = new java.util.HashSet<>();
        final java.util.Map<Module, Animation> expansions = new java.util.HashMap<>();
        final List<ModuleCard> cards = new ArrayList<>();
        final Animation scrollMotion = new Animation();
        final List<Integer> originalY = new ArrayList<>();
        int scroll, maxScroll;

        void resetScroll() {
            scroll = 0;
            scrollMotion.set(0f);
        }

        ColumnPanel(Column category) { this.category = category; }
    }

    private record NavigationMotion(Animation hover, Animation selected) {}

    private static final class ModuleCard {
        final ModuleRow header;
        final ModuleSettings settings;
        final int lane, baseY, fullHeight, first, end;
        int y, height;

        ModuleCard(ModuleRow header, ModuleSettings settings, int lane, int baseY, int fullHeight, int first, int end) {
            this.header = header;
            this.settings = settings;
            this.lane = lane;
            this.baseY = baseY;
            this.fullHeight = fullHeight;
            this.first = first;
            this.end = end;
        }
    }

    public ClickGui(ModuleManager modules, Screen parent, KeyMapping shortcut) {
        super(Component.literal("OrbitDLC"));
        this.modules = modules;
        this.parent = parent;
        this.hud = modules.modules().stream().filter(GuiHud.class::isInstance)
                .map(GuiHud.class::cast).findFirst().orElseThrow();
        this.shortcut = shortcut;
        for (var module : modules.modules()) {
            if (module.id().equals("hitboxes") || module.id().equals("mace_helper")) current().expanded.add(module);
        }
    }

    @Override protected void init() {
        menuScale = Math.max(0.01f, Math.min(width / (float) DESIGN_WIDTH, height / (float) DESIGN_HEIGHT));
        menuOriginX = (width - DESIGN_WIDTH * menuScale) / 2;
        menuOriginY = (height - DESIGN_HEIGHT * menuScale) / 2;
        panelWidth = WINDOW_WIDTH;
        panelHeight = WINDOW_HEIGHT;
        sidebarWidth = 108;
        left = (DESIGN_WIDTH - panelWidth) / 2;
        top = (DESIGN_HEIGHT - panelHeight + 1) / 2;
        bodyX = left + sidebarWidth + PADDING;
        bodyY = top + HEADER;
        bodyWidth = panelWidth - sidebarWidth - PADDING * 2;
        bodyHeight = panelHeight - HEADER - PADDING;
        refreshTab();
    }

    public void refreshTab() {
        clearWidgets();
        if (bodyWidth < 120 || bodyHeight < 97) return;
        int navHeight = 21;
        int y = top + 73;
        for (var panel : columns) {
            var entry = panel.category;
            if (entry == Column.OTHER) continue;
            if (entry == Column.VISUALS) {
                y += 6;
                renderHeadingY = y;
                y += 12;
            }
            addRenderableWidget(new NavigationButton(entry.label, entry.icon, y, navHeight,
                    () -> select(entry, null), () -> library == null && !browserOpen && category == entry));
            y += navHeight;
        }
        y += 7;
        clientHeadingY = y;
        y += 12;
        for (var tab : LIBRARY_TABS) {
            addRenderableWidget(new NavigationButton(tab.label, tabIcon(tab), y, navHeight,
                    () -> select(category, tab), () -> library == tab));
            y += navHeight;
        }
        addRenderableWidget(new NavigationButton("Browser", "G", y, navHeight,
                this::openBrowser, () -> browserOpen));
        y += navHeight;
        addRenderableWidget(new NavigationButton(Column.OTHER.label, Column.OTHER.icon, y, navHeight,
                () -> select(Column.OTHER, null), () -> library == null && !browserOpen && category == Column.OTHER));

        search = null;
        if (library != null) {
            libraries.get(library).layout(font, bodyX, bodyY, bodyWidth, bodyHeight);
        } else if (browserOpen) {
            BrowserView.INSTANCE.layout(font, bodyX, bodyY, bodyWidth, bodyHeight, widget -> addRenderableWidget(widget));
        } else {
            int w = Math.min(110, bodyWidth / 2);
            search = new OrbitInput(font, bodyX + bodyWidth - w, top + 9, w, 17, "Search…");
            search.setValue(query);
            search.setResponder(value -> {
                if (query.isBlank() != value.isBlank()) animatePage();
                query = value;
                var panel = current();
                panel.resetScroll();
                rebuildContent();
            });
            addRenderableWidget(search);
            layoutColumn(current());
        }
    }

    private ColumnPanel current() { return columns[category.ordinal()]; }

    private void select(Column next, OrbitLibrary.Tab tab) {
        if (!browserOpen && next == category && tab == library && query.isEmpty()) return;
        pendingBind = null;
        browserOpen = false;
        browserFocused = false;
        BrowserView.INSTANCE.setVisible(false);
        if (!query.isEmpty()) current().resetScroll();
        query = "";
        category = next;
        library = tab;
        if (tab != null) libraries.computeIfAbsent(tab, key -> new OrbitLibrary(this, modules, key));
        animatePage();
        refreshTab();
    }

    private void openBrowser() {
        if (browserOpen) return;
        pendingBind = null;
        query = "";
        library = null;
        browserOpen = true;
        browserFocused = false;
        BrowserView.INSTANCE.setVisible(true);
        animatePage();
        refreshTab();
    }

    void animatePage() { pageMotion.set(0f); }

    private void rebuildContent() {
        var panel = current();
        for (var widget : panel.controls) removeWidget(widget);
        layoutColumn(panel);
    }

    <T extends AbstractWidget> T addTabControl(T widget) { return addWidget(widget); }

    void configReset() {
        libraries.remove(OrbitLibrary.Tab.THEMES);
    }

    private void layoutColumn(ColumnPanel panel) {
        panel.controls.clear();
        panel.originalY.clear();
        panel.cards.clear();

        String filter = query.strip().toLowerCase(Locale.ROOT);
        var list = modules.modules().stream()
                .filter(module -> !(module instanceof PlannedModule) && (!filter.isEmpty() || columnFor(module) == panel.category))
                .filter(module -> name(module).toLowerCase(Locale.ROOT).contains(filter)
                        || module.id().replace('_', ' ').contains(filter))
                .sorted(Comparator.comparing(ClickGui::name, String.CASE_INSENSITIVE_ORDER)).toList();
        int count = bodyWidth >= 270 ? 2 : 1;
        int rowWidth = (bodyWidth - (count - 1) * GAP) / count;
        for (int i = 0; i < list.size(); i++) {
            var module = list.get(i);
            int lane = i % count;
            int x = bodyX + lane * (rowWidth + GAP);
            int y = bodyY;
            var editor = settingsFor(module);
            boolean expanded = editor != null && panel.expanded.contains(module);
            var expansion = panel.expansions.computeIfAbsent(module, ignored -> new Animation(expanded ? 1f : 0f));
            var header = new ModuleRow(module, panel, x, y, rowWidth, editor != null, expansion);
            int first = panel.controls.size();
            panel.controls.add(header);
            int bottom = y + ROW;
            if (editor != null && (expanded || expansion.value() > 0f)) {
                int firstSetting = panel.controls.size();
                editor.embed(x, bottom + 3, rowWidth, panel.controls::add);
                for (int j = firstSetting; j < panel.controls.size(); j++) {
                    var widget = panel.controls.get(j);
                    bottom = Math.max(bottom, widget.getY() + widget.getHeight());
                }
                bottom += 5;
            } else {
                editor = null;
            }
            panel.cards.add(new ModuleCard(header, editor, lane, y, bottom - y, first, panel.controls.size()));
        }
        registerScrollingControls(panel);
    }

    private void registerScrollingControls(ColumnPanel panel) {
        for (var widget : panel.controls) {
            panel.originalY.add(widget.getY());
            addWidget(widget);
        }
        positionScrollingControls(panel, 0f);
    }

    private void positionScrollingControls(ColumnPanel panel, float delta) {
        int[] lanes = {bodyY, bodyY};
        for (var card : panel.cards) {
            card.header.expansion.animate(panel.expanded.contains(card.header.module) ? 1f : 0f, delta, 8f, Easing.CUBIC_OUT);
            card.height = ROW + Math.round((card.fullHeight - ROW) * card.header.expansion.value());
            card.y = lanes[card.lane];
            lanes[card.lane] += card.height + GAP;
        }
        panel.maxScroll = Math.max(0, Math.max(lanes[0], lanes[1]) - GAP - bodyY - bodyHeight);
        panel.scroll = Math.min(panel.scroll, panel.maxScroll);
        panel.scrollMotion.animate(panel.scroll, delta, 6.5f, Easing.CUBIC_OUT);
        int offset = Math.round(Math.clamp(panel.scrollMotion.value(), 0f, panel.maxScroll));
        int viewportBottom = bodyY + bodyHeight - (int) Math.ceil(pageOffset());
        for (var card : panel.cards) {
            card.y -= offset;
            for (int i = card.first; i < card.end; i++) {
                var widget = panel.controls.get(i);
                widget.setY(card.y + panel.originalY.get(i) - card.baseY);
                int bottom = widget.getY() + widget.getHeight();
                widget.visible = widget.getY() >= bodyY && bottom <= Math.min(viewportBottom, card.y + card.height);
            }
        }
    }

    private static Column columnFor(Module module) {
        return switch (module.id()) {
            case "mace_swap", "mace_helper", "mace_smash", "kill_effect", "hitboxes", "target_esp", "target_hud_3d", "aura", "aim", "bot" -> Column.COMBAT;
            case "trail", "elytra_swap", "quick_rocket", "jump_circles", "jump_particles", "landing_particles", "particle_trails",
                 "steady_view", "stuck", "tool", "fly", "cam", "fall", "push" -> Column.MOVEMENT;
            case "skin", "nametags", "viewmodel", "swing_animations", "shader_hand", "chinahat", "click_pearl", "held_durability", "fish",
                 "totem", "filter", "lags", "load" -> Column.PLAYER;
            case "ambience", "shadersky", "realistic_sky", "nebula", "clouds", "snow", "block_overlay", "custom_fog", "world_lyrics", "no_clouds" -> Column.WORLD;
            case "theme", "gui", "no_render", "aspectratio" -> Column.OTHER;
            case "person" -> Column.VISUALS;
            default -> {
                try {
                    yield Column.valueOf(module.category().name());
                } catch (IllegalArgumentException unknown) {
                    yield Column.OTHER;
                }
            }
        };
    }

    private ModuleSettings settingsFor(Module module) {
        return switch (module) {
            case BlockOverlay overlay -> overlay.settings(this);
            case ShaderSky sky -> sky.settings(this);
            case RealisticSky sky -> sky.settings(this);
            case Nebula nebula -> nebula.settings(this);
            case NoPush push -> push.settings(this);
            case Aura aura -> aura.settings(this);
            case Aim aim -> aim.settings(this);
            case AirStuck stuck -> stuck.settings(this);
            case TriggerBot bot -> bot.settings(this);
            case Snow snow -> snow.settings(this);
            case AutoTool tool -> tool.settings(this);
            case Fly fly -> fly.settings(this);
            case Speed speed -> speed.settings(this);
            case AutoAuth auth -> auth.settings(this);
            case AntiAfk afk -> afk.settings(this);
            case Freecam cam -> cam.settings(this);
            case NoFall fall -> fall.settings(this);
            case ThirdPerson person -> person.settings(this);
            case AutoTotem totem -> totem.settings(this);
            case ChatFilter filter -> filter.settings(this);
            case FakeLags lags -> lags.settings(this);
            case FastLoad load -> load.settings(this);
            case AutoFish fish -> fish.settings(this);
            case Clouds clouds -> clouds.settings(this);
            case ShaderHand hand -> hand.settings(this);
            case Skin skin -> skin.settings(this);
            case ElytraSwap elytra -> elytra.settings(this);
            case MaceSwap swap -> swap.settings(this);
            case MaceHelper helper -> helper.settings(this);
            case UtilityModules.QuickUse use -> use.settings(this);
            case RWHelper helper -> helper.settings(this);
            case FTHelper helper -> helper.settings(this);
            case WorldLyrics lyrics -> lyrics.settings(this);
            case AspectRatio ratio -> ratio.settings(this);
            case Optimization optimization -> optimization.settings(this);
            case Animations animations -> animations.settings(this);
            case Trail trail -> trail.settings(this);
            case Bloom bloom -> bloom.settings(this);
            case MotionBlur motionBlur -> motionBlur.settings(this);
            case Beautiful beautiful -> beautiful.settings(this);
            case CustomFog fog -> fog.settings(this);
            case NoRender noRender -> noRender.settings(this);
            case Viewmodel viewmodel -> viewmodel.settings(this);
            case CSKnives knives -> knives.settings(this);
            case SwingAnimations swingAnimations -> swingAnimations.settings(this);
            case Ambience ambience -> ambience.settings(this);
            case GuiHud hud -> hud.settings(this);
            case KillEffect kill -> kill.settings(this);
            case MaceSmash smash -> smash.settings(this);
            case JumpCircles circles -> circles.settings(this);
            case WorldParticles particles -> particles.settings(this);
            case TargetEsp target -> target.settings(this);
            case TargetHud3D target -> target.settings(this);
            case Hitboxes hitboxes -> hitboxes.settings(this);
            default -> null;
        };
    }

    private final class NavigationButton extends OrbitButton {
        private final String icon;
        private final java.util.function.BooleanSupplier selected;
        private final NavigationMotion motion;

        NavigationButton(String label, String icon, int y, int height, Runnable action,
                         java.util.function.BooleanSupplier selected) {
            super(Component.literal(label), left + 7, y, sidebarWidth - 14, height - 2, button -> action.run());
            this.icon = icon;
            this.selected = selected;
            this.motion = navigationMotion.computeIfAbsent(label,
                    ignored -> new NavigationMotion(new Animation(), new Animation(selected.getAsBoolean() ? 1f : 0f)));
        }

        @Override protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
            motion.hover.animate(isHoveredOrFocused() ? 1f : 0f, delta, 13f, Easing.CUBIC_OUT);
            motion.selected.animate(selected.getAsBoolean() ? 1f : 0f, delta, 9f, Easing.CUBIC_OUT);
            float selection = motion.selected.value();
            int x = getX(), y = getY(), h = getHeight();
            float highlight = Math.max(selection, motion.hover.value() * 0.6f);
            if (highlight > 0f) RoundedRectRenderState.submit(graphics, x, y, getWidth(), h, 5,
                    OrbitButton.blend(0x001A1A1A, 0xFF1A1A1A, highlight));
            int shift = Math.round(selection * 2f);
            drawIcon(graphics, icon, x + 10 + shift, y + h / 2,
                    OrbitButton.blend(0xFF929292, OrbitTheme.accent(), selection));
            drawText(graphics, getMessage().getString(), x + 20 + shift, y + (h - 9) / 2, getWidth() - 25,
                    OrbitButton.blend(0xFFADADAD, OrbitTheme.foreground(), selection));
        }
    }

    private final class ModuleRow extends Button {
        private final Module module;
        private final ColumnPanel panel;
        private final boolean hasSettings;
        private final Animation expansion;
        private final String icon;
        private final Animation hover = new Animation();
        private final Animation enabled = new Animation();

        ModuleRow(Module module, ColumnPanel panel, int x, int y, int width, boolean hasSettings, Animation expansion) {
            super(x, y, width, ROW, Component.literal(name(module)), button -> {
                module.setEnabled(!module.isEnabled());
                hud.moduleToggled(module, name(module));
                GuiAudio.toggle(module.isEnabled());
            }, DEFAULT_NARRATION);
            this.module = module;
            enabled.set(module.isEnabled() ? 1f : 0f);
            this.panel = panel;
            this.hasSettings = hasSettings;
            this.expansion = expansion;
            this.icon = moduleIcon(module);
            setTooltip(net.minecraft.client.gui.components.Tooltip.create(ui(module.description())));
        }

        @Override public void playDownSound(net.minecraft.client.sounds.SoundManager sounds) {}

        @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
            int right = getX() + getWidth();
            boolean settingsClick = event.button() == InputConstants.MOUSE_BUTTON_RIGHT
                    || (event.button() == InputConstants.MOUSE_BUTTON_LEFT && event.x() >= right - 40 && event.x() < right - 23);
            if (hasSettings && settingsClick && isMouseOver(event.x(), event.y())) {
                if (!panel.expanded.remove(module)) panel.expanded.add(module);
                rebuildContent();
                return true;
            }
            return super.mouseClicked(event, doubleClick);
        }

        @Override protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
            hover.animate(isHoveredOrFocused() ? 1f : 0f, delta, 10f);
            enabled.animate(module.isEnabled() ? 1f : 0f, delta, 5f, Easing.CUBIC_OUT);
            float active = Math.clamp(enabled.value(), 0f, 1f);
            int base = OrbitButton.blend(0xFF141414, 0xFF161616, expansion.value());
            int bg = OrbitButton.blend(base, 0xFF252525, hover.value());
            int x = getX(), y = getY(), w = getWidth();
            RoundedRectRenderState.submit(graphics, x, y, w, ROW, 5, bg);
            drawIcon(graphics, icon, x + 11, y + ROW / 2,
                    OrbitButton.blend(0xFFB6B6B6, OrbitTheme.accent(), active));
            drawText(graphics, name(module), x + 20, y + 6, w - (hasSettings ? 61 : 44), OrbitTheme.foreground());
            if (hasSettings) {
                graphics.pose().pushMatrix();
                try {
                    graphics.pose().translate(x + w - 31, y + ROW / 2f);
                    graphics.pose().rotate((expansion.value() - 1f) * (float) Math.PI / 2f);
                    drawIcon(graphics, "c", 0, 0, 0xFFA49FAC);
                } finally {
                    graphics.pose().popMatrix();
                }
            }
            int switchX = x + w - 23;
            RoundedRectRenderState.submit(graphics, switchX, y + 6, 16, 8, 4,
                    OrbitButton.blend(0xFF343434, OrbitTheme.accent(), active));
            RoundedRectRenderState.submit(graphics, switchX + 2 + Math.round(active * 7), y + 7,
                    6, 6, 3, OrbitButton.blend(0xFF686868, 0xFF1A1721, active));
        }
    }

    private static final net.minecraft.network.chat.Style ICON_STYLE = net.minecraft.network.chat.Style.EMPTY
            .withFont(new net.minecraft.network.chat.FontDescription.Resource(com.orbitdlc.OrbitDLC.id("icons")));
    private static final net.minecraft.resources.Identifier LOGO = com.orbitdlc.OrbitDLC.id("black_hole.png");

    private static Component ui(String text) { return Component.literal(text).setStyle(OrbitButton.CLICK_GUI_TYPE); }
    private static Component styledIcon(String glyph) { return Component.literal(glyph).setStyle(ICON_STYLE); }

    private void drawIcon(GuiGraphicsExtractor graphics, String glyph, int x, int y, int color) {
        var icon = styledIcon(glyph);
        graphics.centeredText(font, icon, x, y - 4, color);
    }

    private static String tabIcon(OrbitLibrary.Tab tab) {
        return switch (tab) {
            case CONFIGS -> "v";
            case COSMETICS -> "?";
            case FRIENDS -> ":";
            case THEMES -> "J";
            case UTILITIES -> "%";
            case VISUALS -> "#";
        };
    }

    private static String moduleIcon(Module module) {
        return switch (module.id()) {
            case "hitboxes", "block_overlay", "shadercrystal" -> "h";
            case "target_esp", "target_hud_3d", "click_pearl" -> "H";
            case "mace_helper", "cs_knives" -> "V";
            case "mace_swap", "elytra_swap" -> "r";
            case "world_lyrics" -> "e";
            case "skin", "nametags" -> "L";
            case "shadersky", "realistic_sky", "nebula", "clouds", "snow", "no_clouds", "custom_fog", "ambience" -> "p";
            case "bloom", "fullbright", "no_lightning_flash" -> "?";
            case "theme" -> "J";
            case "optimization" -> "g";
            case "viewmodel", "aspectratio" -> "R";
            case "animations", "swing_animations", "motion_blur" -> "A";
            case "rw_helper", "ft_helper" -> "O";
            default -> columnFor(module).icon;
        };
    }

    private void drawText(GuiGraphicsExtractor graphics, String text, int x, int y, int limit, int color) {
        graphics.text(font, ui(font.substrByWidth(ui(text), Math.max(0, limit)).getString()), x, y, color, false);
    }

    private static String name(Module module) {
        return switch (module.id()) {
            case "gui" -> "HUD";
            case "shadersky" -> "ShaderSky";
            case "realistic_sky" -> "RealisticSky";
            case "shadercrystal" -> "ShaderCrystal";
            case "chinahat" -> "ChinaHat";
            case "aspectratio" -> "AspectRatio";
            case "block_overlay" -> "BlockOverlay";
            case "rw_helper" -> "RW Helper";
            case "ft_helper" -> "FT Helper";
            case "world_lyrics" -> "World Lyrics";
            case "cs_knives" -> "CSKnives";
            case "kill_effect" -> "KillEffect";
            case "mace_smash" -> "MaceSmash";
            case "target_hud_3d" -> "3D Target HUD";
            case "bad_trip" -> "BadTrip";
            case "swing_animations" -> "SwingAnimations";
            case "aura" -> "Aura";
            case "aim" -> "Aim";
            case "bot" -> "Trigger Bot";
            case "stuck" -> "Air Stuck";
            case "tool" -> "AutoTool";
            case "fly" -> "Fly";
            case "cam" -> "FreeCam";
            case "fall" -> "NoFall";
            case "fish" -> "Auto Fish";
            case "totem" -> "AutoTotem";
            case "filter" -> "ChatFilter";
            case "lags" -> "FakeLags";
            case "load" -> "FastLoad";
            case "person" -> "Third Person";
            case "push" -> "NoPush";
            default -> java.util.Arrays.stream(module.id().split("_"))
                    .map(word -> switch (word) {
                        case "esp", "gui", "hud", "fps", "fov" -> word.toUpperCase(Locale.ROOT);
                        default -> Character.toUpperCase(word.charAt(0)) + word.substring(1);
                    }).collect(java.util.stream.Collectors.joining(" "));
        };
    }

    @Override public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        entrance.animate(closing ? 0f : 1f, delta, closing ? 9f : 6.5f, Easing.CUBIC_OUT);
        pageMotion.animate(1f, delta, 8f, Easing.CUBIC_OUT);
        if (parent instanceof MainMenu) {
            graphics.blit(MainMenu.BACKGROUND, 0, 0, width, height, 0f, 1f, 0f, 1f);
        }
        graphics.fill(0, 0, width, height, Math.round(128 * entrance.value()) << 24);
        graphics.nextStratum();
        graphics.pose().pushMatrix();
        graphics.pose().translate(screenOriginX(), screenOriginY());
        graphics.pose().scale(effectiveScale());
        try {
            int mx = (int) Math.floor(menuX(mouseX));
            int my = (int) Math.floor(menuY(mouseY));
            if (bodyWidth >= 120 && bodyHeight >= 97) {
                drawShell(graphics);
                graphics.enableScissor(bodyX, bodyY, bodyX + bodyWidth, bodyY + bodyHeight);
                graphics.pose().pushMatrix();
                try {
                    graphics.pose().translate(0, pageOffset());
                    int bodyMouseY = (int) Math.floor(contentMouseY(mx, my));
                    if (browserOpen) {
                        BrowserView.INSTANCE.render(graphics, mx, bodyMouseY);
                    } else if (library == null) {
                        drawColumn(graphics, current(), mx, bodyMouseY, delta);
                    } else {
                        libraries.get(library).render(graphics, mx, bodyMouseY, delta);
                    }
                } finally {
                    graphics.pose().popMatrix();
                    graphics.disableScissor();
                }
            }
            super.extractRenderState(graphics, mx, my, delta);
            if (search != null && query.isEmpty()) drawSearchIcon(graphics);
        } finally {
            graphics.pose().popMatrix();
        }
    }

    private float effectiveScale() { return menuScale * (0.965f + 0.035f * entrance.value()); }
    private float screenOriginX() { return menuOriginX + (menuScale - effectiveScale()) * DESIGN_WIDTH / 2; }
    private float screenOriginY() {
        return menuOriginY + (menuScale - effectiveScale()) * DESIGN_HEIGHT / 2 - 7f * menuScale * (1f - entrance.value());
    }
    private float pageOffset() { return 10f * (1f - pageMotion.value()); }
    private double menuX(double x) { return (x - screenOriginX()) / effectiveScale(); }
    private double menuY(double y) { return (y - screenOriginY()) / effectiveScale(); }

    private double contentMouseY(double x, double y) {
        return x >= bodyX && x < bodyX + bodyWidth && y >= bodyY && y < bodyY + bodyHeight
                ? y - pageOffset() : y;
    }

    private MouseButtonEvent menuEvent(MouseButtonEvent event) {
        double x = menuX(event.x());
        return new MouseButtonEvent(x, contentMouseY(x, menuY(event.y())), event.buttonInfo());
    }

    private void drawSearchIcon(GuiGraphicsExtractor graphics) {
        int x = bodyX + bodyWidth - 13;
        int y = top + 14;
        RoundedRectRenderState.submit(graphics, x, y, 5, 5, 2, 0xFF828282);
        RoundedRectRenderState.submit(graphics, x + 1, y + 1, 3, 3, 1, 0xFF191919);
        graphics.fill(x + 4, y + 4, x + 6, y + 5, 0xFF828282);
        graphics.fill(x + 5, y + 5, x + 6, y + 6, 0xFF828282);
    }

    private void drawShell(GuiGraphicsExtractor graphics) {
        RoundedRectRenderState.submit(graphics, left + 1, top + 5, panelWidth - 2, panelHeight, 12, 0x66000000);
        RoundedRectRenderState.submit(graphics, left, top, panelWidth, panelHeight, 12, 0xF00C0C0C);
        int logoCenter = left + sidebarWidth / 2;
        graphics.blit(LOGO, logoCenter - 12, top + 14, logoCenter + 12, top + 38, 0f, 1f, 0f, 1f);
        var heading = OrbitButton.CLICK_GUI_TYPE.withBold(true);
        var wordmark = Component.literal("OrbitDLC").setStyle(heading);
        graphics.centeredText(font, wordmark, logoCenter, top + 42, OrbitTheme.foreground());
        drawText(graphics, "Main", left + 8, top + 61, sidebarWidth - 16, 0xFF878787);
        drawText(graphics, "Render", left + 8, renderHeadingY, sidebarWidth - 16, 0xFF878787);
        drawText(graphics, "Client", left + 8, clientHeadingY, sidebarWidth - 16, 0xFF878787);

        String page = browserOpen ? "Browser" : library != null ? library.label : query.isBlank() ? category.label : "Search results";
        var title = Component.literal(page).setStyle(heading);
        int titleX = bodyX + 14;
        int titleWidth = (search == null ? bodyX + bodyWidth : search.getX()) - titleX - 4;
        var clipped = font.substrByWidth(title, Math.max(0, titleWidth));
        drawIcon(graphics, browserOpen ? "G" : library != null ? tabIcon(library) : query.isBlank() ? category.icon : "G",
                bodyX + 5, top + 16, OrbitTheme.accent());
        graphics.text(font, Component.literal(clipped.getString()).setStyle(heading),
                titleX, top + 10, OrbitTheme.foreground(), false);
        if (library == null && !browserOpen && query.isBlank()) {
            String subtitle = switch (category) {
                case COMBAT -> "Attack and defense modules";
                case MOVEMENT -> "Movement and traversal";
                case PLAYER -> "Player and hand appearance";
                case VISUALS -> "Rendering and visual effects";
                case WORLD -> "World rendering and ambience";
                case OTHER -> "Utilities and interface";
            };
            drawText(graphics, subtitle, titleX, top + 20, titleWidth, 0xFF858585);
        }
    }

    private void drawColumn(GuiGraphicsExtractor graphics, ColumnPanel panel, int mx, int my, float delta) {
        if (panel.controls.isEmpty()) {
            drawText(graphics, "No modules found", bodyX + 8, bodyY + 10, bodyWidth - 16, OrbitTheme.foreground());
        }
        int clipTop = bodyY;
        int clipBottom = bodyY + bodyHeight - (int) Math.ceil(pageOffset());
        positionScrollingControls(panel, delta);
        for (var card : panel.cards) {
            int bottom = card.y + card.height;
            if (card.y >= clipBottom || bottom <= clipTop) continue;
            int x = card.header.getX();
            int w = card.header.getWidth();
            if (card.height > ROW) {
                RoundedRectRenderState.submit(graphics, x, card.y, w, card.height, 6, 0xFF121212);
            }
            drawWidget(graphics, card.header, mx, my, delta);
            if (card.settings == null || card.height <= ROW) continue;
            graphics.enableScissor(x, card.y + ROW, x + w, bottom);
            try {
                graphics.fill(x + 5, card.y + ROW, x + w - 5, card.y + ROW + 1, 0xFF232323);
                card.settings.drawSummary(graphics, card.baseY - card.y);
                for (int i = card.first + 1; i < card.end; i++) {
                    var widget = panel.controls.get(i);
                    if (widget.getY() < Math.min(bottom, clipBottom) && widget.getY() + widget.getHeight() > clipTop) {
                        drawWidget(graphics, widget, mx, my, delta);
                    }
                }
            } finally {
                graphics.disableScissor();
            }
        }
    }

    private void drawWidget(GuiGraphicsExtractor graphics, AbstractWidget widget, int mx, int my, float delta) {
        boolean interactive = widget.visible;
        widget.visible = true;
        try {
            widget.extractRenderState(graphics, interactive ? mx : -1, interactive ? my : -1, delta);
        } finally {
            widget.visible = interactive;
        }
    }

    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        x = menuX(x);
        y = contentMouseY(x, menuY(y));
        if (browserOpen && BrowserView.INSTANCE.scroll(x, y, vertical)) return true;
        if (library != null && libraries.get(library).scroll(x, y, vertical)) return true;
        if (library == null && !browserOpen && x >= bodyX && x < bodyX + bodyWidth && y >= bodyY && y < bodyY + bodyHeight && vertical != 0) {
            var panel = current();
            int step = (int) Math.round(Math.clamp(vertical, -6, 6) * (ROW + GAP));
            panel.scroll = Math.clamp(panel.scroll - step, 0, panel.maxScroll);
            return true;
        }
        return super.mouseScrolled(x, y, horizontal, vertical);
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (pendingBind != null) {
            assignBind(InputConstants.Type.MOUSE.getOrCreate(event.button()));
            return true;
        }
        if (closing) return false;
        if (browserOpen) {
            double bx = menuX(event.x()), by = menuY(event.y());
            if (BrowserView.INSTANCE.contains(bx, by)) {
                browserFocused = true;
                BrowserView.INSTANCE.blurAddress();
                return BrowserView.INSTANCE.button(true, bx, by, event.button());
            }
            if (BrowserView.INSTANCE.addressHit(bx, by)) {
                browserFocused = false;
                BrowserView.INSTANCE.focusAddress();
                return true;
            }
            browserFocused = false;
            BrowserView.INSTANCE.blurAddress();
        }
        if (super.mouseClicked(menuEvent(event), doubleClick)) return true;
        return library == null && !browserOpen && event.button() == InputConstants.MOUSE_BUTTON_LEFT
                && HudDrag.startDrag(hud, event.x(), event.y());
    }

    @Override public boolean mouseReleased(MouseButtonEvent event) {
        if (browserOpen && browserFocused
                && BrowserView.INSTANCE.button(false, menuX(event.x()), menuY(event.y()), event.button())) return true;
        return (event.button() == InputConstants.MOUSE_BUTTON_LEFT && HudDrag.finishDrag()) || super.mouseReleased(menuEvent(event));
    }

    @Override public void mouseMoved(double x, double y) {
        if (browserOpen) BrowserView.INSTANCE.move(menuX(x), menuY(y), false);
        super.mouseMoved(x, y);
    }

    @Override public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (browserOpen && browserFocused) {
            BrowserView.INSTANCE.move(menuX(event.x()), menuY(event.y()), true);
            return true;
        }
        float scale = effectiveScale();
        return super.mouseDragged(menuEvent(event), dx / scale, dy / scale);
    }

    @Override public boolean keyPressed(KeyEvent event) {
        if (pendingBind != null) {
            if (event.key() == InputConstants.KEY_ESCAPE || shortcut.matches(event)) {
                pendingBind = null;
                refreshTab();
            } else assignBind(event.key() == InputConstants.KEY_BACKSPACE ? InputConstants.UNKNOWN : InputConstants.getKey(event));
            return true;
        }
        if (browserOpen) {
            if (shortcut.matches(event)) {
                onClose();
                return true;
            }
            if (BrowserView.INSTANCE.addressFocused()) {
                if (event.key() == 257 || event.key() == 335) {
                    BrowserView.INSTANCE.submitAddress();
                    browserFocused = true;
                } else if (event.key() == InputConstants.KEY_ESCAPE) {
                    BrowserView.INSTANCE.blurAddress();
                } else BrowserView.INSTANCE.addressKey(event);
                return true;
            }
            if (browserFocused) {
                if (event.key() == InputConstants.KEY_ESCAPE) {
                    browserFocused = false;
                    return true;
                }
                BrowserView.INSTANCE.key(event.key(), event.hasControlDown());
                return true;
            }
        }
        if (event.hasControlDown() && event.key() == InputConstants.KEY_F) {
            if (library != null) select(category, null);
            if (search != null) setInitialFocus(search);
            return true;
        }
        if (shortcut.matches(event)) {
            onClose();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override public boolean charTyped(CharacterEvent event) {
        if (browserOpen && BrowserView.INSTANCE.addressFocused()) {
            return BrowserView.INSTANCE.addressChar(event);
        }
        if (browserOpen && browserFocused) {
            return BrowserView.INSTANCE.typed(new String(Character.toChars(event.codepoint())));
        }
        return super.charTyped(event);
    }

    void captureBind(KeyMapping mapping) { pendingBind = mapping; }

    private void assignBind(InputConstants.Key key) {
        pendingBind.setKey(key);
        KeyMapping.resetMapping();
        minecraft.options.save();
        pendingBind = null;
        refreshTab();
    }

    @Override public void onClose() {
        if (!closing) {
            closing = true;
            BrowserView.INSTANCE.setVisible(false);
            HudDrag.finishDrag();
            GuiAudio.close();
        }
    }

    @Override public void tick() {
        if (closing && entrance.isDone() && entrance.value() == 0f) minecraft.gui.setScreen(parent);
    }

    @Override public boolean isPauseScreen() { return false; }
}
