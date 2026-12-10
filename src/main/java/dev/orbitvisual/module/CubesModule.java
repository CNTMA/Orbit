package dev.orbitvisual.module;

import java.nio.file.Path;

public final class CubesModule extends SliderModule {
    public CubesModule(Path config) {
        super(config, "cubes", "Cubes",
                new Slider("count", "Расположение", "Количество", 8, 128, 58, ""),
                new Slider("radius", "Расположение", "Радиус", 6, 28, 12, " бл."),
                new Slider("size", "Оформление", "Размер кубиков", 12, 90, 34, " см"),
                new Slider("speed", "Оформление", "Скорость движения", 0, 200, 80, "%"),
                new Slider("glow", "Оформление", "Свечение", 0, 100, 72, "%"),
                new Slider("hue", "Оформление", "Оттенок", 0, 360, 202, "°"));
    }
}
