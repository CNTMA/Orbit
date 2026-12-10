package dev.orbitvisual.gui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.orbitvisual.module.AmbienceModule;
import dev.orbitvisual.module.AmbienceModule.Slider;
import dev.orbitvisual.module.AmbienceModule.Weather;
import net.minecraft.client.gui.Font;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;

import java.util.Locale;

import static dev.orbitvisual.gui.AtlasFont.MEDIUM;
import static dev.orbitvisual.gui.AtlasFont.REGULAR;
import static dev.orbitvisual.gui.ClickGui.inside;

final class AmbienceSettings implements ModuleSettings {
    private static final float COLOR_Y = 253;
    private static final float LEFT = 13;
    private static final float COLUMN_WIDTH = 304;
    private static final float TRACK_INSET = 12;
    private static final float TRACK_WIDTH = COLUMN_WIDTH - TRACK_INSET * 2;
    private static final int TEXT = 0xe9f0f2f1;
    private static final int MUTED = 0xb7e4e9e9;
    private static final int WEATHER_LABEL = 0xccedf3f2;

    private final AmbienceModule module;
    private final ColorSetting color;
    private final float[] sliderMotion = new float[Slider.values().length];
    private final float[] weatherMotion = new float[Weather.values().length];
    private Slider focusedSlider;
    private boolean dragging;
    private float timeMotion;
    private float fogMotion;

    AmbienceSettings(AmbienceModule module, Font font) {
        this.module = module;
        color = new ColorSetting(font, "Цвет тумана", COLOR_Y, module::fogColor, module::renderedFogColor,
                module::setFogColor, module::save);
        for (Slider slider : Slider.values()) sliderMotion[slider.ordinal()] = fraction(slider);
        weatherMotion[module.weather().ordinal()] = 1;
        timeMotion = module.overrideTime() ? 1 : 0;
        fogMotion = module.fog() ? 1 : 0;
    }

    @Override public float height() { return 303; }
    @Override public ColorSetting color() { return color; }

    @Override public void advance(float seconds) {
        for (Slider slider : Slider.values()) {
            int index = slider.ordinal();
            float value = fraction(slider);
            sliderMotion[index] = dragging && focusedSlider == slider ? value : Motion.approach(sliderMotion[index], value, seconds, 23);
        }
        for (Weather option : Weather.values()) {
            int index = option.ordinal();
            weatherMotion[index] = Motion.approach(weatherMotion[index], module.weather() == option ? 1 : 0, seconds, 20);
        }
        timeMotion = Motion.approach(timeMotion, module.overrideTime() ? 1 : 0, seconds, 19);
        fogMotion = Motion.approach(fogMotion, module.fog() ? 1 : 0, seconds, 19);
        color.advance(seconds);
    }

    @Override public void draw(OrbitGraphics g, float x, float y, float mx, float my) {
        MEDIUM.draw(g, "Погода", x + LEFT + 1, y + 13, 14, TEXT);
        for (Weather option : Weather.values()) {
            float left = x + weatherX(option);
            float width = weatherWidth(option);
            float selected = weatherMotion[option.ordinal()];
            boolean hovered = inside(mx, my, left, y + 30, width, 29);
            g.round(left, y + 30, width, 29, 8, ARGB.srgbLerp(selected,
                    hovered ? g.surface(112) : 0x440b1017, g.accent(103)));
            MEDIUM.centered(g, option.label, left + width / 2, y + 44, 13,
                    ARGB.srgbLerp(selected, WEATHER_LABEL, g.accentLight(0.2f)));
        }

        g.controlGlass(x + LEFT, y + 73, COLUMN_WIDTH, 65);
        g.controlGlass(x + LEFT, y + 146, COLUMN_WIDTH, 99);
        MEDIUM.draw(g, "Своё время", x + LEFT + TRACK_INSET, y + 90, 14, TEXT);
        MEDIUM.draw(g, "Объёмный туман", x + LEFT + TRACK_INSET, y + 163, 14, TEXT);
        g.toggle(x + LEFT + COLUMN_WIDTH - 45, y + 82, timeMotion);
        g.toggle(x + LEFT + COLUMN_WIDTH - 45, y + 155, fogMotion);
        for (Slider slider : Slider.values()) drawSlider(g, x + LEFT, y + row(slider), slider);
        color.draw(g, x, y);
    }

    private void drawSlider(OrbitGraphics g, float x, float y, Slider slider) {
        int value = module.value(slider);
        String text = switch (slider) {
            case TIME -> String.format(Locale.ROOT, "%02d:%02d", value / 60, value % 60);
            case DENSITY -> value + "%";
            case HEIGHT -> value + " бл.";
        };
        float track = x + TRACK_INSET;
        float filled = TRACK_WIDTH * sliderMotion[slider.ordinal()];
        REGULAR.draw(g, slider.label, track, y + 6, 13, MUTED);
        MEDIUM.draw(g, text, track + TRACK_WIDTH - MEDIUM.width(text, 13), y + 6, 13, g.accentLight(0.2f));
        g.round(track, y + 18, TRACK_WIDTH, 3, 1.5f, g.surface(focusedSlider == slider ? 195 : 140));
        g.round(track, y + 18, filled, 3, 1.5f, g.accent());
        g.round(track + filled - 4.5f, y + 15, 9, 9, 4.5f, g.accentLight(0.7f));
    }

    @Override public boolean click(float x, float y, boolean select) {
        if (color.click(x, y, select)) {
            focusedSlider = null;
            return true;
        }
        blur();
        for (Weather option : Weather.values()) {
            if (inside(x, y, weatherX(option), 30, weatherWidth(option), 29)) {
                module.setWeather(option);
                return true;
            }
        }
        if (inside(x, y, LEFT, 73, COLUMN_WIDTH, 31)) {
            module.toggleTime();
            return true;
        }
        if (inside(x, y, LEFT, 146, COLUMN_WIDTH, 31)) {
            module.toggleFog();
            return true;
        }
        for (Slider slider : Slider.values()) {
            if (inside(x, y, LEFT, row(slider), COLUMN_WIDTH, 28)) {
                focusedSlider = slider;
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
        float fraction = Mth.clamp((x - LEFT - TRACK_INSET) / TRACK_WIDTH, 0, 1);
        module.set(focusedSlider, Math.round(Mth.lerp(fraction, (float) focusedSlider.min, focusedSlider.max)));
        return true;
    }

    @Override public boolean release() {
        if (color.release()) return true;
        if (!dragging) return false;
        dragging = false;
        module.save();
        return true;
    }

    @Override public void blur() {
        color.close();
        release();
        focusedSlider = null;
    }

    @Override public boolean keyPressed(KeyEvent event) {
        if (color.keyPressed(event)) return true;
        if (focusedSlider == null) return false;
        int value = module.value(focusedSlider);
        if (event.isLeft()) value--;
        else if (event.isRight()) value++;
        else if (event.key() == InputConstants.KEY_HOME) value = focusedSlider.min;
        else if (event.key() == InputConstants.KEY_END) value = focusedSlider.max;
        else return false;
        module.set(focusedSlider, value);
        module.save();
        return true;
    }

    private float fraction(Slider slider) {
        return (module.value(slider) - slider.min) / (float) (slider.max - slider.min);
    }

    private static float weatherX(Weather option) {
        return LEFT + (option == Weather.WORLD ? 0 : 80 + (option.ordinal() - 1) * 57);
    }

    private static float weatherWidth(Weather option) {
        return option == Weather.WORLD ? 74 : 53;
    }

    private static float row(Slider slider) {
        return switch (slider) {
            case TIME -> 106;
            case DENSITY -> 179;
            case HEIGHT -> 212;
        };
    }
}
