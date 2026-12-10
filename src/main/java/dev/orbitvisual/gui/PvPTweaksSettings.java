package dev.orbitvisual.gui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.orbitvisual.module.PvPTweaksModule;
import dev.orbitvisual.module.PvPTweaksModule.Option;
import net.minecraft.client.input.KeyEvent;

import static dev.orbitvisual.gui.AtlasFont.MEDIUM;
import static dev.orbitvisual.gui.ClickGui.inside;

final class PvPTweaksSettings implements ModuleSettings {
    private static final Option[] OPTIONS = Option.values();
    private static final int FIRST_Y = 33, STEP = 34;
    private final PvPTweaksModule module;
    private final float[] switches = new float[OPTIONS.length];
    private int focused = -1;

    PvPTweaksSettings(PvPTweaksModule module) {
        this.module = module;
        for (Option option : OPTIONS) switches[option.ordinal()] = module.hidden(option) ? 1 : 0;
    }

    @Override public float height() { return FIRST_Y + OPTIONS.length * STEP + 10; }

    @Override public void advance(float seconds) {
        for (Option option : OPTIONS) {
            int i = option.ordinal();
            switches[i] = Motion.approach(switches[i], module.hidden(option) ? 1 : 0, seconds, 23);
        }
    }

    @Override public void draw(OrbitGraphics g, float x, float y, float mx, float my) {
        g.controlGlass(x + 13, y + 9, 304, height() - 18);
        MEDIUM.draw(g, "Скрывать эффекты", x + 25, y + 24, 14, 0xffeff5f5);
        for (int i = 0; i < OPTIONS.length; i++) {
            float top = y + FIRST_Y + i * STEP;
            if (i == focused || inside(mx, my, x + 17, top, 296, STEP)) {
                g.round(x + 17, top + 1, 296, STEP - 2, 7, g.accent(i == focused ? 38 : 20));
            }
            MEDIUM.draw(g, OPTIONS[i].label, x + 25, top + STEP / 2f, 14, 0xffe6eef3);
            g.toggle(x + 273, top + (STEP - 16) / 2f, switches[i]);
        }
    }

    @Override public boolean click(float x, float y, boolean select) {
        if (!inside(x, y, 17, FIRST_Y, 296, OPTIONS.length * STEP)) return false;
        focused = (int) (y - FIRST_Y) / STEP;
        module.toggle(OPTIONS[focused]);
        return true;
    }

    @Override public boolean keyPressed(KeyEvent event) {
        if (event.isUp() || event.isDown() || event.isCycleFocus()) {
            int step = event.isUp() || event.isCycleFocus() && event.hasShiftDown() ? -1 : 1;
            focused = Math.floorMod((focused == -1 && step < 0 ? 0 : focused) + step, OPTIONS.length);
            return true;
        }
        if (focused == -1) return false;
        Option option = OPTIONS[focused];
        if (event.isConfirmation() || event.key() == InputConstants.KEY_SPACE) module.toggle(option);
        else if (event.isLeft() || event.isRight()) module.setHidden(option, event.isRight());
        else return false;
        return true;
    }

    @Override public void blur() { focused = -1; }
}
