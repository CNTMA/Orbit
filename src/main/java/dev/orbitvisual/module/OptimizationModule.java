package dev.orbitvisual.module;

import sky.core.Optimization;

import java.nio.file.Path;
import java.util.Properties;

/** Adapts the Skycore singleton to Orbit's module cards, key bindings and property files. */
public final class OptimizationModule extends VisualModule {
    private static final Optimization SOURCE = Optimization.INSTANCE;
    public static final int MIN_HZ = Math.round(SOURCE.monitorHz.getMin()), MAX_HZ = Math.round(SOURCE.monitorHz.getMax());
    public static final int MIN_FPS = Math.round(SOURCE.minFps.getMin()), MAX_FPS = Math.round(SOURCE.minFps.getMax());

    public enum Mode {
        PERFORMANCE, SMOOTH;

        public final String label = Optimization.INSTANCE.mode.getModes()[ordinal()];
    }

    public OptimizationModule(Path config) {
        super(config, "optimization", SOURCE.getName());
        load();
        save();
    }

    @Override public boolean enabled() { return SOURCE.isEnabled(); }
    @Override public int key() {
        int key = SOURCE.getKeyBind();
        return key < 0 ? NO_KEY : key;
    }

    @Override protected void applyState(boolean enabled, int key) {
        int sourceKey = key == NO_KEY ? -1 : key;
        if (SOURCE.getKeyBind() != sourceKey) SOURCE.setKeyBind(sourceKey);
        if (SOURCE.isEnabled() != enabled) SOURCE.setEnabled(enabled);
    }

    public boolean autoDetect() { return SOURCE.autoDetect.isEnabled(); }
    public int monitorHz() { return Math.round(SOURCE.monitorHz.getCurrent()); }
    public int minFps() { return Math.round(SOURCE.minFps.getCurrent()); }
    public Mode mode() { return SOURCE.mode.getIndex() == Mode.SMOOTH.ordinal() ? Mode.SMOOTH : Mode.PERFORMANCE; }

    public void toggleAutoDetect() { setAutoDetect(!autoDetect()); }

    public void setAutoDetect(boolean enabled) {
        if (autoDetect() == enabled) return;
        SOURCE.autoDetect.setEnabled(enabled);
        changed();
    }

    public void setMonitorHz(int value) {
        int previous = monitorHz();
        SOURCE.monitorHz.setClamped(value);
        if (monitorHz() != previous) markDirty();
    }

    public void setMinFps(int value) {
        int previous = minFps();
        SOURCE.minFps.setClamped(value);
        if (minFps() != previous) markDirty();
    }

    public void setMode(Mode next) {
        if (next == mode()) return;
        SOURCE.mode.select(next.label);
        changed();
    }

    @Override protected void readOptions(Properties properties) {
        String automatic = read(properties, "autoDetect", SOURCE.autoDetect.getDefault().toString());
        SOURCE.autoDetect.setEnabled(!automatic.equalsIgnoreCase("false"));
        SOURCE.monitorHz.setClamped(number(properties, "monitorHz", Math.round(SOURCE.monitorHz.getDefault())));
        SOURCE.minFps.setClamped(number(properties, "minFps", Math.round(SOURCE.minFps.getDefault())));
        String oldMode = read(properties, "mode", Mode.PERFORMANCE.name());
        Mode mode = Mode.SMOOTH.name().equals(oldMode) ? Mode.SMOOTH : Mode.PERFORMANCE;
        SOURCE.mode.select(mode.label);
        if (number(properties, "profileVersion", 1) < 3 || !mode.name().equals(oldMode)) markDirty();
    }

    @Override protected void writeOptions(Properties properties) {
        put(properties, "profileVersion", 3);
        put(properties, "autoDetect", autoDetect());
        put(properties, "monitorHz", monitorHz());
        put(properties, "minFps", minFps());
        put(properties, "mode", mode().name());
    }
}
