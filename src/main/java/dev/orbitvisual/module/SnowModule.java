package dev.orbitvisual.module;

import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;

import java.nio.file.Path;
import java.util.Locale;
import java.util.Properties;

public final class SnowModule extends VisualModule {
    public enum Slider {
        COVERAGE("Покрытие инеем", 80),
        DENSITY("Густота кристаллов", 62),
        SIZE("Размер кристаллов", 54),
        SPARKLE("Мерцание", 47),
        SIDE_COVERAGE("Иней на стенах", 72),
        FLAKE_COUNT("Густота снегопада", 65),
        FLAKE_SPEED("Скорость падения", 85, 200),
        WIND("Сила ветра", 32);

        public final String label;
        public final int max;
        final int initial;
        final String key;

        Slider(String label, int initial) { this(label, initial, 100); }

        Slider(String label, int initial, int max) {
            this.label = label;
            this.initial = initial;
            this.max = max;
            this.key = name().toLowerCase(Locale.ROOT);
        }

        public boolean controlsFlakes() { return this == FLAKE_COUNT || this == FLAKE_SPEED || this == WIND; }
    }

    private final int[] values = new int[Slider.values().length];
    private boolean snowfall = true;
    private int color = -1;

    public SnowModule(Path config) {
        super(config, "snow", "Snow");
        for (Slider slider : Slider.values()) values[slider.ordinal()] = slider.initial;
        load();
    }

    public int value(Slider slider) { return values[slider.ordinal()]; }
    public boolean snowfall() { return snowfall; }
    public int color() { return color; }
    public int renderedColor() {
        return color >= 0 ? color : ARGB.srgbLerp(.15f, 0xffb5e4ff, 0xff000000 | ThemeModule.active().rain) & 0xffffff;
    }

    public void toggleSnowfall() {
        snowfall = !snowfall;
        changed();
    }

    public void set(Slider slider, int value) {
        int bounded = Mth.clamp(value, 0, slider.max);
        if (value(slider) == bounded) return;
        values[slider.ordinal()] = bounded;
        markDirty();
    }

    public void setColor(int rgb) {
        int bounded = Mth.clamp(rgb, -1, 0xffffff);
        if (color == bounded) return;
        color = bounded;
        markDirty();
    }

    @Override protected void readOptions(Properties properties) {
        snowfall = flag(properties, "snowfall", true);
        color = Mth.clamp(number(properties, "color", -1), -1, 0xffffff);
        for (Slider slider : Slider.values()) {
            values[slider.ordinal()] = Mth.clamp(number(properties, slider.key, slider.initial), 0, slider.max);
        }
    }

    @Override protected void writeOptions(Properties properties) {
        put(properties, "snowfall", snowfall);
        put(properties, "color", color);
        for (Slider slider : Slider.values()) put(properties, slider.key, value(slider));
    }
}
