package dev.orbitvisual.module;

import net.minecraft.util.Mth;

import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Locale;
import java.util.Properties;

public final class HudModule extends VisualModule {
    public static final int DEFAULT_ACCENT = 0x39aaff;
    public static final long NOTICE_LIFETIME = 3_300;
    public static final float MIN_SCALE = 0.5f, MAX_SCALE = 2f;
    public static final int MIN_GRID_STEP = 4, MAX_GRID_STEP = 64;
    private static final int DEFAULT_GRID_STEP = 24;

    public enum Widget {
        WATERMARK("Информация", 0.500f, 0.031f), EFFECTS("Эффекты", 0.019f, 0.316f),
        BINDS("Бинды", 0.226f, 0.311f), NOTICES("Уведомления", 0.500f, 0.665f),
        COORDINATES("Координаты", 0.011f, 0.934f), INVENTORY("Инвентарь", 0.986f, 0.750f),
        HOTBAR("Хотбар", 0.500f, 1.000f), VITALS("Здоровье, голод и опыт", 0.500f, 1.000f),
        TARGET("TargetHUD", 0.585f, 0.590f);

        public final String label;
        final Position initial;

        Widget(String label, float x, float y) {
            this.label = label;
            initial = new Position(x, y);
        }
    }

    public record Position(float x, float y) {}
    public record Notice(String module, boolean enabled, long at) {}

    private final Position[] positions = new Position[Widget.values().length];
    private final float[] scales = new float[Widget.values().length];
    private final boolean[] widgets = new boolean[Widget.values().length];
    private final ArrayDeque<Notice> notices = new ArrayDeque<>();
    private List<Notice> visibleNotices = List.of();
    private int accent = -1;
    private int gridStep = DEFAULT_GRID_STEP;
    private boolean gridVisible = true, snapToGrid = true;

    public HudModule(Path config) {
        super(config, "hud", "HUD");
        for (Widget widget : Widget.values()) {
            widgets[widget.ordinal()] = true;
            positions[widget.ordinal()] = widget.initial;
            scales[widget.ordinal()] = 1;
        }
        load();
    }

    public boolean shows(Widget widget) { return widgets[widget.ordinal()]; }
    public Position position(Widget widget) { return positions[widget.ordinal()]; }
    public float scale(Widget widget) { return scales[widget.ordinal()]; }
    public int gridStep() { return gridStep; }
    public boolean gridVisible() { return gridVisible; }
    public boolean snapToGrid() { return snapToGrid; }
    public boolean usesDefaultPosition(Widget widget) { return widget.initial.equals(position(widget)); }
    public int accent() { return accent; }
    public int renderedAccent() { return accent == -1 ? ThemeModule.active().hud : accent; }

    public void toggle(Widget widget) {
        widgets[widget.ordinal()] = !shows(widget);
        changed();
    }

    public void setAccent(int accent) {
        if (this.accent == accent) return;
        this.accent = accent;
        markDirty();
    }

    public void move(Widget widget, float x, float y) {
        if (!Float.isFinite(x) || !Float.isFinite(y)) return;
        Position position = new Position(Mth.clamp(x, 0, 1), Mth.clamp(y, 0, 1));
        if (position.equals(position(widget))) return;
        positions[widget.ordinal()] = position;
        markDirty();
    }

    public void setScale(Widget widget, float requested) {
        if (!Float.isFinite(requested)) return;
        float bounded = Mth.clamp(requested, MIN_SCALE, MAX_SCALE);
        if (bounded == scale(widget)) return;
        scales[widget.ordinal()] = bounded;
        markDirty();
    }

    public void setGridStep(int value) {
        int bounded = Mth.clamp(value, MIN_GRID_STEP, MAX_GRID_STEP);
        if (bounded == gridStep) return;
        gridStep = bounded;
        markDirty();
    }

    public void toggleGridVisible() {
        gridVisible = !gridVisible;
        changed();
    }

    public void toggleSnapToGrid() {
        snapToGrid = !snapToGrid;
        changed();
    }

    public void resetLayout() {
        for (Widget widget : Widget.values()) positions[widget.ordinal()] = widget.initial;
        changed();
    }

    public void moduleToggled(VisualModule module) {
        if (!enabled() || !shows(Widget.NOTICES)) return;
        long now = System.nanoTime() / 1_000_000L;
        while (notices.size() >= 3) notices.removeFirst();
        notices.addLast(new Notice(module.name(), module.enabled(), now));
        visibleNotices = List.copyOf(notices);
    }

    public List<Notice> notices(long now) {
        if (!notices.isEmpty() && now - notices.getFirst().at >= NOTICE_LIFETIME) {
            do notices.removeFirst(); while (!notices.isEmpty() && now - notices.getFirst().at >= NOTICE_LIFETIME);
            visibleNotices = List.copyOf(notices);
        }
        return visibleNotices;
    }

    @Override protected void readOptions(Properties properties) {
        int savedAccent = Mth.clamp(number(properties, "accent", -1), -1, 0xffffff);
        accent = flag(properties, "manualAccent", savedAccent != DEFAULT_ACCENT && savedAccent != 0x40b8ff) ? savedAccent : -1;
        gridStep = Mth.clamp(number(properties, "grid.step", DEFAULT_GRID_STEP), MIN_GRID_STEP, MAX_GRID_STEP);
        gridVisible = flag(properties, "grid.visible", true);
        snapToGrid = flag(properties, "grid.snap", true);
        for (Widget widget : Widget.values()) {
            String key = widget.name().toLowerCase(Locale.ROOT);
            widgets[widget.ordinal()] = flag(properties, key, true);
            positions[widget.ordinal()] = new Position(decimal(properties, key + ".x", widget.initial.x, 0, 1),
                    decimal(properties, key + ".y", widget.initial.y, 0, 1));
            scales[widget.ordinal()] = decimal(properties, key + ".scale", 1, MIN_SCALE, MAX_SCALE);
        }
    }

    private float decimal(Properties properties, String key, float fallback, float min, float max) {
        try {
            float value = Float.parseFloat(read(properties, key, Float.toString(fallback)));
            return Float.isFinite(value) ? Mth.clamp(value, min, max) : fallback;
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    @Override protected void writeOptions(Properties properties) {
        put(properties, "accent", accent);
        put(properties, "manualAccent", accent >= 0);
        put(properties, "grid.visible", gridVisible);
        put(properties, "grid.snap", snapToGrid);
        put(properties, "grid.step", gridStep);
        for (Widget widget : Widget.values()) {
            String key = widget.name().toLowerCase(Locale.ROOT);
            put(properties, key, shows(widget));
            put(properties, key + ".x", position(widget).x);
            put(properties, key + ".y", position(widget).y);
            put(properties, key + ".scale", scale(widget));
        }
    }
}
