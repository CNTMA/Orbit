package dev.orbitvisual.gui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.orbitvisual.module.WetWorldModule;
import dev.orbitvisual.module.WetWorldModule.Slider;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.util.Mth;

import static dev.orbitvisual.gui.AtlasFont.MEDIUM;
import static dev.orbitvisual.gui.AtlasFont.REGULAR;
import static dev.orbitvisual.gui.ClickGui.inside;

final class WetWorldSettings implements ModuleSettings {
    private static final float LEFT = 13;
    private static final float WIDTH = 304;
    private static final float TRACK_X = LEFT + 12;
    private static final float TRACK_WIDTH = WIDTH - 24;
    private static final float ROW_HEIGHT = 29;

    private enum Row {
        ONLY_RAIN("Только в дождь", 11),
        WETNESS(Slider.WETNESS, 83),
        DARKENING(Slider.DARKENING, 114),
        REFLECTION(Slider.REFLECTION, 145),
        ROUGHNESS(Slider.ROUGHNESS, 176),
        PUDDLES(Slider.PUDDLES, 248),
        RIPPLES("Рябь от капель", 280),
        RIPPLE_SPEED(Slider.RIPPLE_SPEED, 312);

        final Slider slider;
        final String label;
        final float y;

        Row(String label, float y) {
            this.slider = null;
            this.label = label;
            this.y = y;
        }

        Row(Slider slider, float y) {
            this.slider = slider;
            this.label = slider.label;
            this.y = y;
        }
    }

    private static final Row[] ROWS = Row.values();
    private final WetWorldModule module;
    private final float[] positions = new float[ROWS.length];
    private Row focused;
    private boolean dragging;

    WetWorldSettings(WetWorldModule module) {
        this.module = module;
        for (Row row : ROWS) positions[row.ordinal()] = fraction(row);
    }

    @Override public float height() { return 356; }

    @Override public void advance(float seconds) {
        for (Row row : ROWS) {
            int i = row.ordinal();
            float value = fraction(row);
            positions[i] = dragging && focused == row ? value : Motion.approach(positions[i], value, seconds, 23);
        }
    }

    @Override public void draw(OrbitGraphics g, float x, float y, float mx, float my) {
        g.controlGlass(x + LEFT, y + 9, WIDTH, 34);
        g.controlGlass(x + LEFT, y + 51, WIDTH, 157);
        MEDIUM.draw(g, "Мокрая поверхность", x + TRACK_X, y + 67, 14, 0xffeff5f5);
        g.controlGlass(x + LEFT, y + 216, WIDTH, 130);
        MEDIUM.draw(g, "Лужи", x + TRACK_X, y + 232, 14, 0xffeff5f5);

        for (Row row : ROWS) {
            float top = y + row.y;
            boolean hovered = inside(mx, my, x + LEFT, top, WIDTH, ROW_HEIGHT);
            if (row == focused || hovered) {
                g.round(x + LEFT + 3, top, WIDTH - 6, ROW_HEIGHT, 6, g.accent(row == focused ? 46 : 20));
            }
            float fill = positions[row.ordinal()];
            if (row.slider == null) {
                MEDIUM.draw(g, row.label, x + TRACK_X, top + 14, 14, 0xffe6efef);
                g.toggle(x + LEFT + WIDTH - 45, top + 6, fill);
            } else {
                float track = x + TRACK_X;
                String value = module.value(row.slider) + "%";
                REGULAR.draw(g, row.label, track, top + 6, 13, 0xd7e9efee);
                MEDIUM.draw(g, value, track + TRACK_WIDTH - MEDIUM.width(value, 13), top + 6, 13, g.accentLight(0.25f));
                g.round(track, top + 19, TRACK_WIDTH, 3, 1.5f, g.surface(185));
                g.round(track, top + 19, fill * TRACK_WIDTH, 3, 1.5f, g.accent());
                g.round(track + fill * TRACK_WIDTH - 4, top + 16.5f, 8, 8, 4, g.accentLight(0.7f));
            }
        }
    }

    @Override public boolean click(float x, float y, boolean select) {
        blur();
        for (Row row : ROWS) {
            if (!inside(x, y, LEFT, row.y, WIDTH, ROW_HEIGHT)) continue;
            focused = row;
            if (row.slider == null) toggle(row);
            else {
                dragging = true;
                drag(x, y);
            }
            return true;
        }
        return false;
    }

    @Override public boolean drag(float x, float y) {
        if (!dragging) return false;
        float fraction = Mth.clamp((x - TRACK_X) / TRACK_WIDTH, 0, 1);
        module.set(focused.slider, Math.round(fraction * focused.slider.max));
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
        if (event.isCycleFocus() || event.isDown() || event.isUp()) {
            release();
            int step = event.isUp() || event.isCycleFocus() && event.hasShiftDown() ? -1 : 1;
            int start = focused != null ? focused.ordinal() : step > 0 ? -1 : ROWS.length;
            focused = ROWS[Math.floorMod(start + step, ROWS.length)];
            return true;
        }
        if (focused == null) return false;
        if (focused.slider == null) {
            if (!event.isSelection()) return false;
            toggle(focused);
            return true;
        }
        Slider slider = focused.slider;
        int value = module.value(slider);
        int step = event.hasShiftDown() ? 5 : 1;
        if (event.isLeft()) value -= step;
        else if (event.isRight()) value += step;
        else if (event.key() == InputConstants.KEY_HOME) value = 0;
        else if (event.key() == InputConstants.KEY_END) value = slider.max;
        else return false;
        module.set(slider, value);
        module.save();
        return true;
    }

    private void toggle(Row row) {
        if (row == Row.ONLY_RAIN) module.toggleOnlyRain();
        else module.toggleRipples();
    }

    private float fraction(Row row) {
        if (row == Row.ONLY_RAIN) return module.onlyRain() ? 1 : 0;
        if (row == Row.RIPPLES) return module.ripples() ? 1 : 0;
        return module.value(row.slider) / (float) row.slider.max;
    }
}
