package dev.orbitvisual.module;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Properties;

public final class KillEffectModule extends VisualModule {
    // The damage packet and its corresponding death event normally arrive in the same tick.
    private static final int CONFIRM_TICKS = 2;
    public enum Mode {
        BLACK_HOLE("Чёрная дыра", 0xffaa62, 44), RAGDOLL("Рэгдолл", 0xa2becf, 60),
        FREEZE("Заморожение", 0x8be4ff, 46), PHOENIX("Феникс", 0xff743e, 46),
        ASCEND("Улёт в небо", 0xffe6a1, 50), GLITCH("Глитч", 0xe881fa, 32);

        public final String label;
        public final int color;
        final int duration;
        Mode(String label, int color, int duration) {
            this.label = label;
            this.color = color;
            this.duration = duration;
        }
    }

    record Effect(LivingEntity victim, Vec3 origin, float height, float width, float seed, int start,
                  Mode mode, KillModel model, KillRagdoll ragdoll) {}
    record Frame(Effect effect, float progress, Matrix4f[] bones) {}
    private final HashMap<LivingEntity, Integer> hits = new HashMap<>();
    private final ArrayList<Effect> active = new ArrayList<>();
    private Mode mode = Mode.BLACK_HOLE;
    private ClientLevel level;
    private LocalPlayer owner;
    private int tick;

    public KillEffectModule(Path config) {
        super(config, "killEffect", "Kill Effect");
        load();
    }
    public Mode mode() { return mode; }
    public void setMode(Mode next) {
        if (mode != next) { mode = next; changed(); }
    }
    public void damage(Minecraft client, LivingEntity victim, boolean ownHit) {
        sync(client);
        if (!ownHit) hits.remove(victim);
        else if (enabled() && owner != null && victim != owner && victim.level() == level && !victim.isSpectator())
            hits.put(victim, tick);
    }
    public void death(Minecraft client, LivingEntity victim) {
        sync(client);
        Integer last = hits.remove(victim);
        if (enabled() && last != null && tick - last <= CONFIRM_TICKS) spawn(client, victim);
    }
    private void spawn(Minecraft client, LivingEntity victim) {
        if (active.stream().anyMatch(e -> e.victim == victim)) return;
        var dimensions = victim.getDimensions(victim.getPose() == Pose.DYING ? Pose.STANDING : victim.getPose());
        float height = Math.clamp(dimensions.height(), .35f, 6f);
        float width = Math.clamp(dimensions.width(), .25f, 5f);
        var origin = victim.position();
        var model = mode == Mode.BLACK_HOLE || mode == Mode.PHOENIX ? null : KillModel.capture(client, victim, width, height);
        var ragdoll = mode == Mode.RAGDOLL ? new KillRagdoll(model, origin.subtract(owner.position()), victim.getId()) : null;
        if (active.size() >= 12) active.removeFirst();
        active.add(new Effect(victim, origin, height, width, (victim.getUUID().hashCode() & 65535) / 65535f,
                tick, mode, model, ragdoll));
    }
    void advance(Minecraft client) {
        sync(client);
        if (!enabled() || owner == null || level == null || client.isPaused()) return;
        tick++;
        for (var it = hits.entrySet().iterator(); it.hasNext();) {
            var entry = it.next();
            var victim = entry.getKey();
            if (tick - entry.getValue() > CONFIRM_TICKS || victim.isRemoved()) it.remove();
            else if (victim.deathTime > 0) {
                it.remove();
                spawn(client, victim);
            }
        }
        active.removeIf(effect -> tick - effect.start >= effect.mode.duration);
        for (var e : active) if (e.ragdoll != null) e.ragdoll.step(level, owner, e.origin);
    }
    List<Frame> frames(ClientLevel current, float partial) {
        if (!enabled() || level != current || active.isEmpty()) return List.of();
        var result = new ArrayList<Frame>(active.size());
        for (var e : active) {
            float age = Math.max(0, tick - e.start - 1 + partial);
            result.add(new Frame(e, age / e.mode.duration, e.ragdoll == null ? null : e.ragdoll.pose(partial)));
        }
        return List.copyOf(result);
    }
    public boolean replaces(LivingEntity victim) {
        if (!enabled() || !victim.isDeadOrDying()) return false;
        for (var e : active) if (e.victim == victim && e.model != null) return true;
        return false;
    }
    private void sync(Minecraft client) {
        if (level != client.level || owner != client.player) {
            hits.clear();
            active.clear();
            tick = 0;
            level = client.level;
            owner = client.player;
        }
    }
    @Override protected void applyState(boolean enabled, int key) {
        super.applyState(enabled, key);
        if (!enabled) { hits.clear(); active.clear(); }
    }
    @Override protected void readOptions(Properties p) {
        try { mode = Mode.valueOf(read(p, "mode", Mode.BLACK_HOLE.name())); }
        catch (IllegalArgumentException ignored) { mode = Mode.BLACK_HOLE; }
    }
    @Override protected void writeOptions(Properties p) { put(p, "mode", mode.name()); }
}
