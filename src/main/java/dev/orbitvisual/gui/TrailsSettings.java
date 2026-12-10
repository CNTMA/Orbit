package dev.orbitvisual.gui;

import dev.orbitvisual.module.TrailsModule;

final class TrailsSettings extends SliderSettings {
    private final TrailsModule trails;
    private float amount;

    TrailsSettings(TrailsModule trails) {
        super(trails, 40);
        this.trails = trails;
        amount = trails.firstPerson() ? 1 : 0;
    }

    @Override public void advance(float seconds) {
        super.advance(seconds);
        amount = Motion.approach(amount, trails.firstPerson() ? 1 : 0, seconds, 20);
    }

    @Override public void draw(OrbitGraphics g, float x, float y, float mx, float my) {
        g.controlGlass(x + 13, y + 9, 304, 31);
        AtlasFont.MEDIUM.draw(g, "От первого лица", x + 26, y + 24, 14, 0xffeff5f5);
        g.toggle(x + 271, y + 16, amount);
        super.draw(g, x, y, mx, my);
    }

    @Override public boolean click(float x, float y, boolean select) {
        if (ClickGui.inside(x, y, 13, 9, 304, 31)) {
            release();
            trails.toggleFirstPerson();
            return true;
        }
        return super.click(x, y, select);
    }
}
