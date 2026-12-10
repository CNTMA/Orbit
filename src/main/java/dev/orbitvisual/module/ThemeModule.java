package dev.orbitvisual.module;

import dev.orbitvisual.OrbitVisual;

import java.nio.file.Path;
import java.util.Properties;

public final class ThemeModule extends VisualModule {
    public enum Preset {
        ORBIT("Orbit", 0x6bf2ad, 0x455b70, HudModule.DEFAULT_ACCENT, RainModule.NATURAL_COLOR, -1),
        GLACIER("Лёд", 0x8dd9ff, 0x365985, 0x65caff, 0xa2d7ff, 0xb0dafa),
        NEBULA("Туманность", 0xd1a0ff, 0x603a87, 0xc88bff, 0xd0b4f8, 0xb7a3d8),
        EMBER("Янтарь", 0xffc080, 0x7d4833, 0xffac69, 0xffd0a1, 0xdab49c),
        ROSE("Роза", 0xff99bc, 0x753a55, 0xff84aa, 0xffbbd0, 0xdeabc2);

        public final String label;
        public final int accent, glass, hud, rain, fog;

        Preset(String label, int accent, int glass, int hud, int rain, int fog) {
            this.label = label;
            this.accent = accent;
            this.glass = glass;
            this.hud = hud;
            this.rain = rain;
            this.fog = fog;
        }
    }

    private Preset selected = Preset.ORBIT;

    public ThemeModule(Path config) {
        super(config, "theme", "Theme");
        load();
    }

    public static Preset active() {
        ThemeModule theme = OrbitVisual.theme();
        return theme == null ? Preset.ORBIT : theme.selected;
    }

    public Preset selected() { return selected; }

    public void select(Preset value) {
        if (value == selected) return;
        selected = value;
        changed();
    }

    @Override public void activate() {
        Preset[] presets = Preset.values();
        select(presets[(selected.ordinal() + 1) % presets.length]);
    }

    @Override protected void readOptions(Properties properties) {
        String saved = read(properties, "preset", Preset.ORBIT.name());
        for (Preset preset : Preset.values()) if (preset.name().equals(saved)) selected = preset;
    }

    @Override protected void writeOptions(Properties properties) {
        put(properties, "preset", selected.name());
    }
}
