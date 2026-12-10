package dev.orbitvisual.gui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.orbitvisual.module.HoldMyItemsModule;
import dev.orbitvisual.module.HoldMyItemsModule.Offset;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.util.Mth;

import static dev.orbitvisual.gui.AtlasFont.MEDIUM;
import static dev.orbitvisual.gui.AtlasFont.REGULAR;
import static dev.orbitvisual.gui.ClickGui.inside;

final class HoldMyItemsSettings implements ModuleSettings {
    private static final Offset[] AXES = Offset.values();
    private static final int LEFT = 13, WIDTH = 304, TRACK_X = 25, TRACK = 280;
    private final HoldMyItemsModule module;
    private Offset focused;
    private boolean dragging;
    private float models;

    HoldMyItemsSettings(HoldMyItemsModule module) {
        this.module = module;
        models = module.models() ? 1 : 0;
    }

    @Override public float height() { return 188; }

    @Override public void advance(float seconds) {
        models = Motion.approach(models, module.models() ? 1 : 0, seconds, 20);
    }

    @Override public void draw(OrbitGraphics g, float x, float y, float mx, float my) {
        g.controlGlass(x + LEFT, y + 9, WIDTH, 129);
        MEDIUM.draw(g, "Положение рук", x + TRACK_X, y + 24, 14, 0xffeff5f5);
        for (Offset axis : AXES) {
            float row = 38 + 31 * axis.ordinal();
            if (focused == axis || inside(mx, my, x + LEFT, y + row, WIDTH, 30))
                g.round(x + LEFT + 3, y + row, WIDTH - 6, 30, 7, g.accent(28));
            int value = module.value(axis);
            String label = (value > 0 ? "+" : "") + value + "%";
            REGULAR.draw(g, axis.label, x + TRACK_X, y + row + 8, 13, 0xffdce7ed);
            MEDIUM.draw(g, label, x + TRACK_X + TRACK - MEDIUM.width(label, 13), y + row + 8, 13, g.accentLight(.28f));
            float center = x + TRACK_X + TRACK * .5f;
            float thumb = center + TRACK * value / 200f;
            g.round(x + TRACK_X, y + row + 21, TRACK, 3, 1.5f, g.surface(185));
            if (value != 0) g.round(Math.min(center, thumb), y + row + 21, Math.abs(thumb - center), 3, 1.5f, g.accent());
            g.round(thumb - 4, y + row + 18.5f, 8, 8, 4, g.accentLight(.65f));
        }
        g.controlGlass(x + LEFT, y + 147, WIDTH, 32);
        MEDIUM.draw(g, "Объёмные модели предметов", x + TRACK_X, y + 163, 13, 0xffeff5f5);
        g.toggle(x + LEFT + WIDTH - 45, y + 155, models);
    }

    @Override public boolean click(float x, float y, boolean select) {
        blur();
        if (inside(x, y, LEFT, 147, WIDTH, 32)) {
            module.toggleModels();
            return true;
        }
        for (Offset axis : AXES) {
            if (inside(x, y, LEFT, 38 + 31 * axis.ordinal(), WIDTH, 30)) {
                focused = axis;
                dragging = true;
                return drag(x, y);
            }
        }
        return false;
    }

    @Override public boolean drag(float x, float y) {
        if (!dragging) return false;
        module.set(focused, Math.round(Mth.clamp((x - TRACK_X) / TRACK, 0f, 1f) * 200) - 100);
        return true;
    }

    @Override public boolean release() {
        if (!dragging) return false;
        dragging = false;
        module.save();
        return true;
    }

    @Override public void blur() { release(); focused = null; }

    @Override public boolean keyPressed(KeyEvent event) {
        if (focused == null) return false;
        int next = module.value(focused), step = event.hasShiftDown() ? 5 : 1;
        if (event.isLeft()) next -= step;
        else if (event.isRight()) next += step;
        else if (event.key() == InputConstants.KEY_HOME) next = -100;
        else if (event.key() == InputConstants.KEY_END) next = 100;
        else return false;
        module.set(focused, next);
        module.save();
        return true;
    }
}
