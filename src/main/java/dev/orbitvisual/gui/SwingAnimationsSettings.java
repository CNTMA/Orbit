package dev.orbitvisual.gui;

import dev.orbitvisual.module.SwingAnimationsModule;
import dev.orbitvisual.module.SwingAnimationsModule.Mode;

final class SwingAnimationsSettings extends SliderSettings {
    private final ModePicker<Mode> picker;

    SwingAnimationsSettings(SwingAnimationsModule module) {
        super(module, 145);
        picker = new ModePicker<>("Анимация взмаха", Mode.values(), module::mode, module::setMode, m -> m.label, null);
    }

    @Override public void advance(float seconds) {
        super.advance(seconds);
        picker.advance(seconds);
    }

    @Override public void draw(OrbitGraphics g, float x, float y, float mx, float my) {
        picker.draw(g, x, y, mx, my);
        super.draw(g, x, y, mx, my);
    }

    @Override public boolean click(float x, float y, boolean select) {
        release();
        return picker.click(x, y, select) || super.click(x, y, select);
    }
}
