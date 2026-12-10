package dev.orbitvisual.gui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.orbitvisual.module.ShaderSkyModule;
import dev.orbitvisual.module.ShaderSkyModule.Preset;
import dev.orbitvisual.module.ShaderSkyModule.Slider;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;

import static dev.orbitvisual.gui.AtlasFont.MEDIUM;
import static dev.orbitvisual.gui.AtlasFont.REGULAR;
import static dev.orbitvisual.gui.ClickGui.inside;

final class ShaderSkySettings implements ModuleSettings {
    private static final float LEFT = 13;
    private static final float WIDTH = 304;
    private static final float COLUMN_WIDTH = 148;
    private static final float COLUMN_STEP = 156;
    private static final float TOGGLES_Y = 17 + ((Preset.values().length + 1) / 2) * 34;
    private static final float TRACK_X = LEFT + 12;
    private static final float TRACK_WIDTH = WIDTH - 24;
    private final ShaderSkyModule module;
    private final float[] selected = new float[Preset.values().length];
    private final float[] fills = new float[Slider.values().length];
    private float animationAmount, celestialAmount;
    private Slider focused;
    private boolean dragging;

    ShaderSkySettings(ShaderSkyModule module) {
        this.module = module;
        selected[module.preset().ordinal()] = 1;
        for (Slider slider : Slider.values()) fills[slider.ordinal()] = fraction(slider);
        animationAmount = module.animated() ? 1 : 0;
        celestialAmount = module.celestial() ? 1 : 0;
    }

    @Override public float height() { return TOGGLES_Y + 291; }

    @Override public void advance(float seconds) {
        for (Preset preset : Preset.values()) {
            int i = preset.ordinal();
            selected[i] = Motion.approach(selected[i], module.preset() == preset ? 1 : 0, seconds, 21);
        }
        for (Slider slider : Slider.values()) {
            int i = slider.ordinal();
            float value = fraction(slider);
            fills[i] = dragging && focused == slider ? value : Motion.approach(fills[i], value, seconds, 23);
        }
        animationAmount = Motion.approach(animationAmount, module.animated() ? 1 : 0, seconds, 19);
        celestialAmount = Motion.approach(celestialAmount, module.celestial() ? 1 : 0, seconds, 19);
    }

    @Override public void draw(OrbitGraphics g, float x, float y, float mx, float my) {
        for (Preset preset : Preset.values()) {
            float left = x + presetX(preset);
            float top = y + presetY(preset);
            float active = selected[preset.ordinal()];
            boolean hovered = inside(mx, my, left, top, COLUMN_WIDTH, 30);
            g.controlGlass(left, top, COLUMN_WIDTH, 30);
            g.round(left + 1, top + 1, COLUMN_WIDTH - 2, 28, 7, g.accent(Math.round(active * 62 + (hovered ? 18 : 0))));
            g.roundGradient(left + 8, top + 5, 28, 20, 5, preset.zenith, preset.horizon);
            MEDIUM.draw(g, preset.label, left + 44, top + 15, 13, ARGB.srgbLerp(active, 0xffe2e9f1, g.accentLight(0.3f)));
            if (active > 0.01f) {
                int ink = g.accent(Math.round(255 * active));
                g.line(left + 130, top + 15, left + 133, top + 18, 1.6f, ink);
                g.line(left + 133, top + 18, left + 140, top + 10, 1.6f, ink);
            }
        }
        toggle(g, x + LEFT, y + TOGGLES_Y, "Анимация", animationAmount);
        toggle(g, x + LEFT + COLUMN_STEP, y + TOGGLES_Y, "Светила", celestialAmount);
        for (Slider slider : Slider.values()) {
            float top = y + sliderY(slider);
            float track = x + TRACK_X;
            boolean available = available(slider);
            String label = available ? slider.label : "Звёзды (недоступно в этом небе)";
            String value = module.value(slider) + (slider == Slider.ANGLE ? "°" : "%");
            g.controlGlass(x + LEFT, top - 3, WIDTH, 30);
            int muted = 0xffa4b0ba;
            REGULAR.draw(g, label, track, top + 6, 13, available ? 0xffdce7ed : muted);
            MEDIUM.draw(g, value, track + TRACK_WIDTH - MEDIUM.width(value, 13), top + 6, 13, available ? g.accentLight(0.25f) : muted);
            float fill = fills[slider.ordinal()] * TRACK_WIDTH;
            g.round(track, top + 20, TRACK_WIDTH, 2.5f, 1.25f, g.surface(focused == slider ? 225 : 180));
            g.round(track, top + 20, fill, 2.5f, 1.25f, available ? g.accent() : 0x888e9ba8);
            g.round(track + fill - 4, top + 17.25f, 8, 8, 4, available ? g.accentLight(0.7f) : muted);
        }
    }

    private static void toggle(OrbitGraphics g, float x, float y, String label, float value) {
        g.controlGlass(x, y, COLUMN_WIDTH, 30);
        MEDIUM.draw(g, label, x + 10, y + 15, 13, 0xffeff5f5);
        g.toggle(x + COLUMN_WIDTH - 42, y + 7, value);
    }

    @Override public boolean click(float x, float y, boolean select) {
        blur();
        for (Preset preset : Preset.values()) {
            if (inside(x, y, presetX(preset), presetY(preset), COLUMN_WIDTH, 30)) {
                module.setPreset(preset);
                return true;
            }
        }
        if (inside(x, y, LEFT, TOGGLES_Y, COLUMN_WIDTH, 30)) {
            module.toggleAnimated();
            return true;
        }
        if (inside(x, y, LEFT + COLUMN_STEP, TOGGLES_Y, COLUMN_WIDTH, 30)) {
            module.toggleCelestial();
            return true;
        }
        for (Slider slider : Slider.values()) {
            if (inside(x, y, LEFT, sliderY(slider) - 3, WIDTH, 30)) {
                if (!available(slider)) return true;
                focused = slider;
                dragging = true;
                return drag(x, y);
            }
        }
        return false;
    }

    @Override public boolean drag(float x, float y) {
        if (!dragging || focused == null || !available(focused)) return false;
        module.set(focused, Math.round(Mth.clamp((x - TRACK_X) / TRACK_WIDTH, 0, 1) * focused.max));
        return true;
    }

    @Override public boolean release() {
        if (!dragging) return false;
        dragging = false;
        module.save();
        return true;
    }

    @Override public void blur() {
        release();
        focused = null;
    }

    @Override public boolean keyPressed(KeyEvent event) {
        if (focused == null || !available(focused)) return false;
        int value = module.value(focused);
        if (event.isLeft()) value--;
        else if (event.isRight()) value++;
        else if (event.key() == InputConstants.KEY_HOME) value = 0;
        else if (event.key() == InputConstants.KEY_END) value = focused.max;
        else return false;
        module.set(focused, value);
        module.save();
        return true;
    }

    private float fraction(Slider slider) { return module.value(slider) / (float) slider.max; }
    private boolean available(Slider slider) {
        return slider != Slider.STARS || module.preset().hasStars();
    }
    private static float presetX(Preset preset) { return LEFT + preset.ordinal() % 2 * COLUMN_STEP; }
    private static float presetY(Preset preset) { return 12 + preset.ordinal() / 2 * 34; }
    private static float sliderY(Slider slider) { return TOGGLES_Y + 39 + slider.ordinal() * 32; }
}
