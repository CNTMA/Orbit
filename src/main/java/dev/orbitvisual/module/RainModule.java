package dev.orbitvisual.module;

import net.minecraft.util.Mth;

import java.nio.file.Path;
import java.util.Locale;
import java.util.Properties;

public final class RainModule extends VisualModule {
    public static final int NATURAL_COLOR = 0xc3ddf2;

    public enum Slider {
        DENSITY("Плотность", 5, 100, 72, "%"),
        SPEED("Скорость падения", 4, 24, 12, " бл/с"),
        LENGTH("Длина капель", 10, 160, 85, " см"),
        WIDTH("Толщина капель", 1, 15, 5, " см"),
        WIND("Ветер", -100, 100, 22, "%"),
        OPACITY("Непрозрачность", 5, 100, 72, "%"),
        SPLASH_AMOUNT("Плотность брызг", 0, 100, 65, "%"),
        SPLASH_SIZE("Размер брызг", 3, 35, 18, " см");

        public final String label;
        public final int min;
        public final int max;
        public final int initial;
        public final String unit;

        Slider(String label, int min, int max, int initial, String unit) {
            this.label = label;
            this.min = min;
            this.max = max;
            this.initial = initial;
            this.unit = unit;
        }
    }

    private final int[] sliders = new int[Slider.values().length];
    private boolean forceRain = true;
    private boolean splashes = true;
    private int color = -1;

    public RainModule(Path config) {
        super(config, "rain", "Rain");
        for (Slider slider : Slider.values()) sliders[slider.ordinal()] = slider.initial;
        load();
    }

    public boolean forceRain() { return forceRain; }
    public boolean splashes() { return splashes; }
    public int color() { return color; }
    public int renderedColor() { return color == -1 ? ThemeModule.active().rain : color; }
    public int value(Slider slider) { return sliders[slider.ordinal()]; }

    public void toggleForceRain() {
        forceRain = !forceRain;
        changed();
    }

    public void toggleSplashes() {
        splashes = !splashes;
        changed();
    }

    public void setColor(int value) {
        if (value == color) return;
        color = value;
        markDirty();
    }

    public void set(Slider slider, int value) {
        int bounded = Mth.clamp(value, slider.min, slider.max);
        if (bounded == value(slider)) return;
        sliders[slider.ordinal()] = bounded;
        markDirty();
    }

    @Override
    protected void readOptions(Properties properties) {
        forceRain = flag(properties, "forceRain", true);
        splashes = flag(properties, "splashes", true);
        int savedColor = Mth.clamp(number(properties, "color", -1), -1, 0xffffff);
        color = flag(properties, "manualColor", savedColor != NATURAL_COLOR) ? savedColor : -1;
        for (Slider slider : Slider.values()) {
            sliders[slider.ordinal()] = Mth.clamp(number(properties, slider.name().toLowerCase(Locale.ROOT), slider.initial), slider.min, slider.max);
        }
    }

    @Override
    protected void writeOptions(Properties properties) {
        put(properties, "forceRain", forceRain);
        put(properties, "splashes", splashes);
        put(properties, "color", color);
        put(properties, "manualColor", color >= 0);
        for (Slider slider : Slider.values()) put(properties, slider.name().toLowerCase(Locale.ROOT), value(slider));
    }
}
