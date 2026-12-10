package dev.orbitvisual.gui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.orbitvisual.module.SnowModule;
import dev.orbitvisual.module.SnowModule.Slider;
import net.minecraft.client.gui.Font;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.util.Mth;

import static dev.orbitvisual.gui.AtlasFont.MEDIUM;
import static dev.orbitvisual.gui.AtlasFont.REGULAR;
import static dev.orbitvisual.gui.ClickGui.inside;

final class SnowSettings implements ModuleSettings {
    private static final Slider[] SLIDERS = Slider.values();
    private static final int LEFT = 13, WIDTH = 304, TRACK = 280;
    private static final int TOGGLE_Y = 250;
    private final SnowModule snow;
    private final ColorSetting color;
    private final float[] fills = new float[SLIDERS.length];
    private float snowfall;
    private Slider focused;
    private boolean dragging;

    SnowSettings(SnowModule snow, Font font) {
        this.snow = snow;
        color = new ColorSetting(font, "Цвет инея", 204, snow::color, snow::renderedColor, snow::setColor, snow::save);
        for (Slider slider : SLIDERS) fills[slider.ordinal()] = fraction(slider);
        snowfall = snow.snowfall() ? 1 : 0;
    }

    @Override public float height() { return 393; }
    @Override public ColorSetting color() { return color; }

    @Override public void advance(float seconds) {
        for (Slider slider : SLIDERS) {
            int i = slider.ordinal();
            fills[i] = dragging && focused == slider ? fraction(slider)
                    : Motion.approach(fills[i], fraction(slider), seconds, 23);
        }
        snowfall = Motion.approach(snowfall, snow.snowfall() ? 1 : 0, seconds, 21);
        color.advance(seconds);
    }

    @Override public void draw(OrbitGraphics g, float x, float y, float mx, float my) {
        g.controlGlass(x + LEFT, y + 9, WIDTH, 186);
        MEDIUM.draw(g, "Иней на блоках", x + LEFT + 12, y + 23, 14, 0xffeff5f5);
        color.draw(g, x, y);
        g.controlGlass(x + LEFT, y + TOGGLE_Y, WIDTH, 133);
        MEDIUM.draw(g, "Снегопад", x + LEFT + 12, y + TOGGLE_Y + 16, 14, 0xffeff5f5);
        g.toggle(x + LEFT + WIDTH - 45, y + TOGGLE_Y + 8, snowfall);
        for (Slider slider : SLIDERS) {
            float top = y + row(slider);
            float track = x + LEFT + 12;
            boolean available = available(slider);
            if (available && (focused == slider || inside(mx, my, x + LEFT, top, WIDTH, 30))) {
                g.round(x + LEFT + 3, top, WIDTH - 6, 30, 7, g.accent(focused == slider ? 40 : 20));
            }
            int ink = available ? 0xffdce7ed : 0xff9aa7ad;
            int accent = available ? g.accentLight(.28f) : ink;
            String value = snow.value(slider) + "%";
            REGULAR.draw(g, slider.label, track, top + 8, 13, ink);
            MEDIUM.draw(g, value, track + TRACK - MEDIUM.width(value, 13), top + 8, 13, accent);
            float position = fills[slider.ordinal()] * TRACK;
            g.round(track, top + 21, TRACK, 3, 1.5f, g.surface(185));
            g.round(track, top + 21, position, 3, 1.5f, available ? g.accent() : 0x888e9ba8);
            g.round(track + position - 4, top + 18.5f, 8, 8, 4, accent);
        }
    }

    @Override public boolean click(float x, float y, boolean select) {
        if (color.click(x, y, select)) {
            focused = null;
            return true;
        }
        blur();
        if (inside(x, y, LEFT, TOGGLE_Y, WIDTH, 32)) {
            snow.toggleSnowfall();
            return true;
        }
        for (Slider slider : SLIDERS) {
            if (inside(x, y, LEFT, row(slider), WIDTH, 30)) {
                if (!available(slider)) return true;
                focused = slider;
                dragging = true;
                return drag(x, y);
            }
        }
        return false;
    }

    @Override public boolean drag(float x, float y) {
        if (color.drag(x, y)) return true;
        if (!dragging || focused == null) return false;
        snow.set(focused, Math.round(Mth.clamp((x - LEFT - 12) / TRACK, 0, 1) * focused.max));
        return true;
    }

    @Override public boolean release() {
        if (color.release()) return true;
        if (!dragging) return false;
        dragging = false;
        snow.save();
        return true;
    }

    @Override public void blur() {
        release();
        focused = null;
        color.close();
    }

    @Override public boolean keyPressed(KeyEvent event) {
        if (color.keyPressed(event)) return true;
        if (focused == null || !available(focused)) return false;
        int value = snow.value(focused);
        int step = event.hasShiftDown() ? 5 : 1;
        if (event.isLeft()) value -= step;
        else if (event.isRight()) value += step;
        else if (event.key() == InputConstants.KEY_HOME) value = 0;
        else if (event.key() == InputConstants.KEY_END) value = focused.max;
        else return false;
        snow.set(focused, value);
        snow.save();
        return true;
    }

    private boolean available(Slider slider) { return !slider.controlsFlakes() || snow.snowfall(); }
    private float fraction(Slider slider) { return snow.value(slider) / (float) slider.max; }
    private static int row(Slider slider) {
        return slider.controlsFlakes() ? TOGGLE_Y + 34 + (slider.ordinal() - Slider.FLAKE_COUNT.ordinal()) * 31
                : 36 + slider.ordinal() * 31;
    }
}
