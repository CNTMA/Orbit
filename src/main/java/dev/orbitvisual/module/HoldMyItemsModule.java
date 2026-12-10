package dev.orbitvisual.module;

import dev.orbitvisual.hmi.HmiHands;
import net.minecraft.util.Mth;

import java.nio.file.Path;
import java.util.Properties;

public final class HoldMyItemsModule extends VisualModule {
    public enum Offset {
        X("По горизонтали", "xOffset"), Y("По вертикали", "yOffset"), Z("По глубине", "zOffset");

        public final String label;
        private final String key;

        Offset(String label, String key) {
            this.label = label;
            this.key = key;
        }
    }

    private final int[] offsets = new int[Offset.values().length];
    private boolean models = true;

    public HoldMyItemsModule(Path path) {
        super(path, "holdMyItems", "HoldMyItems");
        load();
    }

    public int value(Offset offset) { return offsets[offset.ordinal()]; }
    public float offsetX() { return value(Offset.X) * .01f; }
    public float offsetY() { return value(Offset.Y) * .01f; }
    public float offsetZ() { return value(Offset.Z) * .01f; }
    public boolean models() { return models; }

    public void set(Offset offset, int value) {
        int next = Mth.clamp(value, -100, 100);
        if (value(offset) == next) return;
        offsets[offset.ordinal()] = next;
        markDirty();
    }

    public void toggleModels() {
        models = !models;
        changed();
    }

    @Override protected void applyState(boolean enabled, int key) {
        boolean wasEnabled = enabled();
        super.applyState(enabled, key);
        if (wasEnabled && !enabled) HmiHands.reset();
    }

    @Override protected void readOptions(Properties properties) {
        models = flag(properties, "models", true);
        for (Offset axis : Offset.values()) offsets[axis.ordinal()] = Mth.clamp(number(properties, axis.key, 0), -100, 100);
    }

    @Override protected void writeOptions(Properties properties) {
        put(properties, "models", models);
        for (Offset axis : Offset.values()) put(properties, axis.key, value(axis));
    }
}
