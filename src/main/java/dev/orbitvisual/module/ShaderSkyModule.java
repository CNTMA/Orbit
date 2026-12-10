package dev.orbitvisual.module;

import net.minecraft.util.Mth;

import java.nio.file.Path;
import java.util.Locale;
import java.util.Properties;

public final class ShaderSkyModule extends VisualModule {
    public enum Preset {
        CAUSTICS("Каустика", 0xff1a416b, 0xff62e3e1),
        SUNSET("Закат", 0xff51345f, 0xffffa366),
        NIGHT("Ночь", 0xff101529, 0xff506999),
        WINTER("Зима", 0xff809cb9, 0xfff0f9ff),
        SUMMER_2016("Лето 2016", 0xff4290e1, 0xffffeabe),
        AURORA("Сияние", 0xff143546, 0xff77efb8),
        NEBULA("Туманность", 0xff37245c, 0xffe98ccd),
        STORM("Гроза", 0xff21283b, 0xff7c8f9e),
        SILK("Шёлк", 0xff191b2b, 0xff8998ed);

        public final String label;
        public final int zenith, horizon;

        Preset(String label, int zenith, int horizon) {
            this.label = label;
            this.zenith = zenith;
            this.horizon = horizon;
        }

        public boolean hasStars() { return this == NIGHT || this == AURORA || this == NEBULA || this == SILK; }
    }

    public enum Slider {
        STRENGTH("Интенсивность", 100, 100),
        BRIGHTNESS("Яркость", 200, 100),
        SATURATION("Насыщенность", 200, 100),
        CLOUDS("Облачность", 100, 55),
        WIND("Скорость ветра", 200, 75),
        STARS("Звёзды", 100, 65),
        DETAIL("Детализация", 100, 65),
        ANGLE("Поворот неба", 360, 35);

        public final String label;
        public final int max, initial;
        private final String key;

        Slider(String label, int max, int initial) {
            this.label = label;
            this.max = max;
            this.initial = initial;
            key = name().toLowerCase(Locale.ROOT);
        }
    }

    private final int[] values = new int[Slider.values().length];
    private Preset preset = Preset.CAUSTICS;
    private boolean animated = true;
    private boolean celestial = true;

    public ShaderSkyModule(Path config) {
        super(config, "shaderSky", "ShaderSky");
        for (Slider slider : Slider.values()) values[slider.ordinal()] = slider.initial;
        load();
    }

    public Preset preset() { return preset; }
    public int value(Slider slider) { return values[slider.ordinal()]; }
    public boolean animated() { return animated; }
    public boolean celestial() { return celestial; }

    public void setPreset(Preset next) {
        if (next == preset) return;
        preset = next;
        changed();
    }

    public void set(Slider slider, int value) {
        int bounded = Mth.clamp(value, 0, slider.max);
        if (bounded == value(slider)) return;
        values[slider.ordinal()] = bounded;
        markDirty();
    }

    public void toggleAnimated() {
        animated = !animated;
        changed();
    }

    public void toggleCelestial() {
        celestial = !celestial;
        changed();
    }

    @Override protected void readOptions(Properties properties) {
        String saved = read(properties, "preset", Preset.CAUSTICS.name());
        for (Preset option : Preset.values()) {
            if (option.name().equals(saved)) preset = option;
        }
        animated = flag(properties, "animated", true);
        celestial = flag(properties, "celestial", true);
        for (Slider slider : Slider.values()) {
            values[slider.ordinal()] = Mth.clamp(number(properties, slider.key, slider.initial), 0, slider.max);
        }
    }

    @Override protected void writeOptions(Properties properties) {
        put(properties, "preset", preset.name());
        put(properties, "animated", animated);
        put(properties, "celestial", celestial);
        for (Slider slider : Slider.values()) put(properties, slider.key, value(slider));
    }
}
