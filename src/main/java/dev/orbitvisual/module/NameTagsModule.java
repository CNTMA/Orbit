package dev.orbitvisual.module;

import java.nio.file.Path;

public final class NameTagsModule extends SliderModule {
    public NameTagsModule(Path config) {
        super(config, "nametags", "NameTags",
                new Slider("scale", "Оформление", "Размер плашки", 65, 165, 100, "%"),
                new Slider("opacity", "Оформление", "Плотность фона", 35, 100, 92, "%"));
    }

    float scale() { return .019f * value(0) / 100f; }
    int opacity() { return Math.round(255 * value(1) / 100f); }
}
