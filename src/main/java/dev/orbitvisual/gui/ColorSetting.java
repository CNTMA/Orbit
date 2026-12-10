package dev.orbitvisual.gui;

import net.minecraft.client.gui.Font;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;

import java.awt.Color;
import java.util.Locale;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.regex.Pattern;

import static dev.orbitvisual.gui.AtlasFont.MEDIUM;
import static dev.orbitvisual.gui.ClickGui.inside;

final class ColorSetting {
    private static final Pattern HEX = Pattern.compile("#?[0-9a-fA-F]{6}");
    private static final float CHIP_X = 284;
    private static final float CHIP_SIZE = 25;
    private static final float POPUP_WIDTH = 205;
    private static final float POPUP_HEIGHT = 192;
    private static final float POPUP_X = CHIP_X + CHIP_SIZE - POPUP_WIDTH;
    private static final float WHEEL_X = 14;
    private static final float WHEEL_Y = 13;
    private static final float DIAMETER = 134;
    private static final float RADIUS = DIAMETER / 2;
    private static final float BRIGHTNESS_X = 164;

    private final String label;
    private final float rowY;
    private final IntSupplier value;
    private final IntSupplier renderedColor;
    private final IntConsumer set;
    private final Runnable save;
    private final MenuTextField input;
    private boolean open;
    private float popupAmount;
    private boolean updatingText;
    private Drag drag;
    private float hue;
    private float saturation;
    private float brightness;
    private float thumbOffsetX, thumbOffsetY, previewBrightness;

    ColorSetting(Font font, String label, float rowY, IntSupplier value, IntSupplier renderedColor, IntConsumer set, Runnable save) {
        this.label = label;
        this.rowY = rowY;
        this.value = value;
        this.renderedColor = renderedColor;
        this.set = set;
        this.save = save;
        input = new MenuTextField(font, label, 7);
        syncFromModel();
        input.setResponder(text -> {
            if (!updatingText && HEX.matcher(text).matches()) {
                int rgb = Integer.parseInt(text.replace("#", ""), 16);
                set.accept(rgb);
                readHsv(rgb);
            }
        });
    }

    void advance(float seconds) {
        popupAmount = Motion.approach(popupAmount, open ? 1 : 0, seconds, 24);
        float angle = hue * Mth.TWO_PI;
        thumbOffsetX = Motion.approach(thumbOffsetX, Mth.cos(angle) * saturation, seconds, 34);
        thumbOffsetY = Motion.approach(thumbOffsetY, Mth.sin(angle) * saturation, seconds, 34);
        previewBrightness = Motion.approach(previewBrightness, brightness, seconds, 34);
    }

    void draw(OrbitGraphics g, float x, float y) {
        float row = y + rowY;
        int rgb = value.getAsInt();
        int preview = renderedColor.getAsInt();
        g.controlGlass(x + 13, row, 304, 37);
        MEDIUM.draw(g, label, x + 24, row + 18, 14, 0xe9f0f2f1);
        g.round(x + CHIP_X - 1, row + 5, CHIP_SIZE + 2, CHIP_SIZE + 2, 6, open ? g.accent() : 0x7897adae);
        g.round(x + CHIP_X, row + 6, CHIP_SIZE, CHIP_SIZE, 5, preview < 0 ? g.surface(255) : ARGB.color(255, preview));
        if (rgb < 0) {
            g.round(x + CHIP_X + 5, row + 11, 15, 15, 4, 0xb908101a);
            MEDIUM.centered(g, "A", x + CHIP_X + CHIP_SIZE / 2, row + 18, 11, 0xfff0f7ff);
        }
    }

    void drawPopup(OrbitGraphics g, float panelX, float panelY) {
        if (popupAmount <= 0.01f) return;
        float x = panelX + POPUP_X;
        float y = panelY + popupY();
        float popAmount = Motion.ease(popupAmount);
        OrbitGraphics pop = g.transform(panelX + CHIP_X + CHIP_SIZE * 0.5f, panelY + rowY + 18,
                0, 0, 0.94f + popAmount * 0.06f, popAmount);
        pop.controlGlass(x, y, POPUP_WIDTH, POPUP_HEIGHT);
        pop.round(x + 2.5f, y + 2.5f, POPUP_WIDTH - 5, POPUP_HEIGHT - 5, 6, 0x33081320);
        pop.glow(x + WHEEL_X - 4, y + WHEEL_Y - 4, DIAMETER + 8, DIAMETER + 8, pop.accent(76));
        pop.colorWheel(x + WHEEL_X, y + WHEEL_Y, DIAMETER);

        float thumbX = x + WHEEL_X + RADIUS + thumbOffsetX * (RADIUS - 3);
        float thumbY = y + WHEEL_Y + RADIUS + thumbOffsetY * (RADIUS - 3);
        pop.round(thumbX - 6, thumbY - 6, 12, 12, 6, 0xfff6ffff);
        pop.round(thumbX - 4, thumbY - 4, 8, 8, 4, hsv(brightness));

        float barX = x + BRIGHTNESS_X;
        float barY = y + WHEEL_Y;
        pop.roundGradient(barX, barY, 20, DIAMETER, 7, hsv(1), 0xff000000);
        float marker = barY + (1 - previewBrightness) * (DIAMETER - 6) + 3;
        pop.round(barX - 2, marker - 3, 24, 6, 3, 0xffeff8fc);
        pop.round(barX + 1, marker - 1, 18, 2, 1, hsv(brightness));

        boolean invalid = input.isFocused() && !input.getValue().isBlank() && !HEX.matcher(input.getValue()).matches();
        pop.round(x + 14, y + 157, 105, 25, 6, invalid ? 0xff56363b : input.isFocused() ? pop.surface(255) : 0xff111820);
        input.draw(pop, x + 22, y + 157, 89, 25, "#RRGGBB");
        pop.round(x + 127, y + 157, 62, 25, 6, pop.surface(228));
        MEDIUM.centered(pop, "Авто", x + 158, y + 169, 13, 0xffe4f0ef);
    }

    boolean containsPopup(float x, float y) {
        return open && inside(x, y, POPUP_X, popupY(), POPUP_WIDTH, POPUP_HEIGHT);
    }

    boolean click(float x, float y, boolean select) {
        if (inside(x, y, CHIP_X - 2, rowY + 3, CHIP_SIZE + 4, CHIP_SIZE + 6)) {
            if (open) close();
            else {
                syncFromModel();
                open = true;
            }
            return true;
        }
        if (!containsPopup(x, y)) {
            close();
            return false;
        }
        float px = x - POPUP_X;
        float py = y - popupY();
        if (inside(px, py, 14, 157, 105, 25)) {
            input.point(px - 22, 89, select);
            return true;
        }
        blurText();
        if (inside(px, py, 127, 157, 62, 25)) {
            set.accept(-1);
            save.run();
            syncFromModel();
        } else if (Math.hypot(px - WHEEL_X - RADIUS, py - WHEEL_Y - RADIUS) <= RADIUS + 4) {
            drag = Drag.WHEEL;
            drag(x, y);
        } else if (inside(px, py, BRIGHTNESS_X - 4, WHEEL_Y - 3, 28, DIAMETER + 6)) {
            drag = Drag.BRIGHTNESS;
            drag(x, y);
        }
        return true;
    }

    boolean drag(float x, float y) {
        if (drag == null) return false;
        float px = x - POPUP_X;
        float py = y - popupY();
        if (drag == Drag.WHEEL) {
            float dx = px - WHEEL_X - RADIUS;
            float dy = py - WHEEL_Y - RADIUS;
            saturation = Mth.clamp((float) Math.hypot(dx, dy) / RADIUS, 0, 1);
            if (saturation > 0) hue = (float) (Math.atan2(dy, dx) / Mth.TWO_PI + 1) % 1;
        } else {
            brightness = 1 - Mth.clamp((py - WHEEL_Y) / DIAMETER, 0, 1);
        }
        int rgb = hsv(brightness) & 0x00ffffff;
        set.accept(rgb);
        showHex(rgb);
        return true;
    }

    boolean release() {
        if (drag == null) return false;
        drag = null;
        save.run();
        return true;
    }

    void close() {
        if (!open) return;
        open = false;
        release();
        blurText();
    }

    boolean keyPressed(KeyEvent event) {
        if (!open) return false;
        if (event.isEscape()) {
            close();
            return true;
        }
        if (!input.isFocused()) return false;
        if (event.isConfirmation()) {
            blurText();
            return true;
        }
        return input.keyPressed(event);
    }

    boolean charTyped(CharacterEvent event) {
        return open && input.isFocused() && input.charTyped(event);
    }

    boolean capturesInput() { return open; }

    private float popupY() {
        float below = rowY + 43;
        return below + POPUP_HEIGHT <= ClickGui.SETTINGS_CONTENT_SPACE ? below : rowY - POPUP_HEIGHT - 6;
    }

    private int hsv(float value) {
        return Color.HSBtoRGB(hue, saturation, value);
    }

    private void readHsv(int rgb) {
        float[] hsv = Color.RGBtoHSB(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, null);
        hue = hsv[0];
        saturation = hsv[1];
        brightness = hsv[2];
    }

    private void syncFromModel() {
        int rgb = value.getAsInt();
        int preview = renderedColor.getAsInt();
        readHsv(preview < 0 ? 0xb9cfe0 : preview);
        float angle = hue * Mth.TWO_PI;
        thumbOffsetX = Mth.cos(angle) * saturation;
        thumbOffsetY = Mth.sin(angle) * saturation;
        previewBrightness = brightness;
        showHex(rgb);
    }

    private void blurText() {
        if (!input.isFocused()) return;
        input.setFocused(false);
        save.run();
        showHex(value.getAsInt());
    }

    private void showHex(int rgb) {
        updatingText = true;
        try {
            input.setValue(rgb < 0 ? "" : String.format(Locale.ROOT, "#%06X", rgb));
        } finally {
            updatingText = false;
        }
    }

    private enum Drag { WHEEL, BRIGHTNESS }
}
