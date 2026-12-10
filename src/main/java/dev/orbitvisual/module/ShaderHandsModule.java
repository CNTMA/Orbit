package dev.orbitvisual.module;

import net.minecraft.util.Mth;

import java.nio.file.Path;
import java.util.Locale;
import java.util.Properties;

public final class ShaderHandsModule extends VisualModule {
    public static final int DEFAULT_COLOR = 0x758aff;

    public enum Slider {
        FILL("Плотность заливки", 100, 91),
        OUTLINE("Толщина контура", 100, 50),
        GLOW("Яркость свечения", 100, 75),
        HEIGHT("Высота пламени", 100, 62),
        SPEED("Скорость потока", 200, 100),
        TURBULENCE("Завихрения", 100, 56),
        TRAIL("Длина шлейфа", 100, 62),
        RESPONSE("Отклик на камеру", 200, 100);

        public final String label;
        public final int max;
        public final int initial;
        private final String key;

        Slider(String label, int max, int initial) {
            this.label = label;
            this.max = max;
            this.initial = initial;
            key = name().toLowerCase(Locale.ROOT);
        }
    }

    private final int[] values = new int[Slider.values().length];
    private boolean flame = true;
    private boolean cameraTrail = true;
    private int color = -1;

    public ShaderHandsModule(Path config) {
        super(config, "shaderHands", "Shader Hands");
        for (Slider slider : Slider.values()) values[slider.ordinal()] = slider.initial;
        load();
    }

    public boolean flame() { return flame; }
    public boolean cameraTrail() { return cameraTrail; }
    public int color() { return color; }
    public int value(Slider slider) { return values[slider.ordinal()]; }

    public int renderedColor() {
        if (color != -1) return color;
        ThemeModule.Preset theme = ThemeModule.active();
        return theme == ThemeModule.Preset.ORBIT ? DEFAULT_COLOR : theme.hud;
    }

    public void toggleFlame() {
        flame = !flame;
        changed();
    }

    public void toggleCameraTrail() {
        cameraTrail = !cameraTrail;
        changed();
    }

    public void setColor(int rgb) {
        int bounded = Mth.clamp(rgb, -1, 0xffffff);
        if (bounded == color) return;
        color = bounded;
        markDirty();
    }

    public void set(Slider slider, int value) {
        int bounded = Mth.clamp(value, 0, slider.max);
        if (bounded == value(slider)) return;
        values[slider.ordinal()] = bounded;
        markDirty();
    }

    @Override protected void readOptions(Properties properties) {
        flame = flag(properties, "flame", true);
        cameraTrail = flag(properties, "cameraTrail", true);
        color = Mth.clamp(number(properties, "color", -1), -1, 0xffffff);
        for (Slider slider : Slider.values()) {
            values[slider.ordinal()] = Mth.clamp(number(properties, slider.key, slider.initial), 0, slider.max);
        }
    }

    @Override protected void writeOptions(Properties properties) {
        put(properties, "flame", flame);
        put(properties, "cameraTrail", cameraTrail);
        put(properties, "color", color);
        for (Slider slider : Slider.values()) put(properties, slider.key, value(slider));
    }
}
