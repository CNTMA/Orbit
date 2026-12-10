package dev.orbitvisual.gui;

import dev.orbitvisual.module.AnimationsModule;
import dev.orbitvisual.module.AnimationsModule.Part;
import dev.orbitvisual.module.AnimationsModule.Style;

final class AnimationsSettings extends SliderSettings {
    private static final Part[] PARTS = Part.values();
    private static final int OPTIONS_Y = 114, STEP = 34;
    private final AnimationsModule animations;
    private final ModePicker<Style> styles;
    private final float[] switches = new float[PARTS.length];

    AnimationsSettings(AnimationsModule module) {
        super(module, OPTIONS_Y + PARTS.length * STEP);
        animations = module;
        styles = new ModePicker<>("Стиль движения", Style.values(), module::style, module::setStyle, s -> s.label, null);
        for (Part p : PARTS) switches[p.ordinal()] = module.shows(p) ? 1 : 0;
    }

    @Override public void advance(float seconds) {
        super.advance(seconds);
        styles.advance(seconds);
        for (Part p : PARTS) {
            int i = p.ordinal();
            switches[i] = Motion.approach(switches[i], animations.shows(p) ? 1 : 0, seconds, 20);
        }
    }

    @Override public void draw(OrbitGraphics g, float x, float y, float mx, float my) {
        styles.draw(g, x, y, mx, my);
        for (Part p : PARTS) {
            float top = y + OPTIONS_Y + STEP * p.ordinal();
            g.controlGlass(x + 13, top, 304, 30);
            AtlasFont.MEDIUM.draw(g, p.label, x + 24, top + 15, 14, 0xffeff5f5);
            g.toggle(x + 271, top + 7, switches[p.ordinal()]);
        }
        super.draw(g, x, y, mx, my);
    }

    @Override public boolean click(float x, float y, boolean select) {
        release();
        if (styles.click(x, y, select)) return true;
        for (Part p : PARTS) {
            if (ClickGui.inside(x, y, 13, OPTIONS_Y + STEP * p.ordinal(), 304, 30)) {
                animations.toggle(p);
                return true;
            }
        }
        return super.click(x, y, select);
    }
}
