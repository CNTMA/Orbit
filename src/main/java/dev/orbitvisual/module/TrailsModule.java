package dev.orbitvisual.module;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;

import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Properties;

public final class TrailsModule extends SliderModule {
    record Sample(Vec3 pos, Vec3 side, double distance, double tick) {
        Sample between(Sample next, double t) {
            return new Sample(pos.lerp(next.pos, t), side.lerp(next.side, t),
                    distance + (next.distance - distance) * t, tick + (next.tick - tick) * t);
        }
    }

    record Frame(List<Sample> samples, double now, double life, double width, int density,
                 double starSize, int color, int secondary) {}

    private final ArrayDeque<Sample> path = new ArrayDeque<>();
    private List<Sample> snapshot = List.of();
    private LocalPlayer owner;
    private ClientLevel level;
    private boolean hideFirstPerson;

    public TrailsModule(Path config) {
        super(config, "trails", "Trails",
                new Slider("duration", "Ленты", "Длительность следа", 300, 3000, 1550, " мс"),
                new Slider("width", "Ленты", "Ширина лент", 40, 180, 100, "%"),
                new Slider("density", "Звёзды", "Звёзд на блок", 0, 8, 4, ""),
                new Slider("size", "Звёзды", "Размер звёзд", 40, 200, 100, "%"));
    }

    public boolean firstPerson() { return !hideFirstPerson; }
    public void toggleFirstPerson() { hideFirstPerson = !hideFirstPerson; changed(); }
    @Override protected void readOptions(Properties properties) {
        super.readOptions(properties);
        hideFirstPerson = !flag(properties, "firstPerson", true);
    }
    @Override protected void writeOptions(Properties properties) {
        super.writeOptions(properties);
        put(properties, "firstPerson", firstPerson());
    }

    void tick(Minecraft client) {
        var player = client.player;
        if (!enabled() || player == null || !player.isAlive() || player.isSpectator() || client.level == null) {
            if (owner != null) {
                path.clear();
                snapshot = List.of();
                owner = null;
                level = null;
            }
            return;
        }
        var pos = player.position().add(0, player.getBbHeight() * .47, 0);
        int tick = player.tickCount;
        var last = path.peekLast();
        if (owner != player || level != client.level || last == null || pos.distanceToSqr(last.pos) > 36
                || tick < last.tick || tick - last.tick > 2) {
            owner = player;
            level = client.level;
            path.clear();
            last = null;
        } else if (tick == last.tick) return;

        var side = last == null ? new Vec3(1, 0, 0) : last.side;
        double distance = 0;
        if (last != null) {
            var delta = pos.subtract(last.pos);
            distance = last.distance + delta.length();
            double horizontal = Math.hypot(delta.x, delta.z);
            if (horizontal > .015) {
                var normal = new Vec3(delta.z / horizontal, 0, -delta.x / horizontal);
                // Preserve the ribbon edges when the player doubles back.
                if (normal.dot(side) < 0) normal = normal.scale(-1);
                side = side.lerp(normal, .65).normalize();
            }
        }
        if (last != null && distance == path.getFirst().distance) path.clear();
        path.addLast(new Sample(pos, side, distance, tick));
        while (path.getFirst().tick < tick - value(0) / 50.0 - 2) path.removeFirst();
        snapshot = List.copyOf(path);
    }

    Frame frame(ClientLevel currentLevel, float partialTick) {
        if (!enabled() || currentLevel != level || snapshot.size() < 2) return null;
        var last = snapshot.getLast();
        if (last.distance - snapshot.getFirst().distance < .012) return null;
        var theme = ThemeModule.active();
        return new Frame(snapshot, last.tick - 1 + Math.clamp(partialTick, 0, 1),
                value(0) / 50.0, value(1) / 100.0, value(2), value(3) / 100.0, theme.accent, theme.hud);
    }
}
