package dev.orbitvisual.gui;

import dev.orbitvisual.module.ThemeModule;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;

public final class HudStudioButton extends Button {
    private int normalInputWidth;
    private int lastInputWidth = -1;

    public HudStudioButton(Runnable open) {
        super(4, 0, 72, 15, Component.literal("HUD Studio"), button -> open.run(), DEFAULT_NARRATION);
    }

    /** The gap above the entry field normally lies below the last chat message. */
    public void arrange(Screen chat, EditBox input, boolean hasCompletion) {
        if (input.getWidth() != lastInputWidth) normalInputWidth = input.getWidth();
        int width = chat.width < 100 ? 16 : 72;
        int height = 15;
        int x = 4;
        int y = chat.height - 32;
        if (!hasCompletion) x = freeSlot(chat, input, x, y, width, height, true);
        int inputWidth = normalInputWidth;
        if (hasCompletion || x + width > chat.width - 3) {
            // Completions and command usage can span the whole row above the input.
            // Give the button its own part of the input row while that row is busy.
            width = chat.width < 220 ? 16 : 64;
            height = 12;
            y = chat.height - 14;
            x = freeSlot(chat, input, chat.width - width - 3, y, width, height, false);
            int minimumEntry = Math.min(42, chat.width / 3);
            if (x < minimumEntry && width > 16) {
                width = 16;
                x = freeSlot(chat, input, chat.width - width - 3, y, width, height, false);
            }
            if (x >= minimumEntry) {
                inputWidth = Math.min(normalInputWidth, x - input.getX() - 3);
            } else {
                // A third-party action can already occupy the input row. Keep the
                // original text field usable and dock our compact control above it all.
                width = 16;
                y = 3;
                x = Math.max(2, freeSlot(chat, input, chat.width - width - 3, y, width, height, false));
            }
        }
        setX(x);
        setY(y);
        setWidth(width);
        setHeight(height);
        if (input.getWidth() != inputWidth) {
            input.setWidth(inputWidth);
            // Let the edit box scroll the current caret into the resized row.
            input.setCursorPosition(input.getCursorPosition());
        }
        lastInputWidth = inputWidth;
    }

    private int freeSlot(Screen screen, EditBox input, int x, int y, int width, int height, boolean rightward) {
        for (int attempt = 0; attempt < screen.children().size(); ++attempt) {
            int previous = x;
            for (var child : screen.children()) {
                if (!(child instanceof AbstractWidget other) || other == this || other == input || !other.visible) continue;
                if (y < other.getBottom() && other.getY() < y + height && x < other.getRight() && other.getX() < x + width) {
                    x = rightward ? other.getRight() + 3 : other.getX() - width - 3;
                }
            }
            if (previous == x) break;
        }
        return x;
    }

    @Override protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        var theme = ThemeModule.active();
        var g = new OrbitGraphics(graphics, getX(), getY(), 1, 1, null, theme.accent, theme.glass);
        int w = getWidth(), h = getHeight();
        g.round(0, 0, w, h, 3.8f, isHoveredOrFocused() ? ARGB.color(215, theme.accent) : 0xaa597081);
        g.round(0.7f, 0.7f, w - 1.4f, h - 1.4f, 3.2f, isHoveredOrFocused() ? 0xf3263741 : 0xea14202b);
        float icon = h - 4.0f;
        g.icon(0, w <= 20 ? (w - icon) * 0.5f : 5, 2, icon, ARGB.color(255, theme.accent));
        if (w > 20) {
            float labelX = 7 + icon;
            float size = Math.min(h * 0.64f, (w - labelX - 4) / AtlasFont.MEDIUM.width("HUD Studio", 1));
            AtlasFont.MEDIUM.draw(g, "HUD Studio", labelX, h * 0.5f, size, 0xfff0f7fa);
        }
    }
}
