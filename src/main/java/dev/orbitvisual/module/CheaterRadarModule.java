package dev.orbitvisual.module;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.util.ARGB;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

public final class CheaterRadarModule extends SliderModule {
    private final Map<RemotePlayer, CombatTrace> traces = new HashMap<>();
    private ClientLevel level;

    public CheaterRadarModule(Path config) {
        super(config, "cheaterRadar", "CheaterRadar",
                new Slider("minimumHits", "Точность за 10 секунд", "Минимум взмахов", 5, 24, 8, ""),
                new Slider("minimumSnaps", "Ротации за 10 секунд", "Поворотов на цель", 3, 10, 4, ""),
                new Slider("cooldown", "Уведомления", "Пауза для игрока", 15, 180, 60, " с"));
    }

    @Override protected void applyState(boolean enabled, int key) {
        if (!enabled && traces != null) {
            traces.clear();
            level = null;
        }
        super.applyState(enabled, key);
    }

    private static long now() { return System.nanoTime() / 1_000_000L; }

    private void world(ClientLevel current) {
        if (level != current) {
            traces.clear();
            level = current;
        }
    }

    private CombatTrace trace(Entity entity, long now) {
        if (!enabled() || !(entity instanceof RemotePlayer player) || !player.isAlive() || player.isSpectator()) return null;
        world((ClientLevel) player.level());
        return traces.computeIfAbsent(player, ignored -> new CombatTrace(now));
    }

    public void swing(Entity entity) {
        long now = now();
        var trace = trace(entity, now);
        if (trace != null) trace.swing(now);
    }

    public void damage(Entity attacker, Entity victim) {
        if (!(victim instanceof Player) || victim == attacker) return;
        long now = now();
        var trace = trace(attacker, now);
        if (trace != null) trace.hit(now, attacker.getEyePosition(), victim.getBoundingBox());
    }

    public void rotate(Entity entity, float yaw, float pitch) {
        long now = now();
        var trace = trace(entity, now);
        if (trace != null) trace.rotation(now, yaw, pitch);
    }

    public void forget(Entity entity) { traces.remove(entity); }

    public void tick(Minecraft client) {
        if (!enabled()) return;
        world(client.level);
        long now = now();
        for (var it = traces.entrySet().iterator(); it.hasNext();) {
            var entry = it.next();
            var player = entry.getKey();
            if (player.isRemoved() || !player.isAlive() || player.isSpectator()) {
                it.remove();
                continue;
            }
            String reason = entry.getValue().alert(now, value(0), value(1), value(2));
            if (reason != null) client.gui.hud.getChat().addClientSystemMessage(message(player.getGameProfile().name(), reason));
        }
    }

    static Component message(String player, String reason) {
        var theme = ThemeModule.active();
        var line = Component.empty();
        String brand = "OrbitVisual";
        for (int i = 0; i < brand.length(); i++) {
            int color = ARGB.srgbLerp(i / (float)(brand.length() - 1), 0xff000000 | theme.accent, 0xff000000 | theme.hud);
            line.append(Component.literal(brand.substring(i, i + 1)).withColor(color & 0xffffff));
        }
        line.append(": Обнаружен читер " + player + "!");
        return line.withStyle(style -> style.withHoverEvent(new HoverEvent.ShowText(Component.literal("Признак по данным клиента · " + reason))));
    }
}
