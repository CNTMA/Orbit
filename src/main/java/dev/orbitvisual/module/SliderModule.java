package dev.orbitvisual.module;

import java.nio.file.Path;
import java.util.List;
import java.util.Properties;
import net.minecraft.util.Mth;

public abstract class SliderModule extends VisualModule {
    public record Slider(String key, String group, String label, int min, int max, int initial, String unit) {}

    private final List<Slider> sliders;
    private final int[] values;

    protected SliderModule(Path path, String key, String name, Slider... sliders) {
        super(path, key, name);
        this.sliders = List.of(sliders);
        values = new int[sliders.length];
        for (int i = 0; i < sliders.length; i++) values[i] = sliders[i].initial();
        load();
    }

    public List<Slider> sliders() { return sliders; }
    public int value(int index) { return values[index]; }

    public void set(int index, int amount) {
        Slider s = sliders.get(index);
        int next = Mth.clamp(amount, s.min(), s.max());
        if (next != values[index]) {
            values[index] = next;
            markDirty();
        }
    }

    @Override protected void readOptions(Properties p) {
        for (int i = 0; i < values.length; i++) {
            Slider s = sliders.get(i);
            values[i] = Mth.clamp(number(p, s.key(), s.initial()), s.min(), s.max());
        }
    }

    @Override protected void writeOptions(Properties p) {
        for (int i = 0; i < values.length; i++) put(p, sliders.get(i).key(), values[i]);
    }
}
