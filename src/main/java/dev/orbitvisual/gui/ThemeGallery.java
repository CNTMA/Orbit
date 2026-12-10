package dev.orbitvisual.gui;

import dev.orbitvisual.module.ThemeModule;
import dev.orbitvisual.module.ThemeModule.Preset;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;

import static dev.orbitvisual.gui.AtlasFont.MEDIUM;
import static dev.orbitvisual.gui.ClickGui.inside;

final class ThemeGallery {
    private static final float FIRST_X = 276;
    private static final float STEP = 134;
    private static final float CENTER_Y = 273;
    private static final float RADIUS = 45;
    private final ThemeModule theme;
    private final float[] hover = new float[Preset.values().length];
    private final float[] selected = new float[Preset.values().length];

    ThemeGallery(ThemeModule theme) {
        this.theme = theme;
        selected[theme.selected().ordinal()] = 1;
    }

    void draw(OrbitGraphics g, float mx, float my, float seconds) {
        for (Preset preset : Preset.values()) {
            int index = preset.ordinal();
            float cx = center(preset);
            hover[index] = Motion.approach(hover[index], hit(preset, mx, my) ? 1 : 0, seconds, 18);
            selected[index] = Motion.approach(selected[index], theme.selected() == preset ? 1 : 0, seconds, 17);
            float radius = RADIUS + hover[index] * 4;
            float outline = Math.max(hover[index] * 0.4f, selected[index]);
            if (outline > 0) {
                float ring = radius + 5;
                g.round(cx - ring, CENTER_Y - ring, ring * 2, ring * 2, ring, ARGB.color(Math.round(240 * outline), preset.accent));
                float gap = radius + 3;
                g.round(cx - gap, CENTER_Y - gap, gap * 2, gap * 2, gap, ARGB.color(255, preset.glass));
            }
            g.themeSwatch(cx - radius, CENTER_Y - radius, radius * 2, preset);
            int name = ARGB.srgbLerp(selected[index], 0xffe6edf4, ARGB.color(255, preset.accent));
            MEDIUM.centered(g, preset.label, cx, CENTER_Y + 72, 16, name);
        }
    }

    boolean click(float x, float y) {
        for (Preset preset : Preset.values()) {
            if (!hit(preset, x, y)) continue;
            theme.select(preset);
            return true;
        }
        return false;
    }

    private static boolean hit(Preset preset, float x, float y) {
        float cx = center(preset);
        return Mth.square(x - cx) + Mth.square(y - CENTER_Y) <= Mth.square(RADIUS + 5)
                || inside(x, y, cx - 59, CENTER_Y + 58, 118, 27);
    }

    private static float center(Preset preset) { return FIRST_X + preset.ordinal() * STEP; }
}
