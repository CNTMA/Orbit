package dev.orbitvisual.module;

import java.nio.file.Path;

public final class HitboxesModule extends SliderModule {
    public HitboxesModule(Path config) {
        super(config, "hitboxes", "Hitboxes",
                new Slider("fill", "Оформление", "Плотность заливки", 0, 100, 34, "%"),
                new Slider("edge", "Оформление", "Толщина граней", 1, 5, 2, " px"),
                new Slider("bloom", "Оформление", "Блум", 0, 100, 76, "%"),
                new Slider("range", "Игроки", "Дальность", 8, 128, 48, " бл."));
    }

    float fill() { return value(0) * .01f; }
    int edgeWidth() { return value(1); }
    float bloom() { return value(2) * .01f; }
    int range() { return value(3); }
}
