package dev.orbitvisual.module;

import net.minecraft.util.Mth;

import java.nio.file.Path;
import java.util.Properties;

public final class WetWorldModule extends VisualModule {
    public enum Slider {
        WETNESS("wetness", "Влажность", 100, 75),
        DARKENING("darkening", "Затемнение", 100, 46),
        REFLECTION("reflection", "Отражения", 100, 65),
        ROUGHNESS("roughness", "Шероховатость", 100, 28),
        PUDDLES("puddles", "Площадь луж", 100, 48),
        RIPPLE_SPEED("rippleSpeed", "Скорость ряби", 200, 85);

        private final String key;
        public final String label;
        public final int max;
        public final int initial;

        Slider(String key, String label, int max, int initial) {
            this.key = key;
            this.label = label;
            this.max = max;
            this.initial = initial;
        }
    }

    private final int[] values = new int[Slider.values().length];
    private boolean ripples = true;
    private boolean onlyRain;

    public WetWorldModule(Path config) {
        super(config, "wetWorld", "WetWorld");
        for (Slider slider : Slider.values()) values[slider.ordinal()] = slider.initial;
        load();
    }

    public int value(Slider slider) { return values[slider.ordinal()]; }
    public boolean ripples() { return ripples; }
    public boolean onlyRain() { return onlyRain; }

    public void set(Slider slider, int value) {
        int bounded = Mth.clamp(value, 0, slider.max);
        if (value(slider) == bounded) return;
        values[slider.ordinal()] = bounded;
        markDirty();
    }

    public void toggleOnlyRain() {
        onlyRain = !onlyRain;
        changed();
    }

    public void toggleRipples() {
        ripples = !ripples;
        changed();
    }

    @Override protected void readOptions(Properties properties) {
        ripples = flag(properties, "ripples", true);
        onlyRain = flag(properties, "onlyRain", false);
        for (Slider slider : Slider.values()) {
            values[slider.ordinal()] = Mth.clamp(number(properties, slider.key, slider.initial), 0, slider.max);
        }
    }

    @Override protected void writeOptions(Properties properties) {
        put(properties, "ripples", ripples);
        put(properties, "onlyRain", onlyRain);
        for (Slider slider : Slider.values()) put(properties, slider.key, value(slider));
    }
}
