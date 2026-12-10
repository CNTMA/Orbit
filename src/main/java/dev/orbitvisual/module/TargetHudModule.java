package dev.orbitvisual.module;

import dev.orbitvisual.OrbitVisual;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

import java.nio.file.Path;
import java.util.Objects;
import java.util.Properties;

public final class TargetHudModule extends VisualModule {
    public static final int MIN_SQUARE_SIZE = 50, MAX_SQUARE_SIZE = 300, DEFAULT_SQUARE_SIZE = 150;
    private static final long HOLD_NANOS = 5_000_000_000L;
    private static final long FADE_NANOS = 450_000_000L;

    public enum Mode {
        SOULS("Души"), INVOKER("Сферы инвокера"), JELLO("Джелло"),
        CRYSTALS("Кристалы"), SQUARE("Квадрат"), SNAKE("Змейка");

        public final String label;
        Mode(String label) { this.label = label; }
    }

    public record Frame(Vec3 center, float width, float height, float opacity, double seconds, int color, Mode mode,
                        float squareScale) {
        public Frame(Vec3 center, float width, float height, float opacity, double seconds, int color, Mode mode) {
            this(center, width, height, opacity, seconds, color, mode, DEFAULT_SQUARE_SIZE / 100f);
        }
    }

    private Mode mode = Mode.SOULS;
    private int squareSize = DEFAULT_SQUARE_SIZE;
    private LivingEntity target;
    private long acquiredAt;
    private long lastSeen;

    public TargetHudModule(Path config) {
        super(config, "targetHud", "TargetESP");
        load();
        save();
    }

    public Mode mode() { return mode; }

    public int squareSize() { return squareSize; }

    public void setSquareSize(int percent) {
        int next = Mth.clamp(percent, MIN_SQUARE_SIZE, MAX_SQUARE_SIZE);
        if (squareSize == next) return;
        squareSize = next;
        markDirty();
    }

    public void setMode(Mode next) {
        if (next == mode) return;
        mode = Objects.requireNonNull(next);
        changed();
    }

    public void tick(Minecraft client) {
        updateTarget(client, System.nanoTime());
    }

    public LivingEntity hudTarget(Minecraft client) {
        updateTarget(client, System.nanoTime());
        return target;
    }

    private boolean tracksTarget() {
        HudModule hud = OrbitVisual.hud();
        return enabled() || hud != null && hud.enabled() && hud.shows(HudModule.Widget.TARGET);
    }

    private void updateTarget(Minecraft client, long now) {
        if (!tracksTarget() || client.level == null || client.player == null || !client.player.isAlive()) {
            target = null;
            return;
        }
        if (target != null && (now - lastSeen >= HOLD_NANOS || !eligible(client, target))) target = null;
        if (client.gui.screen() == null && client.gui.overlay() == null
                && client.hitResult instanceof EntityHitResult hit && hit.getEntity() instanceof LivingEntity living
                && eligible(client, living)) {
            if (living != target) acquiredAt = now;
            target = living;
            lastSeen = now;
        }
    }

    private static boolean eligible(Minecraft client, LivingEntity entity) {
        if (entity.level() != client.level || entity == client.player || entity == client.getCameraEntity()
                || entity.isRemoved() || entity.isSpectator() || entity.isInvisibleTo(client.player)) return false;
        if (entity.isAlive()) return true;
        // Some servers only synchronize a usable player health value via the scoreboard.
        if (!(entity instanceof Player) || entity.deathTime != 0) return false;
        var health = TargetHealth.read(entity);
        return health.known() && health.value() > 0;
    }

    public Frame frame(float partialTick) {
        if (!enabled()) return null;
        var client = Minecraft.getInstance();
        long now = System.nanoTime();
        updateTarget(client, now);
        if (target == null || client.gui.screen() != null || client.gui.overlay() != null) return null;
        var bounds = target.getBoundingBox();
        var center = target.getPosition(partialTick).add(bounds.getCenter().subtract(target.position()));
        if (mode == Mode.SQUARE) {
            double height = bounds.getYsize();
            double belowEyes = target instanceof Player
                    ? (target.getPose() == Pose.CROUCHING ? 0.28 : 0.23) * target.getScale()
                    : Math.min(height * 0.10, 0.14 * target.getScale());
            double neckHeight = Mth.clamp(target.getEyeHeight() - belowEyes, height * 0.25, height * 0.92);
            center = center.add(0, neckHeight - height * 0.5, 0);
        }
        float fadeIn = Mth.clamp((now - acquiredAt) / 180_000_000f, 0, 1);
        float fadeOut = Mth.clamp((HOLD_NANOS - (now - lastSeen)) / (float) FADE_NANOS, 0, 1);
        float opacity = Math.min(fadeIn, fadeOut);
        return new Frame(center, (float) Math.max(bounds.getXsize(), bounds.getZsize()), (float) bounds.getYsize(),
                opacity * opacity * (3 - 2 * opacity), (now - acquiredAt) * 1.0e-9,
                0xff000000 | ThemeModule.active().accent, mode, squareSize / 100f);
    }

    @Override protected void applyState(boolean enabled, int key) {
        super.applyState(enabled, key);
        if (!tracksTarget()) target = null;
    }

    @Override protected void readOptions(Properties properties) {
        squareSize = Mth.clamp(number(properties, "squareSize", DEFAULT_SQUARE_SIZE), MIN_SQUARE_SIZE, MAX_SQUARE_SIZE);
        String saved = read(properties, "mode", Mode.SOULS.name());
        for (Mode option : Mode.values()) {
            if (option.name().equals(saved)) {
                mode = option;
                return;
            }
        }
        mode = Mode.SOULS;
        markDirty();
    }

    @Override protected void writeOptions(Properties properties) {
        put(properties, "mode", mode.name());
        put(properties, "squareSize", squareSize);
    }
}
