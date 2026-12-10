package dev.orbitvisual.module;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Properties;

public final class JumCirclesModule extends VisualModule {
    public static final int MAX_WAVES = 4;

    public enum Slider {
        RADIUS("Радиус", 2, 16, 6),
        SPEED("Скорость", 1, 16, 4),
        WIDTH("Ширина гребня", 1, 20, 6),
        RELIEF("Высота охвата", 5, 65, 26),
        GLOW("Свечение", 0, 100, 65),
        OPACITY("Непрозрачность", 0, 100, 85),
        RINGS("Число колец", 1, 3, 2);

        public final String label;
        public final int min, max;
        private final int initial;
        private final String key;

        Slider(String label, int min, int max, int initial) {
            this.label = label;
            this.min = min;
            this.max = max;
            this.initial = initial;
            this.key = name().toLowerCase(Locale.ROOT);
        }

        public String format(int value) {
            return switch (this) {
                case RADIUS -> value + " бл.";
                case SPEED -> value + " бл./с";
                case WIDTH, RELIEF -> value / 10 + "," + value % 10 + " бл.";
                case GLOW, OPACITY -> value + "%";
                case RINGS -> Integer.toString(value);
            };
        }
    }

    public record Wave(Vec3 origin, float radius, float opacity) {}
    private record Jump(Vec3 origin, int tick, float radius, float durationTicks) {}

    private final int[] values = new int[Slider.values().length];
    private final ArrayDeque<Jump> jumps = new ArrayDeque<>(MAX_WAVES);
    private LocalPlayer owner;
    private ClientLevel level;
    private int color = -1;

    public JumCirclesModule(Path config) {
        super(config, "jumCircles", "JumCircles");
        for (Slider slider : Slider.values()) values[slider.ordinal()] = slider.initial;
        load();
    }

    public int value(Slider slider) { return values[slider.ordinal()]; }
    public float radius() { return value(Slider.RADIUS); }
    public float width() { return value(Slider.WIDTH) * 0.1f; }
    public float relief() { return value(Slider.RELIEF) * 0.1f; }
    public float glow() { return value(Slider.GLOW) * 0.01f; }
    public int rings() { return value(Slider.RINGS); }
    public int color() { return color; }
    public int renderedColor() { return color < 0 ? ThemeModule.active().accent : color; }

    public void set(Slider slider, int next) {
        int bounded = Mth.clamp(next, slider.min, slider.max);
        if (value(slider) == bounded) return;
        values[slider.ordinal()] = bounded;
        markDirty();
    }

    public void setColor(int rgb) {
        int next = Mth.clamp(rgb, -1, 0xffffff);
        if (color == next) return;
        color = next;
        markDirty();
    }

    public void onJump(LocalPlayer player) {
        if (!enabled() || player != Minecraft.getInstance().player || !player.onGround()
                || !player.isAlive() || player.isPassenger() || player.isSpectator()) return;
        var currentLevel = Minecraft.getInstance().level;
        if (owner != player || level != currentLevel) {
            jumps.clear();
            owner = player;
            level = currentLevel;
        }
        Jump last = jumps.peekLast();
        if (last != null && last.tick == player.tickCount) return;
        if (jumps.size() == MAX_WAVES) jumps.removeFirst();
        float radius = radius();
        jumps.addLast(new Jump(player.position(), player.tickCount, radius, 20f * radius / value(Slider.SPEED)));
    }

    public void tick(Minecraft client) {
        if (owner == null) return;
        if (owner != client.player || level != client.level || !owner.isAlive()) jumps.clear();
        else jumps.removeIf(jump -> owner.tickCount - jump.tick >= jump.durationTicks);
        if (jumps.isEmpty()) clear();
    }

    public List<Wave> waves(float partialTick) {
        if (owner == null || value(Slider.OPACITY) == 0) return List.of();
        var client = Minecraft.getInstance();
        if (owner != client.player || level != client.level || !owner.isAlive()) return List.of();
        var frames = new ArrayList<Wave>(jumps.size());
        for (Jump jump : jumps) {
            float age = owner.tickCount - jump.tick + Mth.clamp(partialTick, 0f, 1f);
            float progress = age / jump.durationTicks;
            if (progress >= 1f) continue;
            float fade = Math.min(1f, Math.min(age / 1.5f, (1f - progress) / .32f));
            float opacity = fade * fade * (3f - 2f * fade) * value(Slider.OPACITY) * .01f;
            frames.add(new Wave(jump.origin, jump.radius * progress, opacity));
        }
        return List.copyOf(frames);
    }

    @Override protected void applyState(boolean enabled, int key) {
        super.applyState(enabled, key);
        if (!enabled) clear();
    }

    private void clear() {
        jumps.clear();
        owner = null;
        level = null;
    }

    @Override protected void readOptions(Properties properties) {
        color = Mth.clamp(number(properties, "color", -1), -1, 0xffffff);
        for (Slider slider : Slider.values()) {
            values[slider.ordinal()] = Mth.clamp(number(properties, slider.key, slider.initial), slider.min, slider.max);
        }
    }

    @Override protected void writeOptions(Properties properties) {
        put(properties, "color", color);
        for (Slider slider : Slider.values()) put(properties, slider.key, value(slider));
    }
}
