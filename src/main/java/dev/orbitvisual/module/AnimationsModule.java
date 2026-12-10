package dev.orbitvisual.module;

import java.nio.file.Path;
import java.util.Properties;

public final class AnimationsModule extends SliderModule {
    public enum Style {
        GLIDE("Скольжение"), ZOOM("Масштаб"), SPRING("Пружина");
        public final String label;
        Style(String label) { this.label = label; }
    }

    public enum Part {
        SCREENS("screens", "Открытие экранов"), WIDGETS("widgets", "Кнопки и фокус"),
        TYPING("typing", "Ввод текста"), HUD("hud", "Чат и хотбар");
        final String key;
        public final String label;
        Part(String key, String label) { this.key = key; this.label = label; }
    }

    private Style style;
    private int disabledParts;

    public AnimationsModule(Path config) {
        super(config, "animations", "Animations",
                new Slider("duration", "Движение", "Длительность", 100, 550, 240, " мс"),
                new Slider("strength", "Движение", "Интенсивность", 0, 100, 80, "%"));
    }

    public Style style() { return style == null ? Style.GLIDE : style; }
    public void setStyle(Style next) {
        if (style() != next) {
            style = next;
            changed();
        }
    }
    public int durationMs() { return value(0); }
    public float strength() { return value(1) / 100f; }
    public boolean shows(Part part) { return (disabledParts & (1 << part.ordinal())) == 0; }
    public boolean screens() { return shows(Part.SCREENS); }
    public boolean widgets() { return shows(Part.WIDGETS); }
    public boolean typing() { return shows(Part.TYPING); }
    public boolean hud() { return shows(Part.HUD); }
    public void toggle(Part part) {
        disabledParts ^= 1 << part.ordinal();
        changed();
    }

    @Override protected void readOptions(Properties p) {
        super.readOptions(p);
        try { style = Style.valueOf(read(p, "style", Style.GLIDE.name())); }
        catch (IllegalArgumentException ex) { style = Style.GLIDE; }
        disabledParts = 0;
        for (Part part : Part.values()) if (!flag(p, part.key, true)) disabledParts |= 1 << part.ordinal();
    }

    @Override protected void writeOptions(Properties p) {
        super.writeOptions(p);
        put(p, "style", style().name());
        for (Part part : Part.values()) put(p, part.key, shows(part));
    }
}
