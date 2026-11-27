package com.orbitdlc.client.ui;

import brokke.cc.util.animation.Animation;
import brokke.cc.util.animation.Easing;
import brokke.cc.util.render.display.rounded.RoundedRectRenderState;
import com.orbitdlc.OrbitDLC;
import com.orbitdlc.client.module.ModuleManager;
import com.orbitdlc.client.ui.account.AccountSwitcher;
import com.orbitdlc.client.ui.account.LocalAccounts;
import net.minecraft.SharedConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.options.LanguageSelectScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerSkin;

import java.util.UUID;
import java.util.function.Supplier;

public final class MainMenu extends Screen {
    static final Identifier BACKGROUND = OrbitDLC.id("textures/menu/singleplayer.png");
    private static final Identifier LOGO = OrbitDLC.id("black_hole.png");
    private static final Style ICONS = Style.EMPTY.withFont(new FontDescription.Resource(OrbitDLC.id("icons")));
    private static final int PRIMARY = 0xFFDAD2FB;
    private static final int TEXT = 0xFFF3EFF9;
    private static final int MUTED = 0xFFB2AABF;
    private static final int MARGIN = 60;
    private static final int COLUMN = 170;
    private static final int ROW = 22;
    private static final int GAP = 5;
    private final ModuleManager modules;
    private final KeyMapping shortcut;
    private final Animation entrance = new Animation();
    private UUID skinOwner;
    private Supplier<PlayerSkin> skin;
    private float scale;
    private int left;
    private int menuTop;

    public MainMenu(ModuleManager modules, KeyMapping shortcut) {
        super(Component.literal("OrbitDLC"));
        this.modules = modules;
        this.shortcut = shortcut;
    }

    @Override
    protected void init() {
        entrance.set(0f);
        scale = Math.max(.01f, Math.min(width / 960f, height / 540f));
        left = px(MARGIN);
        menuTop = Math.round(height / 2f - px(27));
        int next = ROW + GAP;
        var multiplayer = add(Component.translatable("menu.multiplayer"), "players", left, menuTop, COLUMN, ROW, true, false,
                () -> minecraft.gui.setScreen(new JoinMultiplayerScreen(this)));
        multiplayer.active = minecraft.allowsMultiplayer();
        add(Component.translatable("menu.singleplayer"), "L", left, menuTop + px(next), COLUMN, ROW, false, false,
                () -> minecraft.gui.setScreen(new SelectWorldScreen(this)));
        add(Component.literal("Accounts"), "q", left, menuTop + px(2 * next), COLUMN, ROW, false, false,
                () -> minecraft.gui.setScreen(new AccountSwitcher(this)));
        int half = (COLUMN - GAP) / 2;
        add(Component.literal("Settings"), "%", left, menuTop + px(3 * next), half, ROW, false, false,
                () -> minecraft.gui.setScreen(new OptionsScreen(this, minecraft.options)));
        add(Component.literal("Exit"), "exit", left + px(COLUMN) - px(COLUMN - half - GAP), menuTop + px(3 * next),
                COLUMN - half - GAP, ROW, false, false, minecraft::stop);
        int footer = height - px(67);
        add(Component.literal("ClickGUI"), "#", left, footer, 16, 16, false, true,
                () -> ClickGuiShortcut.open(minecraft, modules, this, shortcut));
        add(Component.translatable("options.language"), "y", left + px(21), footer, 16, 16, false, true,
                () -> minecraft.gui.setScreen(new LanguageSelectScreen(this, minecraft.options, minecraft.getLanguageManager())));
    }

    private int px(float value) {
        return Math.round(value * scale);
    }

    private Button add(Component label, String icon, int x, int y, int w, int h, boolean primary, boolean iconOnly, Runnable action) {
        var widget = new MenuButton(label, icon, x, y, Math.max(1, px(w)), Math.max(1, px(h)), primary, iconOnly, action);
        if (iconOnly) widget.setTooltip(Tooltip.create(label));
        return addRenderableWidget(widget);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        drawBackground(graphics, width, height);
    }

    public void drawBackground(GuiGraphicsExtractor graphics, int width, int height) {
        var texture = minecraft.getTextureManager().getTexture(BACKGROUND).getTexture();
        float viewAspect = width / (float) Math.max(1, height);
        float imageAspect = texture.getWidth(0) / (float) texture.getHeight(0);
        float u = Math.min(1f, viewAspect / imageAspect) / 2f;
        float v = Math.min(1f, imageAspect / viewAspect) / 2f;
        graphics.blit(BACKGROUND, 0, 0, width, height, .5f - u, .5f + u, .5f - v, .5f + v);
        graphics.fillGradient(0, 0, width, height, 0xC40C0C11, 0xDC0C0C0C);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        entrance.animate(1f, delta, 6.8f, Easing.CUBIC_OUT);
        float opacity = entrance.value();
        if (opacity > .02f) {
            drawChrome(graphics, width, scale);
            var user = minecraft.getUser();
            graphics.pose().pushMatrix();
            try {
                graphics.pose().translate(left, menuTop - px(48) + (1f - opacity) * px(5)).scale(scale);
                text(graphics, Component.literal("Welcome back,"), 0, 0, 1.55f, fade(TEXT, opacity), 260);
                text(graphics, Component.literal(user.getName()), 0, 18, 1.55f, fade(PRIMARY, opacity), 260);
            } finally {
                graphics.pose().popMatrix();
            }
        }
        super.extractRenderState(graphics, mouseX, mouseY, delta);
    }

    public void drawChrome(GuiGraphicsExtractor graphics, int width, float scale) {
        var user = minecraft.getUser();
        graphics.pose().pushMatrix();
        try {
            graphics.pose().translate(Math.round(MARGIN * scale), Math.round(32 * scale)).scale(scale);
            graphics.blit(LOGO, 0, 1, 16, 13, .04f, .96f, .10f, .84f);
            text(graphics, Component.literal("OrbitDLC"), 20, 1, .92f, TEXT, 100);
            text(graphics, Component.literal(SharedConstants.getCurrentVersion().name() + " · Fabric"),
                    20, 10, .72f, MUTED, 100);
        } finally {
            graphics.pose().popMatrix();
        }

        graphics.pose().pushMatrix();
        try {
            graphics.pose().translate(width - Math.round((MARGIN + 18) * scale), Math.round(32 * scale)).scale(scale);
            var name = Component.literal(user.getName()).setStyle(OrbitButton.CLICK_GUI_TYPE);
            String status = LocalAccounts.active() == null ? "Minecraft account" : "Local account";
            var account = Component.literal(status).setStyle(OrbitButton.CLICK_GUI_TYPE);
            text(graphics, name, -7 - font.width(name) * .88f, 1, .88f, TEXT, 135);
            text(graphics, account, -7 - font.width(account) * .70f, 10, .70f, MUTED, 135);
            RoundedRectRenderState.submit(graphics, 0, 0, 18, 18, 4, 0xFF322D3C);
            drawSkin(graphics, user.getProfileId());
        } finally {
            graphics.pose().popMatrix();
        }

    }

    public void openClickGui(Screen returnScreen) {
        ClickGuiShortcut.open(minecraft, modules, returnScreen, shortcut);
    }

    private void drawSkin(GuiGraphicsExtractor graphics, UUID owner) {
        if (!owner.equals(skinOwner)) {
            skinOwner = owner;
            skin = LocalAccounts.active() == null
                    ? minecraft.getSkinManager().createLookup(minecraft.getGameProfile(), true)
                    : () -> DefaultPlayerSkin.get(owner);
        }
        var texture = skin.get().body().texturePath();
        graphics.blit(texture, 1, 1, 17, 17, .125f, .25f, .125f, .25f);
        graphics.blit(texture, 1, 1, 17, 17, .625f, .75f, .125f, .25f);
    }

    private void text(GuiGraphicsExtractor graphics, Component value, float x, float y, float factor, int color, int maxWidth) {
        var styled = value.copy().setStyle(OrbitButton.CLICK_GUI_TYPE);
        String clipped = font.substrByWidth(styled, Math.max(0, (int) (maxWidth / factor))).getString();
        graphics.pose().pushMatrix();
        graphics.pose().translate(x, y).scale(factor);
        graphics.text(font, Component.literal(clipped).setStyle(OrbitButton.CLICK_GUI_TYPE), 0, 0, color, false);
        graphics.pose().popMatrix();
    }

    private void icon(GuiGraphicsExtractor graphics, String glyph, int x, int y, int color) {
        if (glyph.equals("players")) {
            RoundedRectRenderState.submit(graphics, x - 1, y - 4, 3, 3, 2, color);
            RoundedRectRenderState.submit(graphics, x - 3, y, 7, 3, 1, color);
            RoundedRectRenderState.submit(graphics, x - 5, y - 3, 2, 2, 1, color);
            RoundedRectRenderState.submit(graphics, x - 6, y, 2, 3, 1, color);
        } else if (glyph.equals("exit")) {
            graphics.fill(x - 4, y - 4, x - 3, y + 4, color);
            graphics.fill(x - 4, y - 4, x, y - 3, color);
            graphics.fill(x - 4, y + 3, x, y + 4, color);
            graphics.fill(x - 1, y, x + 4, y + 1, color);
            graphics.fill(x + 2, y - 2, x + 3, y - 1, color);
            graphics.fill(x + 3, y - 1, x + 4, y + 2, color);
            graphics.fill(x + 2, y + 2, x + 3, y + 3, color);
        } else {
            var component = Component.literal(glyph).setStyle(ICONS);
            graphics.text(font, component, x - font.width(component) / 2, y - 4, color, false);
        }
    }

    private static int fade(int color, float opacity) {
        return color & 0xFFFFFF | Math.round((color >>> 24) * opacity) << 24;
    }

    private final class MenuButton extends Button {
        private final String glyph;
        private final boolean primary;
        private final boolean iconOnly;
        private final Animation hover = new Animation();

        private MenuButton(Component label, String glyph, int x, int y, int w, int h,
                           boolean primary, boolean iconOnly, Runnable action) {
            super(x, y, w, h, label, button -> action.run(), DEFAULT_NARRATION);
            this.glyph = glyph;
            this.primary = primary;
            this.iconOnly = iconOnly;
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
            float opacity = entrance.value();
            if (opacity <= .02f) return;
            hover.animate(active && isHoveredOrFocused() ? 1f : 0f, delta, 12f, Easing.CUBIC_OUT);
            int surface = primary && active ? OrbitButton.blend(PRIMARY, 0xFFF3EDFF, .55f * hover.value())
                    : OrbitButton.blend(0xAB101014, 0xDC35303E, hover.value());
            int color = fade(!active ? 0xFF77737E : primary ? 0xFF201A2D : TEXT, opacity);
            RoundedRectRenderState.submit(graphics, getX(), getY(), getWidth(), getHeight(),
                    Math.max(1, px(iconOnly ? 5 : 7)), fade(surface, opacity));
            graphics.pose().pushMatrix();
            try {
                graphics.pose().translate(getX(), getY()).scale(scale);
                int w = Math.round(getWidth() / scale);
                int h = Math.round(getHeight() / scale);
                if (!iconOnly) text(graphics, getMessage(), 8, h / 2f - 3.5f, .88f, color, w - 30);
                icon(graphics, glyph, iconOnly ? w / 2 : w - 11, h / 2, color);
            } finally {
                graphics.pose().popMatrix();
            }
        }
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (shortcut.matches(event)) {
            ClickGuiShortcut.open(minecraft, modules, this, shortcut);
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }
}

