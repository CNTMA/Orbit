package com.orbitdlc.client.ui.account;

import brokke.cc.util.animation.Animation;
import brokke.cc.util.animation.Easing;
import brokke.cc.util.render.display.rounded.RoundedRectRenderState;
import com.mojang.blaze3d.platform.InputConstants;
import com.orbitdlc.OrbitDLC;
import com.orbitdlc.client.ui.MainMenu;
import com.orbitdlc.client.ui.OrbitButton;
import net.minecraft.client.User;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.LanguageSelectScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class AccountSwitcher extends Screen {
    private static final Style ICONS = Style.EMPTY.withFont(
            new FontDescription.Resource(OrbitDLC.id("icons")));
    private static final int WIDTH = 190;
    private static final int LIST_TOP = 82;
    private static final int ROW = 31;
    private static final int VISIBLE_ROWS = 4;
    private static final int ACCENT = 0xFFDAD2FB;
    private static final int TEXT = 0xFFF3EFF9;
    private static final int MUTED = 0xFFB2AABF;
    private static final int SURFACE = 0xB516151A;

    private final MainMenu parent;
    private final Animation entrance = new Animation();
    private final List<MenuButton> rows = new ArrayList<>();
    private List<String> saved;
    private List<User> results = List.of();
    private User selected;
    private EditBox name;
    private EditBox search;
    private MenuButton continueButton;
    private boolean searching;
    private boolean savedReadable = true;
    private String status = "";
    private int scroll;
    private float scale;
    private int left;
    private int top;

    public AccountSwitcher(MainMenu parent) {
        super(Component.literal("Accounts"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        if (saved == null) {
            try {
                saved = LocalAccounts.saved();
            } catch (IOException error) {
                saved = new ArrayList<>();
                var active = LocalAccounts.active();
                if (active != null) saved.add(active.getName());
                savedReadable = false;
                status = "Could not read saved profiles";
            }
            selected = minecraft.getUser();
        }
        scale = Math.max(.01f, Math.min(width / 960f, height / 540f));
        left = px(60);
        top = Math.round(height / 2f - px(236) / 2f);
        entrance.set(0f);
        rows.clear();

        button("Back", "←", 0, 2, 17, 17, false, this::onClose);
        name = field(name, "Enter nickname", 7, 35, WIDTH - 34, 22);
        name.setResponder(value -> status = "");
        button("Add profile", "+", WIDTH - 22, 35, 22, 22, true, this::addProfile);
        search = field(search, "Search profiles", 5, 63, WIDTH - 26, 16);
        search.visible = searching;
        search.setResponder(value -> {
            scroll = 0;
            filterProfiles();
        });
        button("Search profiles", "⌕", WIDTH - 16, 63, 16, 16, false, this::toggleSearch);
        continueButton = button("Continue", null, 0, 214, WIDTH, 22, true, this::apply);

        int footer = height - px(67) - top;
        footerButton("ClickGUI", "#", 0, footer, () -> parent.openClickGui(this));
        footerButton("Language", "y", 21, footer,
                () -> minecraft.gui.setScreen(new LanguageSelectScreen(this, minecraft.options, minecraft.getLanguageManager())));

        filterProfiles();
    }

    private int px(int value) {
        return Math.round(value * scale);
    }

    private EditBox field(EditBox previous, String label, int x, int y, int w, int h) {
        var field = new ProfileField(label, left + px(x), top + px(y), Math.max(1, px(w)), Math.max(1, px(h)));
        field.setBordered(false);
        field.setMaxLength(16);
        field.setTextShadow(false);
        field.setHint(Component.literal(label).setStyle(OrbitButton.CLICK_GUI_TYPE.withColor(MUTED & 0xFFFFFF)));
        field.addFormatter((value, offset) -> Component.literal(value).setStyle(OrbitButton.CLICK_GUI_TYPE).getVisualOrderText());
        if (previous != null) field.setValue(previous.getValue());
        return addRenderableWidget(field);
    }

    private MenuButton button(String label, String icon, int x, int y, int w, int h, boolean accent, Runnable action) {
        var button = addRenderableWidget(new MenuButton(label, icon, x, px(y), w, h, accent, action));
        if (icon != null) button.setTooltip(Tooltip.create(Component.literal(label)));
        return button;
    }

    private void footerButton(String label, String icon, int x, int y, Runnable action) {
        var button = addRenderableWidget(new MenuButton(label, icon, x, y, 16, 16, false, action));
        button.setTooltip(Tooltip.create(Component.literal(label)));
    }

    private void toggleSearch() {
        searching = !searching;
        search.visible = searching;
        if (searching) setInitialFocus(search);
        else {
            search.setValue("");
            setFocused(null);
        }
    }

    private void filterProfiles() {
        String query = search.getValue().strip().toLowerCase(Locale.ROOT);
        var profiles = new ArrayList<User>();
        profiles.add(LocalAccounts.launcher());
        saved.stream().map(LocalAccounts::create).forEach(profiles::add);
        results = profiles.stream().filter(user -> user.getName().toLowerCase(Locale.ROOT).contains(query)).toList();
        scroll = Math.clamp(scroll, 0, Math.max(0, results.size() - VISIBLE_ROWS));
        updateRows();
    }

    private void updateRows() {
        for (var row : rows) removeWidget(row);
        rows.clear();
        int end = Math.min(scroll + VISIBLE_ROWS, results.size());
        for (int index = scroll; index < end; index++) {
            var profile = results.get(index);
            boolean removable = !isLauncher(profile) && !sameProfile(profile, minecraft.getUser());
            int y = LIST_TOP + (index - scroll) * ROW;
            var row = button(profile.getName(), null, 0, y, removable ? WIDTH - 24 : WIDTH, 27, false, () -> choose(profile));
            row.profile = profile;
            rows.add(row);
            if (removable) rows.add(button("Remove " + profile.getName(), "−", WIDTH - 24, y, 24, 27, false,
                    () -> removeProfile(profile)));
        }
        continueButton.setMessage(Component.literal("Continue as " + selected.getName()));
    }

    private void choose(User profile) {
        selected = profile;
        continueButton.setMessage(Component.literal("Continue as " + selected.getName()));
        status = "";
    }

    private void addProfile() {
        String draft = name.getValue().strip();
        if (!LocalAccounts.valid(draft)) {
            status = "Use 3–16 letters, digits or underscores";
            return;
        }
        if (!savedReadable) {
            status = "Could not read saved profiles";
            return;
        }
        var names = new ArrayList<>(saved);
        names.remove(draft);
        names.addFirst(draft);
        if (!save(names)) return;
        choose(LocalAccounts.create(draft));
        name.setValue("");
        scroll = 0;
        if (searching) toggleSearch();
        filterProfiles();
    }

    private void removeProfile(User profile) {
        if (!savedReadable) {
            status = "Could not read saved profiles";
            return;
        }
        var names = new ArrayList<>(saved);
        names.remove(profile.getName());
        if (!save(names)) return;
        if (sameProfile(profile, selected)) choose(minecraft.getUser());
        setFocused(null);
        filterProfiles();
    }

    private boolean save(List<String> names) {
        try {
            LocalAccounts.save(names);
            saved = names;
            status = "";
            return true;
        } catch (IOException error) {
            status = "Could not save profiles";
            return false;
        }
    }

    private void apply() {
        if (!savedReadable) {
            status = "Could not read saved profiles";
            return;
        }
        try {
            if (LocalAccounts.active() != null) LocalAccounts.save(saved);
            LocalAccounts.select(isLauncher(selected) ? null : selected.getName());
            onClose();
        } catch (IOException error) {
            status = "Could not switch profiles";
        }
    }

    private boolean isLauncher(User profile) {
        return profile == LocalAccounts.launcher();
    }

    private static boolean sameProfile(User a, User b) {
        return a.getProfileId().equals(b.getProfileId()) && a.getName().equals(b.getName());
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (name.isFocused() && (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER)) {
            addProfile();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (vertical == 0 || x < left || x >= left + px(WIDTH) || y < top + px(LIST_TOP)
                || y >= top + px(LIST_TOP + ROW * VISIBLE_ROWS) || results.size() <= VISIBLE_ROWS) {
            return super.mouseScrolled(x, y, horizontal, vertical);
        }
        setFocused(null);
        scroll += vertical < 0 ? 1 : -1;
        filterProfiles();
        return true;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        parent.drawBackground(graphics, width, height);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        parent.drawChrome(graphics, width, scale);
        entrance.animate(1f, delta, 7f, Easing.CUBIC_OUT);
        float opacity = entrance.value();
        if (opacity > .02f) {
            graphics.pose().pushMatrix();
            graphics.pose().translate(left, top).scale(scale);
            text(graphics, "Accounts", 24, 1, 1.24f, fade(TEXT, opacity));
            int count = saved.size() + 1;
            text(graphics, count + (count == 1 ? " profile" : " profiles"), 24, 16, .72f, fade(MUTED, opacity));
            RoundedRectRenderState.submit(graphics, 0, 35, WIDTH - 28, 22, 7, fade(SURFACE, opacity));
            if (searching) RoundedRectRenderState.submit(graphics, 0, 63, WIDTH - 20, 16, 5, fade(SURFACE, opacity));
            else text(graphics, "Saved accounts", 1, 68, .77f, fade(MUTED, opacity));
            if (results.isEmpty()) text(graphics, "No matching profiles", 8, LIST_TOP + 7, .85f, fade(MUTED, opacity));
            if (results.size() > VISIBLE_ROWS) {
                float track = VISIBLE_ROWS * ROW - 4;
                float thumb = Math.max(9, track * VISIBLE_ROWS / results.size());
                float y = LIST_TOP + (track - thumb) * scroll / (results.size() - VISIBLE_ROWS);
                RoundedRectRenderState.submit(graphics, WIDTH + 4, Math.round(y), 2, Math.round(thumb), 1, fade(MUTED, opacity * .7f));
            }
            if (!status.isEmpty()) text(graphics, status, 1, 242, .83f, fade(0xFFFFA8AE, opacity));
            graphics.pose().popMatrix();
        }
        super.extractRenderState(graphics, mouseX, mouseY, delta);
    }

    private void text(GuiGraphicsExtractor graphics, String text, float x, float y, float size, int color) {
        graphics.pose().pushMatrix();
        graphics.pose().translate(x, y).scale(size);
        graphics.text(font, Component.literal(text).setStyle(OrbitButton.CLICK_GUI_TYPE), 0, 0, color, false);
        graphics.pose().popMatrix();
    }

    private static int fade(int color, float opacity) {
        return color & 0xFFFFFF | Math.round((color >>> 24) * opacity) << 24;
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }

    private final class ProfileField extends EditBox {
        ProfileField(String label, int x, int y, int width, int height) {
            super(AccountSwitcher.this.font, x, y, width, height, Component.literal(label));
        }

        private float textScale() {
            return .88f * scale;
        }

        @Override
        public int getInnerWidth() {
            return Math.max(1, (int) (super.getInnerWidth() / textScale()));
        }

        @Override
        public void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
            float factor = textScale();
            graphics.pose().pushMatrix();
            try {
                graphics.pose().translate(getX(), getY() + (getHeight() - 9 * factor) / 2f).scale(factor)
                        .translate(-getX(), -getY());
                super.extractWidgetRenderState(graphics, mouseX, mouseY, delta);
            } finally {
                graphics.pose().popMatrix();
            }
        }

        @Override
        public void onClick(MouseButtonEvent event, boolean doubleClick) {
            super.onClick(textEvent(event), doubleClick);
        }

        @Override
        protected void onDrag(MouseButtonEvent event, double deltaX, double deltaY) {
            super.onDrag(textEvent(event), deltaX / textScale(), deltaY);
        }

        private MouseButtonEvent textEvent(MouseButtonEvent event) {
            double x = getX() + (event.x() - getX()) / textScale();
            return new MouseButtonEvent(x, event.y(), event.buttonInfo());
        }
    }

    private final class MenuButton extends Button {
        private final Animation hover = new Animation();
        private final String icon;
        private final boolean accent;
        private User profile;

        MenuButton(String label, String icon, int x, int y, int w, int h, boolean accent, Runnable action) {
            super(left + px(x), top + y, Math.max(1, px(w)), Math.max(1, px(h)), Component.literal(label),
                    ignored -> action.run(), DEFAULT_NARRATION);
            this.accent = accent;
            this.icon = icon;
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
            float opacity = entrance.value();
            if (opacity <= .02f) return;
            hover.animate(isHoveredOrFocused() ? 1f : 0f, delta, 12f, Easing.CUBIC_OUT);
            boolean chosen = profile != null && sameProfile(profile, selected);
            int base = accent ? ACCENT : chosen ? 0xDF3C3647 : SURFACE;
            int over = accent ? 0xFFF3EDFF : 0xEA484051;
            int ink = fade(accent ? 0xFF201A2D : TEXT, opacity);
            int surface = fade(OrbitButton.blend(base, over, hover.value()), opacity);
            int w = Math.round(getWidth() / scale);
            int h = Math.round(getHeight() / scale);

            graphics.pose().pushMatrix();
            graphics.pose().translate(getX(), getY()).scale(scale);
            if (profile != null && !isLauncher(profile) && !sameProfile(profile, minecraft.getUser())) {
                RoundedRectRenderState.submit(graphics, 0, 0, WIDTH, h, 7, surface);
            } else if (!"−".equals(icon) || hover.value() > .02f) {
                RoundedRectRenderState.submit(graphics, 0, 0, w, h, 7, "−".equals(icon) ? fade(over, opacity * hover.value()) : surface);
            }

            if (profile != null) {
                var skin = DefaultPlayerSkin.get(profile.getProfileId()).body().texturePath();
                graphics.blit(skin, 5, 5, 21, 21, .125f, .25f, .125f, .25f);
                graphics.blit(skin, 5, 5, 21, 21, .625f, .75f, .125f, .25f);
                text(graphics, profile.getName(), 27, 5, .88f, ink);
                String description = isLauncher(profile) ? "Launcher account" : "Local profile";
                text(graphics, description, 27, 15, .68f, fade(MUTED, opacity));
                if (chosen) {
                    int x = w - 18;
                    int y = h / 2 - 5;
                    RoundedRectRenderState.submit(graphics, x, y, 10, 10, 5, fade(ACCENT, opacity));
                    text(graphics, "✓", x + 2, y + 1, .88f, fade(0xFF201A2D, opacity));
                }
            } else if (icon != null) {
                if ("−".equals(icon)) {
                    int x = w / 2, y = h / 2;
                    graphics.fill(x - 3, y - 3, x + 3, y - 2, ink);
                    graphics.fill(x - 1, y - 4, x + 1, y - 3, ink);
                    RoundedRectRenderState.submit(graphics, x - 2, y - 1, 4, 5, 1, ink);
                } else if ("#".equals(icon) || "y".equals(icon)) {
                    var glyph = Component.literal(icon).setStyle(ICONS);
                    graphics.text(font, glyph, (w - font.width(glyph)) / 2, Math.round(h / 2f - 4), ink, false);
                } else if ("⌕".equals(icon)) {
                    int x = Math.round(w / 2f), y = Math.round(h / 2f);
                    RoundedRectRenderState.submit(graphics, x - 3, y - 4, 6, 6, 3, ink);
                    RoundedRectRenderState.submit(graphics, x - 2, y - 3, 4, 4, 2, 0xFF26222D);
                    graphics.fill(x + 1, y + 1, x + 4, y + 2, ink);
                } else {
                    text(graphics, icon, w / 2f - 2.5f, h / 2f - 4, 1f, ink);
                }
            } else {
                text(graphics, getMessage().getString(), 7, h / 2f - 3.7f, .88f, ink);
                text(graphics, "→", w - 13, h / 2f - 4, 1f, ink);
            }
            graphics.pose().popMatrix();
        }
    }
}
