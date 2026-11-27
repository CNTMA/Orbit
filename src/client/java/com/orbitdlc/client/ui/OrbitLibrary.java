package com.orbitdlc.client.ui;

import brokke.cc.util.animation.Animation;
import brokke.cc.util.animation.Easing;
import brokke.cc.util.render.display.rounded.RoundedRectRenderState;
import com.orbitdlc.client.config.OrbitProfiles;
import com.orbitdlc.client.cosmetics.CosmeticPreview;
import com.orbitdlc.client.cosmetics.Cosmetics;
import com.orbitdlc.client.cosmetics.SwordCosmetics;
import com.orbitdlc.client.module.ModuleManager;
import com.orbitdlc.client.social.OrbitFriends;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

final class OrbitLibrary {
    private static final List<String> COSMETIC_CATEGORIES =
            List.of("Wings", "Pets", "Hats", "Masks", "Backpacks", SwordCosmetics.CATEGORY,
                    "Capes", "Outfits", "Tops", "Pants", "Shoes", "Arms", "Accessories");
    private static final int COSMETIC_CARD_TRAILER = 35;
    private static final int INPUT_TOP = 34;
    private static final int INPUT_HEIGHT = 20;
    private static final int THEME_FIELD_TOP = 139;
    private static final int THEME_FIELD_GAP = 32;
    enum Tab {
        VISUALS("Visuals"), UTILITIES("Utilities"), FRIENDS("Friends"), CONFIGS("Configs"), THEMES("Themes"),
        COSMETICS("Cosmetics");

        final String label;

        Tab(String label) { this.label = label; }

        com.orbitdlc.client.module.Category category() {
            return switch (this) {
                case VISUALS -> com.orbitdlc.client.module.Category.VISUALS;
                case UTILITIES -> com.orbitdlc.client.module.Category.UTILITIES;
                default -> null;
            };
        }
    }

    private final ClickGui host;
    private final List<AbstractWidget> controls = new ArrayList<>();
    private Font font;
    private final ModuleManager modules;
    private final Tab tab;
    private int page;
    private int left, top, panelWidth, panelHeight;
    private EditBox profileName;
    private EditBox accentColor, glassColor, surfaceColor, textColor, outlineColor;
    private List<EditBox> themeFields = List.of();
    private EditBox themeColor;
    private String themeColorLabel = "Accent";
    private String status = "";
    private List<String> files = List.of();
    private List<List<Cosmetics.Entry>> cosmetics = List.of();
    private final java.util.Map<String, Integer> cosmeticVariants = new java.util.HashMap<>();
    private String cosmeticCategory = COSMETIC_CATEGORIES.getFirst();
    private final java.util.Map<String, net.minecraft.world.item.ItemStack> swordPreviews = new java.util.HashMap<>();
    private final java.util.Map<String, Animation> cosmeticHover = new java.util.HashMap<>();
    private final Animation statusReveal = new Animation(1f);
    private int cosmeticRow;
    private int cosmeticColumns, cosmeticRows, cosmeticSize, cosmeticGridTop;

    OrbitLibrary(ClickGui host, ModuleManager modules, Tab tab) {
        this.host = host;
        this.modules = modules;
        this.tab = tab;
        if (hasList()) refreshFiles();
    }

    private boolean hasList() { return tab == Tab.CONFIGS || tab == Tab.FRIENDS; }

    private void refreshFiles() {
        try {
            files = tab == Tab.FRIENDS ? OrbitFriends.names() : OrbitProfiles.list(OrbitProfiles.PROFILES, ".json");
        } catch (IOException error) {
            status = errorMessage(error);
        }
    }

    void layout(Font font, int x, int y, int width, int height) {
        this.font = font;
        left = x;
        top = y;
        panelWidth = width;
        panelHeight = height;
        controls.clear();
        switch (tab) {
            case VISUALS, UTILITIES -> throw new IllegalStateException();
            case COSMETICS -> layoutCosmetics();
            case CONFIGS, FRIENDS -> {
                boolean friends = tab == Tab.FRIENDS;
                String hint = friends ? "Player name" : "Profile name";
                String previousName = profileName == null ? "" : profileName.getValue();
                profileName = new OrbitInput(font, left + 10, top + INPUT_TOP,
                        panelWidth - 99, INPUT_HEIGHT, hint);
                profileName.setMaxLength(friends ? 16 : 32);
                profileName.setValue(previousName);
                profileName.setHint(Component.literal(hint).setStyle(OrbitButton.CLICK_GUI_TYPE));
                addControl(profileName);
                if (!friends) button("Reset config", panelWidth - 94, 6, 84, this::confirmReset);
                button(friends ? "Add friend" : "New save", panelWidth - 84, 34, 74, () -> {
                    if (friends) {
                        perform(() -> {
                            OrbitFriends.add(profileName.getValue().strip());
                            profileName.setValue("");
                        }, "Friend added", true);
                    } else {
                        perform(() -> OrbitProfiles.save(OrbitProfiles.profile(profileName.getValue()), modules, false), "Profile created", true);
                    }
                });
            }
            case THEMES -> layoutThemes();
        }
        if (hasList()) addFileRows();
    }

    private void confirmReset() {
        var gui = Minecraft.getInstance().gui;
        gui.setScreen(new ConfirmScreen(confirmed -> {
            if (confirmed) {
                perform(() -> {
                    OrbitProfiles.resetSession(modules);
                    host.configReset();
                }, "Default config restored", false);
            }
            gui.setScreen(host);
        }, Component.literal("Reset current config?"),
                Component.literal("Restore module settings, theme and HUD positions to their defaults."),
                Component.literal("Reset config"), Component.literal("Cancel")) {
            @Override
            public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
                graphics.fill(0, 0, width, height, OrbitTheme.surface());
            }
        });
    }

    private void layoutThemes() {
        int column = (panelWidth - 153) / 2;
        int swatchWidth = (panelWidth - 20) / OrbitTheme.values().length;
        var themes = OrbitTheme.values();
        for (int i = 0; i < themes.length; i++) {
            var theme = themes[i];
            addControl(new OrbitButton(Component.literal(theme.label), left + 10 + i * swatchWidth,
                    top + 25, swatchWidth, 72, control -> OrbitTheme.select(theme)) {
                private final Animation hover = new Animation();
                private final Animation selection = new Animation(OrbitTheme.current() == theme ? 1f : 0f);

                @Override
                protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
                    hover.animate(isHoveredOrFocused() ? 1f : 0f, delta, 11f);
                    selection.animate(OrbitTheme.current() == theme ? 1f : 0f, delta, 10f);
                    int x = getX() + getWidth() / 2;
                    int y = getY() + 28;
                    int radius = 21 + Math.round(3 * hover.value());
                    int accent = theme == OrbitTheme.CUSTOM ? OrbitTheme.customAccent() : theme.accent;
                    int tint = theme == OrbitTheme.CUSTOM ? OrbitTheme.customTint() : theme.tint;
                    circle(graphics, x, y, radius + 6, withAlpha(accent, 18 + 26 * selection.value()));
                    circle(graphics, x, y, radius + 3, withAlpha(accent, 75 + 175 * selection.value()));
                    circle(graphics, x, y, radius + 2, 0xFF151419);
                    RoundedRectRenderState.submit(graphics, x - radius, y - radius, radius * 2, radius * 2, radius,
                            OrbitButton.blend(accent, 0xFFFFFFFF, 0.24f), tint);
                    circle(graphics, x - radius / 3, y - radius / 3, 5, 0x40FFFFFF);
                    circle(graphics, x - radius / 3 - 1, y - radius / 3 - 1, 2, 0x92FFFFFF);
                    graphics.centeredText(font, getMessage().copy().setStyle(OrbitButton.CLICK_GUI_TYPE),
                            x, getY() + 60, OrbitButton.blend(0xFFAAA6B1, 0xFFF9F4FF, selection.value()));
                }
            });
        }
        button(OrbitTheme.flowing() ? "Color flow: On" : "Color flow: Off", panelWidth - 112, 0, 102, () -> {
            OrbitTheme.toggleFlow();
            host.refreshTab();
        });
        int right = 136;
        int y = THEME_FIELD_TOP;
        accentColor = themeField(accentColor, "Accent", right, column, y, OrbitTheme.customAccent());
        glassColor = themeField(glassColor, "Tint", right + column + 7, column, y, OrbitTheme.customTint());
        y += THEME_FIELD_GAP;
        surfaceColor = themeField(surfaceColor, "Background", right, column, y, OrbitTheme.surface());
        textColor = themeField(textColor, "Text", right + column + 7, column, y, OrbitTheme.foreground());
        y += THEME_FIELD_GAP;
        outlineColor = themeField(outlineColor, "Outline", right, column, y, OrbitTheme.outline());
        themeFields = List.of(accentColor, glassColor, surfaceColor, textColor, outlineColor);
        button("Apply theme", right + column + 7, y, column, () ->
                perform(() -> OrbitTheme.custom(accentColor.getValue(), glassColor.getValue(), surfaceColor.getValue(),
                        textColor.getValue(), outlineColor.getValue()), "Applied", false));
        if (themeColor == null) themeColor = accentColor;
        addControl(new ThemeColorWheel(left + 19, top + 128, 94,
                () -> themeColor.getValue(), value -> themeColor.setValue(value)));
    }

    private EditBox themeField(EditBox previous, String label, int x, int width, int y, int color) {
        var field = new OrbitInput(font, left + x, top + y, width, 19, label) {
            @Override
            public void setFocused(boolean focused) {
                super.setFocused(focused);
                if (focused) {
                    themeColor = this;
                    themeColorLabel = label;
                }
            }
        };
        field.setMaxLength(7);
        field.setValue(previous == null ? OrbitTheme.hex(color) : previous.getValue());
        if (previous != null && previous == themeColor) themeColor = field;
        return addControl(field);
    }

    private static void circle(GuiGraphicsExtractor graphics, int x, int y, int radius, int color) {
        RoundedRectRenderState.submit(graphics, x - radius, y - radius, radius * 2, radius * 2, radius, color);
    }

    private static int withAlpha(int color, float alpha) {
        return (Math.round(alpha) << 24) | (color & 0xFFFFFF);
    }

    private void layoutCosmetics() {
        int x = 10, tabY = 4;
        for (String category : COSMETIC_CATEGORIES) {
            var label = Component.literal(category);
            int width = font.width(label.copy().setStyle(OrbitButton.CLICK_GUI_TYPE)) + 16;
            if (x + width > panelWidth - 10 && x > 10) {
                tabY += 22;
                x = 10;
            }
            addControl(new OrbitButton(label, left + x, top + tabY, width, 18,
                    button -> openCosmeticCategory(category), () -> cosmeticCategory.equals(category)));
            x += width + 4;
        }
        cosmeticGridTop = tabY + 29;
        var groups = new java.util.LinkedHashMap<String, List<Cosmetics.Entry>>();
        for (var entry : Cosmetics.catalog()) {
            if (entry.category().equals(cosmeticCategory)) {
                groups.computeIfAbsent(cosmeticFamily(entry), ignored -> new ArrayList<>()).add(entry);
            }
        }
        cosmetics = List.copyOf(groups.values());
        cosmeticColumns = Math.max(1, Math.min(5, (panelWidth - 20) / 91));
        int sizeByWidth = (panelWidth - 20 - (cosmeticColumns - 1) * 7) / cosmeticColumns;
        int available = panelHeight - cosmeticGridTop - 26;
        int preferredRows = available >= 150 ? 2 : 1;
        int sizeByHeight = available / preferredRows - COSMETIC_CARD_TRAILER;
        cosmeticSize = Math.min(Math.min(94, sizeByHeight), sizeByWidth);
        cosmeticRows = cosmeticSize >= 24 ? Math.max(0, available / (cosmeticSize + COSMETIC_CARD_TRAILER)) : 0;
        cosmeticRow = Math.clamp(cosmeticRow, 0, lastCosmeticRow());
        if (cosmeticRows == 0 || cosmetics.isEmpty()) return;
        for (int i = 0; i < visibleCosmetics(); i++) {
            var variants = cosmetics.get(cosmeticRow * cosmeticColumns + i);
            int variant = selectedVariant(variants);
            var entry = variants.get(variant);
            button(Cosmetics.equipped(entry) ? "Unequip" : "Equip", tileX(i), tileY(i) + cosmeticSize + 12,
                    cosmeticSize, () -> perform(() -> Cosmetics.toggle(entry), "", true));
            if (variants.size() > 1) {
                button((variant + 1) + "/" + variants.size(), tileX(i) + cosmeticSize - 30,
                        tileY(i) + cosmeticSize - 19, 29, () -> {
                            cosmeticVariants.put(cosmeticFamily(entry), (variant + 1) % variants.size());
                            host.refreshTab();
                        });
            }
        }
        button("<", 10, panelHeight - 24, 23, () -> scrollCosmetics(-1)).active = cosmeticRow > 0;
        button(">", panelWidth - 33, panelHeight - 24, 23, () -> scrollCosmetics(1)).active = cosmeticRow < lastCosmeticRow();
    }

    private static String cosmeticFamily(Cosmetics.Entry entry) {
        String name = entry.name().strip().toLowerCase(java.util.Locale.ROOT);
        if (entry.category().equals("Wings")) {
            name = switch (name) {
                case "angel", "крылья ангела" -> "angel";
                case "butterfly", "крылья бабочки" -> "butterfly";
                case "ghoul", "крылья гуля" -> "ghoul";
                case "fairy", "крылья феи" -> "fairy";
                case "dragon", "крылья дракона" -> "dragon";
                case "crystal", "кристальные крылья" -> "crystal";
                default -> name;
            };
        }
        return entry.category() + "/" + name;
    }

    private int selectedVariant(List<Cosmetics.Entry> variants) {
        var picked = cosmeticVariants.get(cosmeticFamily(variants.getFirst()));
        if (picked != null) return Math.clamp(picked, 0, variants.size() - 1);
        for (int i = 0; i < variants.size(); i++) {
            if (Cosmetics.equipped(variants.get(i))) return i;
        }
        return 0;
    }

    private void openCosmeticCategory(String category) {
        if (cosmeticCategory.equals(category)) return;
        cosmeticCategory = category;
        cosmeticRow = 0;
        status = "";
        host.animatePage();
        host.refreshTab();
    }

    private int tileX(int i) {
        int gridWidth = cosmeticColumns * (cosmeticSize + 7) - 7;
        return (panelWidth - gridWidth) / 2 + (i % cosmeticColumns) * (cosmeticSize + 7);
    }

    private int tileY(int i) { return cosmeticGridTop + (i / cosmeticColumns) * (cosmeticSize + COSMETIC_CARD_TRAILER); }

    private int lastCosmeticRow() {
        return Math.max(0, (cosmetics.size() + cosmeticColumns - 1) / cosmeticColumns - cosmeticRows);
    }

    private int visibleCosmetics() {
        return Math.min(cosmeticRows * cosmeticColumns, cosmetics.size() - cosmeticRow * cosmeticColumns);
    }

    private void scrollCosmetics(int delta) {
        int next = Math.clamp(cosmeticRow + delta, 0, lastCosmeticRow());
        if (next == cosmeticRow) return;
        cosmeticRow = next;
        host.animatePage();
        host.refreshTab();
    }

    boolean scroll(double x, double y, double amount) {
        if (tab != Tab.COSMETICS || cosmeticRows == 0 || amount == 0 || x < left || x >= left + panelWidth
                || y < top || y >= top + panelHeight) return false;
        scrollCosmetics(amount < 0 ? 1 : -1);
        return true;
    }

    private void renderCosmetics(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        if (cosmetics.isEmpty()) {
            draw(graphics, "No cosmetics found", 12, cosmeticGridTop, 0xFFF4F5FA, panelWidth - 24);
            return;
        }
        if (cosmeticRows == 0) return;
        for (int i = 0; i < visibleCosmetics(); i++) {
            var variants = cosmetics.get(cosmeticRow * cosmeticColumns + i);
            int variant = selectedVariant(variants);
            var entry = variants.get(variant);
            int x = tileX(i), y = tileY(i);
            boolean hovered = mouseX >= left + x && mouseX < left + x + cosmeticSize
                    && mouseY >= top + y && mouseY < top + y + cosmeticSize;
            var hover = cosmeticHover.computeIfAbsent(entry.id(), unused -> new Animation());
            hover.animate(hovered ? 1f : 0f, delta, 10f, Easing.CUBIC_OUT);
            RoundedRectRenderState.submit(
                    graphics, left + x, top + y, cosmeticSize, cosmeticSize, 7,
                    OrbitButton.blend(0xFF161616, 0xFF28252F, hover.value()));
            int padding = 5 - Math.round(3 * hover.value());
            if (SwordCosmetics.CATEGORY.equals(entry.category())) {
                drawSword(graphics, entry, left + x, top + y, cosmeticSize - padding * 2);
            } else {
                CosmeticPreview.draw(graphics, entry, left + x + padding, top + y + padding,
                        cosmeticSize - padding * 2, cosmeticSize - padding * 2);
            }
            draw(graphics, entry.name(), x + 1, y + cosmeticSize + 1, OrbitTheme.foreground(), cosmeticSize - 2);
            if (hovered) graphics.setTooltipForNextFrame(Component.literal(entry.name()), mouseX, mouseY);
        }
        int first = cosmeticRow * cosmeticColumns + 1;
        String counter = first + "–" + (first + visibleCosmetics() - 1) + " / " + cosmetics.size();
        graphics.centeredText(font, Component.literal(counter).setStyle(OrbitButton.CLICK_GUI_TYPE),
                left + panelWidth / 2, top + panelHeight - 17, OrbitTheme.foreground());
    }

    private void drawSword(GuiGraphicsExtractor graphics, Cosmetics.Entry entry, int x, int y, int size) {
        var stack = swordPreviews.computeIfAbsent(entry.id(), ignored -> SwordCosmetics.preview(entry));
        graphics.pose().pushMatrix();
        try {
            graphics.pose().translate(x + cosmeticSize / 2f, y + cosmeticSize / 2f).scale(size / 20f);
            graphics.fakeItem(stack, -8, -8);
        } finally {
            graphics.pose().popMatrix();
        }
    }

    private void addFileRows() {
        int capacity = Math.max(0, (panelHeight - 108) / 23);
        if (capacity == 0) return;
        int last = Math.max(0, (files.size() - 1) / capacity);
        page = Math.clamp(page, 0, last);
        for (int i = page * capacity; i < Math.min((page + 1) * capacity, files.size()); i++) {
            String file = files.get(i);
            int y = 59 + (i % capacity) * 23;
            if (tab == Tab.FRIENDS) {
                button("Remove", panelWidth - 70, y, 60,
                        () -> perform(() -> OrbitFriends.remove(file), "Friend removed", true));
                continue;
            }
            var path = OrbitProfiles.PROFILES.resolve(file);
            button("Load", panelWidth - 105, y, 44, () -> perform(() -> OrbitProfiles.load(path, modules), "Loaded " + file, false));
            button("Save", panelWidth - 57, y, 47, () -> perform(() -> OrbitProfiles.save(path, modules, true), "Saved " + file, false));
        }
        if (last > 0) {
            button("<", 10, panelHeight - 25, 24, () -> movePage(-1)).active = page > 0;
            button(">", 38, panelHeight - 25, 24, () -> movePage(1)).active = page < last;
        }
    }

    private void movePage(int direction) {
        page += direction;
        host.animatePage();
        host.refreshTab();
    }

    private <T extends AbstractWidget> T addControl(T widget) {
        controls.add(widget);
        return host.addTabControl(widget);
    }

    private OrbitButton button(String label, int x, int y, int width, Runnable action) {
        return addControl(new OrbitButton(Component.literal(label), left + x, top + y, width, 20,
                button -> action.run()));
    }

    private void perform(FileAction action, String success, boolean refresh) {
        statusReveal.set(0f);
        try {
            action.run();
            status = success;
            if (refresh && hasList()) refreshFiles();
        } catch (IOException | RuntimeException error) {
            status = errorMessage(error);
        }
        if (refresh) host.refreshTab();
    }

    private String errorMessage(Throwable error) {
        if (error instanceof java.nio.file.FileAlreadyExistsException) return "This file already exists";
        return error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage().lines().findFirst().orElse("Error");
    }

    @FunctionalInterface
    private interface FileAction { void run() throws IOException; }

    void render(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        if (tab == Tab.COSMETICS) renderCosmetics(graphics, mouseX, mouseY, delta);
        if (tab == Tab.THEMES) {
            int right = 136;
            int column = (panelWidth - 153) / 2;
            int text = 0xFFC5BECB;
            RoundedRectRenderState.submit(graphics, left + 9, top + 106, panelWidth - 18, 151, 11, 0xFF151419);
            draw(graphics, "Custom palette", right, 116, 0xFFF5EFF9, panelWidth - right - 10);
            for (int i = 0; i < themeFields.size(); i++) {
                var field = themeFields.get(i);
                int x = right + i % 2 * (column + 7);
                int y = THEME_FIELD_TOP + i / 2 * THEME_FIELD_GAP - 10;
                circle(graphics, left + x + 4, top + y + 4, 3, ThemeColorWheel.read(field.getValue(), text));
                draw(graphics, field.getMessage().getString(), x + 11, y, field == themeColor ? 0xFFF5EFF9 : text, column - 11);
            }
            graphics.centeredText(font, Component.literal(themeColorLabel).setStyle(OrbitButton.CLICK_GUI_TYPE),
                    left + 66, top + 234, text);
        }
        if (hasList()) {
            int capacity = Math.max(0, (panelHeight - 108) / 23);
            for (int i = page * capacity; i < Math.min((page + 1) * capacity, files.size()); i++) {
                draw(graphics, files.get(i), 12, 65 + (i % capacity) * 23, 0xFFF4F5FA,
                        panelWidth - (tab == Tab.FRIENDS ? 86 : 123));
            }
            if (files.isEmpty()) {
                draw(graphics, tab == Tab.FRIENDS ? "No friends added" : "No saved profiles",
                        12, 65, 0xFFF4F5FA, panelWidth - 24);
            }
        }
        statusReveal.animate(1f, delta, 7f, Easing.CUBIC_OUT);
        int accent = OrbitTheme.accent();
        int statusColor = (accent & 0xFFFFFF) | (Math.round(255 * statusReveal.value()) << 24);
        if (statusReveal.value() > 0.03f) {
            if (tab == Tab.COSMETICS) draw(graphics, status, 12, cosmeticGridTop - 10, statusColor, panelWidth - 24);
            else if (tab == Tab.THEMES) draw(graphics, status, 12, 12, statusColor, panelWidth - 24);
            else draw(graphics, status, 69, panelHeight - 19, statusColor, panelWidth - 79);
        }
        controls.forEach(widget -> widget.extractRenderState(graphics, mouseX, mouseY, delta));
    }

    private void draw(GuiGraphicsExtractor graphics, String value, int x, int y, int color, int maxWidth) {
        var text = Component.literal(value).setStyle(OrbitButton.CLICK_GUI_TYPE);
        var clipped = font.substrByWidth(text, Math.max(0, maxWidth));
        graphics.text(font, Component.literal(clipped.getString()).setStyle(OrbitButton.CLICK_GUI_TYPE),
                left + x, top + y, color, false);
    }
}
