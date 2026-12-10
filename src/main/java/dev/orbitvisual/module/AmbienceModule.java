package dev.orbitvisual.module;

import net.minecraft.util.Mth;
import net.minecraft.world.level.biome.Biome;

import java.nio.file.Path;
import java.util.Locale;
import java.util.Properties;

public final class AmbienceModule extends VisualModule {
    public static final String NAME = "Ambience";
    public static final long TICKS_PER_DAY = 24_000;

    public enum Weather {
        WORLD("Как в мире", 0, 0, Biome.Precipitation.NONE),
        CLEAR("Ясно", 0, 0, Biome.Precipitation.NONE),
        RAIN("Дождь", 1, 0, Biome.Precipitation.RAIN),
        THUNDER("Гроза", 1, 1, Biome.Precipitation.RAIN),
        SNOW("Снег", 1, 0, Biome.Precipitation.SNOW);

        public final String label;
        public final float rain;
        public final float thunder;
        public final Biome.Precipitation precipitation;

        Weather(String label, float rain, float thunder, Biome.Precipitation precipitation) {
            this.label = label;
            this.rain = rain;
            this.thunder = thunder;
            this.precipitation = precipitation;
        }
    }

    public enum Slider {
        TIME("Время", 0, 1439, 720),
        DENSITY("Плотность", 0, 100, 45),
        HEIGHT("Высота слоя", 8, 96, 32);

        public final String label;
        public final int min;
        public final int max;
        private final int defaultValue;

        Slider(String label, int min, int max, int defaultValue) {
            this.label = label;
            this.min = min;
            this.max = max;
            this.defaultValue = defaultValue;
        }
    }

    private final int[] sliders = new int[Slider.values().length];
    private boolean overrideTime;
    private boolean fog;
    private Weather weather = Weather.WORLD;
    private int fogColor = -1;

    public AmbienceModule(Path config) {
        super(config, "ambience", NAME);
        for (Slider option : Slider.values()) sliders[option.ordinal()] = option.defaultValue;
        load();
    }

    public boolean overrideTime() { return overrideTime; }
    public boolean fog() { return fog; }
    public Weather weather() { return weather; }
    public int fogColor() { return fogColor; }
    public int renderedFogColor() { return fogColor == -1 ? ThemeModule.active().fog : fogColor; }
    public int value(Slider option) { return sliders[option.ordinal()]; }

    public long dayTicks() {
        return (value(Slider.TIME) + 1080) % 1440 * TICKS_PER_DAY / 1440;
    }

    public void toggleTime() {
        overrideTime = !overrideTime;
        changed();
    }

    public void toggleFog() {
        fog = !fog;
        changed();
    }

    public void setWeather(Weather value) {
        if (value == weather) return;
        weather = value;
        changed();
    }

    public void setFogColor(int color) {
        if (color == fogColor) return;
        fogColor = color;
        markDirty();
    }

    public void set(Slider option, int value) {
        int bounded = Mth.clamp(value, option.min, option.max);
        if (bounded == value(option)) return;
        sliders[option.ordinal()] = bounded;
        markDirty();
    }

    @Override
    protected void readOptions(Properties properties) {
        overrideTime = flag(properties, "overrideTime", false);
        fog = flag(properties, "fog", false);
        fogColor = Mth.clamp(number(properties, "fogColor", -1), -1, 0xffffff);
        String storedWeather = read(properties, "weather", Weather.WORLD.name());
        for (Weather option : Weather.values()) {
            if (option.name().equals(storedWeather)) weather = option;
        }
        for (Slider option : Slider.values()) {
            sliders[option.ordinal()] = Mth.clamp(number(properties, settingKey(option), option.defaultValue), option.min, option.max);
        }
    }

    private static String settingKey(Slider option) {
        return option.name().toLowerCase(Locale.ROOT);
    }

    @Override
    protected void writeOptions(Properties properties) {
        put(properties, "overrideTime", overrideTime);
        put(properties, "fog", fog);
        put(properties, "fogColor", fogColor);
        put(properties, "weather", weather.name());
        for (Slider option : Slider.values()) put(properties, settingKey(option), value(option));
    }
}
