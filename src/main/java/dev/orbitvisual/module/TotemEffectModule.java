package dev.orbitvisual.module;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.ThreadLocalRandom;

public final class TotemEffectModule extends VisualModule {
    public enum Mode {
        PHOENIX("Феникс", 0xff9a42, 44),
        EXPLOSION("Взрыв", 0xff6742, 30),
        SOUL("Душа", 0x84e8f4, 54);

        public final String label;
        public final int color;
        final int duration;

        Mode(String label, int color, int duration) {
            this.label = label;
            this.color = color;
            this.duration = duration;
        }
    }

    private record Burst(Vec3 origin, float height, float width, float seed, Mode mode, int start, boolean own) {}
    public record Frame(Vec3 origin, float height, float width, float progress, float seed, Mode mode, boolean firstPerson) {}

    private final ArrayList<Burst> bursts = new ArrayList<>();
    private Mode mode = Mode.PHOENIX;
    private ClientLevel level;
    private LocalPlayer owner;
    private int tick;

    public TotemEffectModule(Path path) {
        super(path, "totemEffect", "Totem Effect");
        load();
    }

    public Mode mode() { return mode; }

    public void setMode(Mode next) {
        if (mode != next) {
            mode = next;
            changed();
        }
    }

    public void onTotem(Minecraft client, LivingEntity entity) {
        sync(client);
        if (!enabled() || owner == null || level == null || entity.level() != level) return;
        if (bursts.size() >= 16) bursts.removeFirst();
        bursts.add(new Burst(entity.position(), Math.clamp(entity.getBbHeight(), .4f, 4f),
                Math.clamp(entity.getBbWidth(), .3f, 4f), ThreadLocalRandom.current().nextFloat(),
                mode, tick, entity == owner));
    }

    void advance(Minecraft client) {
        sync(client);
        if (bursts.isEmpty() || client.isPaused()) return;
        tick++;
        bursts.removeIf(b -> tick - b.start >= b.mode.duration);
    }

    public List<Frame> frames(ClientLevel current, float partial, boolean firstPerson) {
        if (bursts.isEmpty() || current != level || !enabled()) return List.of();
        var frames = new ArrayList<Frame>(bursts.size());
        boolean usingOwnCamera = firstPerson && Minecraft.getInstance().getCameraEntity() == owner;
        for (Burst burst : bursts) {
            boolean localView = burst.own && usingOwnCamera;
            float age = Math.clamp(tick - burst.start - 1 + partial, 0f, burst.mode.duration);
            frames.add(new Frame(localView ? owner.getPosition(partial) : burst.origin,
                    burst.height, burst.width, age / burst.mode.duration, burst.seed, burst.mode, localView));
        }
        return List.copyOf(frames);
    }

    private void sync(Minecraft client) {
        if (client.level != level || client.player != owner) {
            bursts.clear();
            level = client.level;
            owner = client.player;
            tick = 0;
        }
    }

    @Override protected void applyState(boolean enabled, int key) {
        super.applyState(enabled, key);
        if (!enabled) bursts.clear();
    }

    @Override protected void readOptions(Properties p) {
        try { mode = Mode.valueOf(read(p, "mode", Mode.PHOENIX.name())); }
        catch (IllegalArgumentException ignored) { mode = Mode.PHOENIX; }
    }

    @Override protected void writeOptions(Properties p) { put(p, "mode", mode.name()); }
}
