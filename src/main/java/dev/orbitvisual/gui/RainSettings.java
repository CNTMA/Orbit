package dev.orbitvisual.gui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.orbitvisual.module.RainModule;
import dev.orbitvisual.module.RainModule.Slider;
import net.minecraft.client.gui.Font;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.util.Mth;

import static dev.orbitvisual.gui.AtlasFont.MEDIUM;
import static dev.orbitvisual.gui.AtlasFont.REGULAR;
import static dev.orbitvisual.gui.ClickGui.inside;

final class RainSettings implements ModuleSettings {
    private static final float LEFT = 13;
    private static final float WIDTH = 304;
    private static final float FORCE_WIDTH = 168;
    private static final float SPLASH_TOGGLE_X = LEFT + FORCE_WIDTH + 8;
    private static final float SPLASH_WIDTH = WIDTH - FORCE_WIDTH - 8;
    private static final float TRACK_INSET = 12;
    private static final float TRACK = WIDTH - 2 * TRACK_INSET;
    private static final float COLOR_Y = 329;
    private final RainModule rain;
    private final ColorSetting color;
    private final float[] sliders = new float[Slider.values().length];
    private float forceAmount;
    private float splashAmount;
    private Slider focused;
    private boolean dragging;

    RainSettings(RainModule rain, Font font) {
        this.rain = rain;
        color = new ColorSetting(font, "Цвет дождя", COLOR_Y, rain::color, rain::renderedColor, rain::setColor, rain::save);
        for (Slider slider : Slider.values()) sliders[slider.ordinal()] = fraction(slider);
        forceAmount = rain.forceRain() ? 1 : 0;
        splashAmount = rain.splashes() ? 1 : 0;
    }

    @Override public float height() { return 379; }
    @Override public ColorSetting color() { return color; }

    @Override public void advance(float seconds) {
        for (Slider slider : Slider.values()) {
            int i = slider.ordinal();
            float target = fraction(slider);
            sliders[i] = dragging && focused == slider ? target : Motion.approach(sliders[i], target, seconds, 23);
        }
        forceAmount = Motion.approach(forceAmount, rain.forceRain() ? 1 : 0, seconds, 19);
        splashAmount = Motion.approach(splashAmount, rain.splashes() ? 1 : 0, seconds, 19);
        color.advance(seconds);
    }

    @Override public void draw(OrbitGraphics g, float x, float y, float mx, float my) {
        toggle(g, x + LEFT, y + 11, FORCE_WIDTH, "В любую погоду", forceAmount);
        toggle(g, x + SPLASH_TOGGLE_X, y + 11, SPLASH_WIDTH, "Брызги", splashAmount);
        for (Slider slider : Slider.values()) {
            float left = x + LEFT;
            float top = y + row(slider);
            String value = rain.value(slider) + slider.unit;
            g.controlGlass(left, top, WIDTH, 30);
            if (focused == slider) g.round(left + 1, top + 1, WIDTH - 2, 28, 7, g.accent(41));
            REGULAR.draw(g, slider.label, left + TRACK_INSET, top + 8, 13, 0xd7e9efee);
            MEDIUM.draw(g, value, left + WIDTH - TRACK_INSET - MEDIUM.width(value, 13), top + 8, 13, g.accentLight(0.2f));
            float fill = sliders[slider.ordinal()] * TRACK;
            g.round(left + TRACK_INSET, top + 21, TRACK, 2.5f, 1.25f, g.surface(185));
            g.round(left + TRACK_INSET, top + 21, fill, 2.5f, 1.25f, g.accent());
            g.round(left + TRACK_INSET + fill - 4, top + 18.5f, 8, 8, 4, g.accentLight(0.7f));
        }
        color.draw(g, x, y);
    }

    private void toggle(OrbitGraphics g, float x, float y, float width, String name, float amount) {
        g.controlGlass(x, y, width, 34);
        MEDIUM.draw(g, name, x + 9, y + 17, 13, 0xe9f0f2f1);
        g.toggle(x + width - 41, y + 9, amount);
    }

    @Override public boolean click(float x, float y, boolean select) {
        if (color.click(x, y, select)) {
            focused = null;
            return true;
        }
        blur();
        if (inside(x, y, LEFT, 11, FORCE_WIDTH, 34)) {
            rain.toggleForceRain();
            return true;
        }
        if (inside(x, y, SPLASH_TOGGLE_X, 11, SPLASH_WIDTH, 34)) {
            rain.toggleSplashes();
            return true;
        }
        for (Slider slider : Slider.values()) {
            if (inside(x, y, LEFT, row(slider), WIDTH, 30)) {
                focused = slider;
                dragging = true;
                drag(x, y);
                return true;
            }
        }
        return false;
    }

    @Override public boolean drag(float x, float y) {
        if (color.drag(x, y)) return true;
        if (!dragging) return false;
        float fraction = Mth.clamp((x - LEFT - TRACK_INSET) / TRACK, 0, 1);
        rain.set(focused, Math.round(Mth.lerp(fraction, (float) focused.min, focused.max)));
        return true;
    }

    @Override public boolean release() {
        if (color.release()) return true;
        if (!dragging) return false;
        dragging = false;
        rain.save();
        return true;
    }

    @Override public void blur() {
        release();
        focused = null;
        color.close();
    }

    @Override public boolean keyPressed(KeyEvent event) {
        if (color.keyPressed(event)) return true;
        if (focused == null) return false;
        int value = rain.value(focused);
        if (event.isLeft()) value--;
        else if (event.isRight()) value++;
        else if (event.key() == InputConstants.KEY_HOME) value = focused.min;
        else if (event.key() == InputConstants.KEY_END) value = focused.max;
        else return false;
        rain.set(focused, value);
        rain.save();
        return true;
    }

    private float fraction(Slider slider) {
        return (rain.value(slider) - slider.min) / (float) (slider.max - slider.min);
    }

    private static float row(Slider slider) { return 54 + slider.ordinal() * 33; }
}
