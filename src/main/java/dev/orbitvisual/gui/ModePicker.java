package dev.orbitvisual.gui;

import net.minecraft.util.ARGB;

import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;

final class ModePicker<E extends Enum<E>> implements ModuleSettings {
    private final String title;
    private final E[] modes;
    private final Supplier<E> current;
    private final Consumer<E> choose;
    private final Function<E, String> label;
    private final ToIntFunction<E> swatch;
    private final float[] selected;

    ModePicker(String title, E[] modes, Supplier<E> current, Consumer<E> choose, Function<E, String> label, ToIntFunction<E> swatch) {
        this.title = title;
        this.modes = modes;
        this.current = current;
        this.choose = choose;
        this.label = label;
        this.swatch = swatch;
        selected = new float[modes.length];
        selected[current.get().ordinal()] = 1;
    }
    public float height() { return top(modes.length - 1) + 46; }
    public void advance(float seconds) {
        for (E mode : modes) {
            int i = mode.ordinal();
            selected[i] = Motion.approach(selected[i], mode == current.get() ? 1 : 0, seconds, 20);
        }
    }
    public void draw(OrbitGraphics g, float x, float y, float mx, float my) {
        AtlasFont.MEDIUM.draw(g, title, x + 17, y + 18, 14, 0xffe6eef3);
        for (E mode : modes) {
            int i = mode.ordinal();
            float left = x + left(i), top = y + top(i), active = selected[i];
            g.controlGlass(left, top, 148, 33);
            boolean hover = ClickGui.inside(mx, my, left, top, 148, 33);
            g.round(left + 1, top + 1, 146, 31, 7, g.accent(Math.round(active * 62) + (hover ? 18 : 0)));
            int dot = swatch == null ? ARGB.srgbLerp(active, 0xff617079, g.accent()) : 0xff000000 | swatch.applyAsInt(mode);
            g.round(left + 10, top + 12, 9, 9, 4.5f, dot);
            AtlasFont.MEDIUM.draw(g, label.apply(mode), left + 26, top + 16, 13,
                    ARGB.srgbLerp(active, 0xffd5e0e9, g.accentLight(.45f)));
        }
    }
    public boolean click(float x, float y, boolean select) {
        for (E mode : modes) {
            int i = mode.ordinal();
            if (ClickGui.inside(x, y, left(i), top(i), 148, 33)) {
                choose.accept(mode);
                return true;
            }
        }
        return false;
    }
    private static int left(int i) { return 13 + (i % 2) * 156; }
    private static int top(int i) { return 32 + (i / 2) * 38; }
}
