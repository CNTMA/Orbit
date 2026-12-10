package dev.orbitvisual.gui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.orbitvisual.module.JumCirclesModule;
import dev.orbitvisual.module.JumCirclesModule.Slider;
import net.minecraft.client.gui.Font;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.util.Mth;

import static dev.orbitvisual.gui.AtlasFont.MEDIUM;
import static dev.orbitvisual.gui.AtlasFont.REGULAR;
import static dev.orbitvisual.gui.ClickGui.inside;

final class JumCirclesSettings implements ModuleSettings {
    private static final Slider[] ROWS = {Slider.RADIUS, Slider.SPEED, Slider.RINGS,
            Slider.WIDTH, Slider.RELIEF, Slider.GLOW, Slider.OPACITY};
    private static final int LEFT = 13, WIDTH = 304, TRACK_X = 25, TRACK_WIDTH = 280, ROW_HEIGHT = 31;
    private static final int APPEARANCE_Y = 147, COLOR_Y = 319;
    private final JumCirclesModule module;
    private final ColorSetting color;
    private final float[] fills = new float[ROWS.length];
    private int focused = -1;
    private boolean dragging;

    JumCirclesSettings(JumCirclesModule module, Font font) {
        this.module = module;
        color = new ColorSetting(font, "Цвет волны", COLOR_Y, module::color, module::renderedColor, module::setColor, module::save);
        for (int i = 0; i < ROWS.length; i++) fills[i] = fraction(ROWS[i]);
    }

    @Override public ColorSetting color() { return color; }
    @Override public float height() { return COLOR_Y + 47; }

    @Override public void advance(float seconds) {
        for (int i = 0; i < ROWS.length; i++) {
            float target = fraction(ROWS[i]);
            fills[i] = dragging && i == focused ? target : Motion.approach(fills[i], target, seconds, 23);
        }
        color.advance(seconds);
    }

    @Override public void draw(OrbitGraphics g, float x, float y, float mx, float my) {
        g.controlGlass(x + LEFT, y + 9, WIDTH, 129);
        MEDIUM.draw(g, "Волна", x + TRACK_X, y + 24, 14, 0xffeff5f5);
        g.controlGlass(x + LEFT, y + APPEARANCE_Y, WIDTH, 163);
        MEDIUM.draw(g, "Контур", x + TRACK_X, y + APPEARANCE_Y + 15, 14, 0xffeff5f5);
        for (int i = 0; i < ROWS.length; i++) {
            Slider slider = ROWS[i];
            float row = y + rowY(i), track = x + TRACK_X;
            if (i == focused || inside(mx, my, x + LEFT, row, WIDTH, ROW_HEIGHT)) {
                g.round(x + LEFT + 3, row, WIDTH - 6, 30, 7, g.accent(i == focused ? 40 : 20));
            }
            String value = slider.format(module.value(slider));
            REGULAR.draw(g, slider.label, track, row + 8, 13, 0xffdce7ed);
            MEDIUM.draw(g, value, track + TRACK_WIDTH - MEDIUM.width(value, 13), row + 8, 13, g.accentLight(.28f));
            float fill = fills[i] * TRACK_WIDTH;
            g.round(track, row + 21, TRACK_WIDTH, 3, 1.5f, g.surface(185));
            g.round(track, row + 21, fill, 3, 1.5f, g.accent());
            g.round(track + fill - 4, row + 18.5f, 8, 8, 4, g.accentLight(.65f));
        }
        color.draw(g, x, y);
    }

    @Override public boolean click(float x, float y, boolean select) {
        if (color.click(x, y, select)) {
            focused = -1;
            return true;
        }
        blur();
        for (int i = 0; i < ROWS.length; i++) {
            if (!inside(x, y, LEFT, rowY(i), WIDTH, ROW_HEIGHT)) continue;
            focused = i;
            dragging = true;
            return drag(x, y);
        }
        return false;
    }

    @Override public boolean drag(float x, float y) {
        if (color.drag(x, y)) return true;
        if (!dragging || focused < 0) return false;
        Slider slider = ROWS[focused];
        float amount = Mth.clamp((x - TRACK_X) / TRACK_WIDTH, 0, 1);
        module.set(slider, slider.min + Math.round(amount * (slider.max - slider.min)));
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
        release();
        focused = -1;
        color.close();
    }

    @Override public boolean keyPressed(KeyEvent event) {
        if (color.keyPressed(event)) return true;
        if (color.capturesInput()) return false;
        if (event.isCycleFocus() || event.isDown() || event.isUp()) {
            release();
            int step = event.isUp() || event.isCycleFocus() && event.hasShiftDown() ? -1 : 1;
            int start = focused < 0 && step < 0 ? 0 : focused;
            focused = Math.floorMod(start + step, ROWS.length);
            return true;
        }
        if (focused < 0) return false;
        Slider slider = ROWS[focused];
        int value = module.value(slider), step = event.hasShiftDown() ? 5 : 1;
        if (event.isLeft()) value -= step;
        else if (event.isRight()) value += step;
        else if (event.key() == InputConstants.KEY_HOME) value = slider.min;
        else if (event.key() == InputConstants.KEY_END) value = slider.max;
        else return false;
        module.set(slider, value);
        module.save();
        return true;
    }

    private static int rowY(int row) { return row < 3 ? 39 + row * ROW_HEIGHT : APPEARANCE_Y + 31 + (row - 3) * ROW_HEIGHT; }
    private float fraction(Slider slider) { return (module.value(slider) - slider.min) / (float) (slider.max - slider.min); }
}
