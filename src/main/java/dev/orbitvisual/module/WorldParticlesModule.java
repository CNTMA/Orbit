package dev.orbitvisual.module;

import java.nio.file.Path;
import java.util.Locale;
import java.util.Objects;
import java.util.Properties;
import net.minecraft.util.Mth;

public final class WorldParticlesModule extends VisualModule {
    public enum Mode {
        MIX("Смесь"), KING("Корона"), RHOMBUS("Ромб"), SNOWFLAKE("Снежинка"), STAR("Звезда"),
        TRIANGLE("Треугольник"), ABOBYS("Абобус"), DOLLAR("Доллар"), FIREFLY("Светлячок"),
        GENSHIN("Genshin"), HEART("Сердце");

        public final String label;
        Mode(String label) { this.label = label; }
        public int tile() { return ordinal() - 1; }
    }

    public enum Slider {
        COUNT("Количество", 16, 256, 112),
        SIZE("Размер", 6, 100, 36),
        RADIUS("Радиус", 6, 32, 16),
        SPEED("Скорость", 0, 200, 65);

        public final String label;
        public final int min, max;
        private final int initial;
        private final String key;

        Slider(String label, int min, int max, int initial) {
            this.label = label;
            this.min = min;
            this.max = max;
            this.initial = initial;
            this.key = name().toLowerCase(Locale.ROOT);
        }

        public String format(int value) {
            return switch (this) {
                case COUNT -> Integer.toString(value);
                case SIZE -> value + " см";
                case RADIUS -> value + " бл.";
                case SPEED -> value + "%";
            };
        }
    }

    private final int[] values = new int[Slider.values().length];
    private Mode mode = Mode.MIX;
    private int color = -1;

    public WorldParticlesModule(Path config) {
        super(config, "worldParticles", "WorldParticles");
        for (var slider : Slider.values()) values[slider.ordinal()] = slider.initial;
        load();
    }

    public Mode mode() { return mode; }
    public int value(Slider slider) { return values[slider.ordinal()]; }
    public int color() { return color; }
    public int renderedColor() { return color < 0 ? ThemeModule.active().accent : color; }

    public void setMode(Mode next) {
        if (mode == next) return;
        mode = Objects.requireNonNull(next);
        changed();
    }

    public void set(Slider slider, int value) {
        int bounded = Mth.clamp(value, slider.min, slider.max);
        if (bounded == value(slider)) return;
        values[slider.ordinal()] = bounded;
        markDirty();
    }

    public void setColor(int rgb) {
        int next = Mth.clamp(rgb, -1, 0xffffff);
        if (color == next) return;
        color = next;
        markDirty();
    }

    @Override protected void readOptions(Properties properties) {
        String saved = read(properties, "mode", Mode.MIX.name());
        for (var candidate : Mode.values()) if (candidate.name().equals(saved)) mode = candidate;
        color = Mth.clamp(number(properties, "color", -1), -1, 0xffffff);
        for (var slider : Slider.values()) {
            values[slider.ordinal()] = Mth.clamp(number(properties, slider.key, slider.initial), slider.min, slider.max);
        }
    }

    @Override protected void writeOptions(Properties properties) {
        put(properties, "mode", mode.name());
        put(properties, "color", color);
        for (var slider : Slider.values()) put(properties, slider.key, value(slider));
    }
}
