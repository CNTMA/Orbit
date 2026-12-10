package dev.orbitvisual.module;

import java.nio.file.Path;

public final class BeautifulModule extends SliderModule {
    public BeautifulModule(Path path) {
        super(path, "beautiful", "Beautiful",
                new Slider("sun", "Объёмный свет", "Солнечные и лунные лучи", 0, 160, 95, "%"),
                new Slider("lamps", "Объёмный свет", "Свет от блоков", 0, 160, 85, "%"),
                new Slider("air", "Объёмный свет", "Воздушная дымка", 0, 150, 48, "%"),
                new Slider("bloom", "Изображение", "Свечение ярких участков", 0, 150, 60, "%"),
                new Slider("grade", "Изображение", "Цвет и контраст", 0, 150, 75, "%"));
    }

    float rays() { return value(0) * .01f; }
    float lamps() { return value(1) * .01f; }
    float haze() { return value(2) * .01f; }
    float bloom() { return value(3) * .01f; }
    float grade() { return value(4) * .01f; }
    boolean usesVolume() { return value(0) + value(1) + value(2) > 0; }
}
