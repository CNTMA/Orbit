package dev.orbitvisual.gui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.orbitvisual.module.SliderModule;
import dev.orbitvisual.module.SliderModule.Slider;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.util.Mth;

import static dev.orbitvisual.gui.AtlasFont.MEDIUM;
import static dev.orbitvisual.gui.AtlasFont.REGULAR;
import static dev.orbitvisual.gui.ClickGui.inside;

class SliderSettings implements ModuleSettings {
    private static final int TRACK_X = 26, TRACK_WIDTH = 278, STEP = 35;
    private final SliderModule module;
    private final int[] rows;
    private final float[] fills;
    private final int height;
    private int focused = -1;
    private boolean dragging;

    SliderSettings(SliderModule module) {
        this(module, 0);
    }

    SliderSettings(SliderModule module, int headerHeight) {
        this.module = module;
        rows = new int[module.sliders().size()];
        fills = new float[rows.length];
        int top = 9 + headerHeight;
        for (int i = 0; i < rows.length; i++) {
            if (startsGroup(i)) top += (i == 0 ? 32 : 46);
            rows[i] = top;
            fills[i] = fraction(i, module.value(i));
            top += STEP;
        }
        height = top + 13;
    }

    private boolean startsGroup(int i) {
        return i == 0 || !module.sliders().get(i).group().equals(module.sliders().get(i - 1).group());
    }
    private float fraction(int i, int value) {
        Slider s = module.sliders().get(i);
        return Mth.clamp((value - s.min()) / (float)(s.max() - s.min()), 0f, 1f);
    }
    @Override public float height() { return height; }
    @Override public void advance(float seconds) {
        for (int i = 0; i < rows.length; i++) {
            float value = fraction(i, module.value(i));
            fills[i] = dragging && i == focused ? value : Motion.approach(fills[i], value, seconds, 24);
        }
    }

    @Override public void draw(OrbitGraphics g, float x, float y, float mx, float my) {
        for (int i = 0; i < rows.length; i++) {
            var s = module.sliders().get(i);
            float row = y + rows[i];
            if (startsGroup(i)) {
                int end = i + 1;
                while (end < rows.length && !startsGroup(end)) end++;
                g.controlGlass(x + 13, row - 32, 304, 36 + STEP * (end - i));
                MEDIUM.draw(g, s.group(), x + TRACK_X, row - 15, 15, 0xffeff5f5);
                boolean hover = inside(mx, my, x + 250, row - 28, 57, 25);
                g.round(x + 250, row - 25, 57, 19, 6, hover ? g.accent(70) : g.surface(110));
                REGULAR.centered(g, "Сброс", x + 278, row - 15, 11, 0xffd5e0e5);
            }
            if (focused == i || inside(mx, my, x + 16, row, 298, STEP))
                g.round(x + 16, row + 1, 298, STEP - 2, 6, g.accent(24));
            int amount = module.value(i);
            String value = (s.min() < 0 && amount > 0 ? "+" : "") + amount + s.unit();
            REGULAR.draw(g, s.label(), x + TRACK_X, row + 9, 13, 0xffdee8ed);
            MEDIUM.draw(g, value, x + TRACK_X + TRACK_WIDTH - MEDIUM.width(value, 13), row + 9, 13, g.accentLight(.38f));
            float start = x + TRACK_X, zero = start + TRACK_WIDTH * fraction(i, 0), thumb = start + TRACK_WIDTH * fills[i];
            g.round(start, row + 23, TRACK_WIDTH, 3, 1.5f, g.surface(185));
            if (Math.abs(thumb - zero) > .1f)
                g.round(Math.min(zero, thumb), row + 23, Math.abs(thumb - zero), 3, 1.5f, g.accent());
            g.round(thumb - 4, row + 20.5f, 8, 8, 4, g.accentLight(.65f));
        }
    }

    @Override public boolean click(float x, float y, boolean select) {
        release();
        for (int i = 0; i < rows.length; i++) {
            if (startsGroup(i) && inside(x, y, 250, rows[i] - 28, 57, 25)) {
                int j = i;
                do {
                    module.set(j, module.sliders().get(j).initial());
                    j++;
                } while (j < rows.length && !startsGroup(j));
                module.save();
                return true;
            }
            if (inside(x, y, 13, rows[i], 304, STEP)) {
                focused = i;
                dragging = true;
                return drag(x, y);
            }
        }
        return false;
    }
    @Override public boolean drag(float x, float y) {
        if (!dragging) return false;
        var s = module.sliders().get(focused);
        module.set(focused, s.min() + Math.round((s.max() - s.min()) * Mth.clamp((x - TRACK_X) / TRACK_WIDTH, 0f, 1f)));
        return true;
    }
    @Override public boolean release() {
        if (!dragging) return false;
        dragging = false;
        module.save();
        return true;
    }
    @Override public void blur() { release(); focused = -1; }
    @Override public boolean keyPressed(KeyEvent event) {
        if (event.isUp() || event.isDown() || event.isCycleFocus()) {
            release();
            boolean up = event.isUp() || event.isCycleFocus() && event.hasShiftDown();
            focused = Math.floorMod((focused < 0 && up ? 0 : focused) + (up ? -1 : 1), rows.length);
            return true;
        }
        if (focused < 0) return false;
        var s = module.sliders().get(focused);
        int step = event.hasShiftDown() ? 5 : 1;
        int next = module.value(focused);
        if (event.isLeft()) next -= step;
        else if (event.isRight()) next += step;
        else if (event.key() == InputConstants.KEY_HOME) next = s.initial();
        else if (event.key() == InputConstants.KEY_END) next = s.max();
        else return false;
        module.set(focused, next);
        module.save();
        return true;
    }
}
