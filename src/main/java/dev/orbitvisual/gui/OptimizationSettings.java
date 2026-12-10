package dev.orbitvisual.gui;

import com.mojang.blaze3d.platform.InputConstants;
import sky.core.Optimization;
import dev.orbitvisual.module.OptimizationModule;
import dev.orbitvisual.module.OptimizationModule.Mode;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.util.Mth;

import static dev.orbitvisual.gui.AtlasFont.MEDIUM;
import static dev.orbitvisual.gui.AtlasFont.REGULAR;
import static dev.orbitvisual.gui.ClickGui.inside;
import static dev.orbitvisual.module.OptimizationModule.*;

final class OptimizationSettings implements ModuleSettings {
    private static final float LEFT = 13, WIDTH = 304, TRACK_X = 25, TRACK_WIDTH = 280;
    private static final int AUTO_Y = 16, HZ_Y = 55;
    private static final Optimization SOURCE = Optimization.INSTANCE;
    private static final Mode[] MODES = Mode.values();
    private static final int TEXT = 0xffe6eef3;
    private enum Control { AUTO, HZ, MIN, MODE }
    private static final Control[] CONTROLS = Control.values();
    private final OptimizationModule module;
    private Control focused;
    private boolean dragging;
    private float auto, hz, min;
    private final float[] selection = new float[MODES.length];

    OptimizationSettings(OptimizationModule module) {
        this.module = module;
        auto = module.autoDetect() ? 1 : 0;
        hz = hzFraction();
        min = minFraction();
        selection[module.mode().ordinal()] = 1;
    }

    private int minimumY() { return SOURCE.monitorHz.isVisible() ? HZ_Y + 39 : HZ_Y; }
    private int modeY() { return minimumY() + 78; }
    @Override public float height() { return modeY() + 52; }

    @Override public void advance(float seconds) {
        if (focused == Control.HZ && module.autoDetect()) {
            release();
            focused = Control.AUTO;
        }
        auto = Motion.approach(auto, module.autoDetect() ? 1 : 0, seconds, 20);
        hz = dragging && focused == Control.HZ ? hzFraction() : Motion.approach(hz, hzFraction(), seconds, 24);
        min = dragging && focused == Control.MIN ? minFraction() : Motion.approach(min, minFraction(), seconds, 24);
        for (Mode mode : MODES) {
            int i = mode.ordinal();
            selection[i] = Motion.approach(selection[i], module.mode() == mode ? 1 : 0, seconds, 20);
        }
    }

    @Override public void draw(OrbitGraphics g, float x, float y, float mx, float my) {
        g.controlGlass(x + LEFT, y + 9, WIDTH, minimumY() + 31);
        highlight(g, x, y + AUTO_Y, mx, my, Control.AUTO);
        MEDIUM.draw(g, SOURCE.autoDetect.getName(), x + TRACK_X, y + AUTO_Y + 16, 14, TEXT);
        g.toggle(x + 271, y + AUTO_Y + 8, auto);
        if (SOURCE.monitorHz.isVisible()) {
            slider(g, x, y + HZ_Y, mx, my, Control.HZ, SOURCE.monitorHz.getName(), module.monitorHz() + " Гц", hz);
        }
        slider(g, x, y + minimumY(), mx, my, Control.MIN, SOURCE.minFps.getName(), module.minFps() + " FPS", min);
        float buttons = y + modeY();
        g.controlGlass(x + LEFT, buttons - 31, WIDTH, 72);
        MEDIUM.draw(g, SOURCE.mode.getName(), x + TRACK_X, buttons - 15, 14, TEXT);
        modeButton(g, x + TRACK_X, buttons, 160, Mode.PERFORMANCE, mx, my);
        modeButton(g, x + 191, buttons, 114, Mode.SMOOTH, mx, my);
    }

    private void highlight(OrbitGraphics g, float x, float top, float mx, float my, Control control) {
        boolean hovered = inside(mx, my, x + LEFT, top, WIDTH, 33);
        if (hovered || focused == control) g.round(x + LEFT + 3, top, WIDTH - 6, 33, 6, g.accent(focused == control ? 41 : 19));
    }

    private void slider(OrbitGraphics g, float x, float top, float mx, float my, Control control, String label,
                        String value, float fraction) {
        highlight(g, x, top, mx, my, control);
        float track = x + TRACK_X;
        REGULAR.draw(g, label, track, top + 8, 13, TEXT);
        MEDIUM.draw(g, value, track + TRACK_WIDTH - MEDIUM.width(value, 13), top + 8, 13, g.accentLight(.32f));
        float fill = TRACK_WIDTH * fraction;
        g.round(track, top + 23, TRACK_WIDTH, 3, 1.5f, g.surface(190));
        g.round(track, top + 23, fill, 3, 1.5f, g.accent());
        g.round(track + fill - 4, top + 20.5f, 8, 8, 4, g.accentLight(.7f));
    }

    private void modeButton(OrbitGraphics g, float x, float y, float width, Mode mode, float mx, float my) {
        boolean hovered = inside(mx, my, x, y, width, 30);
        boolean selected = module.mode() == mode;
        int alpha = Math.round(78 * selection[mode.ordinal()]) + (hovered || selected && focused == Control.MODE ? 38 : 10);
        g.round(x, y, width, 30, 7, g.accent(alpha));
        MEDIUM.centered(g, mode.label, x + width / 2, y + 15, 13, selected ? g.accentLight(.44f) : TEXT);
    }

    @Override public boolean click(float x, float y, boolean select) {
        blur();
        Mode mode = null;
        if (inside(x, y, TRACK_X, modeY(), 160, 30)) mode = Mode.PERFORMANCE;
        else if (inside(x, y, 191, modeY(), 114, 30)) mode = Mode.SMOOTH;
        if (mode != null) {
            focused = Control.MODE;
            module.setMode(mode);
            return true;
        }
        if (inside(x, y, LEFT, AUTO_Y, WIDTH, 33)) {
            focused = Control.AUTO;
            module.toggleAutoDetect();
            return true;
        }
        if (SOURCE.monitorHz.isVisible() && inside(x, y, LEFT, HZ_Y, WIDTH, 33)) {
            focused = Control.HZ;
        } else if (inside(x, y, LEFT, minimumY(), WIDTH, 33)) {
            focused = Control.MIN;
        } else return false;
        dragging = true;
        return drag(x, y);
    }

    @Override public boolean drag(float x, float y) {
        if (!dragging) return false;
        float amount = Mth.clamp((x - TRACK_X) / TRACK_WIDTH, 0, 1);
        if (focused == Control.HZ && !module.autoDetect()) module.setMonitorHz(Math.round(Mth.lerp(amount, (float) MIN_HZ, MAX_HZ)));
        else if (focused == Control.MIN) module.setMinFps(Math.round(Mth.lerp(amount, (float) MIN_FPS, MAX_FPS)));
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
            int current = focused != null ? focused.ordinal() : step > 0 ? -1 : 0;
            do {
                current = Math.floorMod(current + step, CONTROLS.length);
                focused = CONTROLS[current];
            } while (focused == Control.HZ && !SOURCE.monitorHz.isVisible());
            return true;
        }
        if (focused == Control.AUTO && event.isSelection()) {
            module.toggleAutoDetect();
            return true;
        }
        if (focused == Control.MODE) {
            if (event.key() == InputConstants.KEY_HOME) module.setMode(Mode.PERFORMANCE);
            else if (event.key() == InputConstants.KEY_END) module.setMode(Mode.SMOOTH);
            else if (event.isLeft() || event.isRight() || event.isSelection()) {
                int next = module.mode().ordinal() + (event.isLeft() ? -1 : 1);
                module.setMode(MODES[Math.floorMod(next, MODES.length)]);
            }
            else return false;
            return true;
        }
        boolean manualHz = focused == Control.HZ && !module.autoDetect();
        if (!manualHz && focused != Control.MIN) return false;
        int value = manualHz ? module.monitorHz() : module.minFps();
        int step = event.hasShiftDown() ? 5 : 1;
        if (event.isLeft()) value -= step;
        else if (event.isRight()) value += step;
        else if (event.key() == InputConstants.KEY_HOME) value = manualHz ? MIN_HZ : MIN_FPS;
        else if (event.key() == InputConstants.KEY_END) value = manualHz ? MAX_HZ : MAX_FPS;
        else return false;
        if (manualHz) module.setMonitorHz(value);
        else module.setMinFps(value);
        module.save();
        return true;
    }

    private float hzFraction() { return (module.monitorHz() - MIN_HZ) / (float) (MAX_HZ - MIN_HZ); }
    private float minFraction() { return (module.minFps() - MIN_FPS) / (float) (MAX_FPS - MIN_FPS); }
}
