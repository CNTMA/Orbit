package dev.orbitvisual.gui;

import dev.orbitvisual.module.TargetHealth;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.ARGB;
import net.minecraft.world.entity.LivingEntity;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayDeque;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;

final class TargetCard {
    static final int WIDTH = 194, HEIGHT = 64;
    private static final int STARS_PER_HIT = 10, STAR_LIFETIME_MS = 680;
    private final DecimalFormat decimals = new DecimalFormat("0.#", DecimalFormatSymbols.getInstance(Locale.forLanguageTag("ru")));
    private final ArrayDeque<Star> stars = new ArrayDeque<>();
    private LivingEntity displayed;
    private int sampledTick;
    private String name, label;
    private float fraction, animatedFraction;

    void clear() {
        displayed = null;
        label = null;
        stars.clear();
    }

    boolean shows(LivingEntity victim) {
        return displayed == victim;
    }

    LivingEntity resolve(LivingEntity tracked, ClientLevel level, long now) {
        while (!stars.isEmpty() && now - stars.getFirst().born >= STAR_LIFETIME_MS) stars.removeFirst();
        if (tracked == null && !stars.isEmpty() && displayed != null && displayed.level() == level) return displayed;
        if (displayed != tracked) {
            clear();
            displayed = tracked;
        }
        return tracked;
    }

    void hit(LivingEntity victim, long now) {
        if (displayed != victim) {
            clear();
            displayed = victim;
        }
        var random = ThreadLocalRandom.current();
        double phase = random.nextDouble(Math.PI * 2);
        while (stars.size() > 2 * STARS_PER_HIT) stars.removeFirst();
        for (int i = 0; i < STARS_PER_HIT; i++) {
            double angle = phase + (i + random.nextDouble(-.22, .22)) * Math.PI * 2 / STARS_PER_HIT;
            stars.addLast(new Star(now, (float) Math.cos(angle), (float) Math.sin(angle), random.nextFloat(23, 48),
                    random.nextFloat(5, 10), random.nextFloat(-4, 4), random.nextFloat()));
        }
    }

    private record Star(long born, float dx, float dy, float distance, float radius, float spin, float brightness) {}

    void draw(OrbitGraphics g, LivingEntity target, float seconds, long now) {
        boolean changed = label == null;
        if (changed || sampledTick != target.tickCount) {
            sampledTick = target.tickCount;
            var health = TargetHealth.read(target);
            String fullName = target instanceof AbstractClientPlayer player
                    ? player.getGameProfile().name() : target.getName().getString();
            name = AtlasFont.MEDIUM.fit(fullName, 16, 120);
            String amount = health.known() ? decimals.format(health.value()) + (health.percent() ? "%" : "") : "—";
            label = AtlasFont.REGULAR.fit("HP: " + amount, 14, 120);
            fraction = health.fraction();
        }
        animatedFraction = changed ? fraction : Motion.approach(animatedFraction, fraction, seconds, 18);
        g.panelGlass(WIDTH, HEIGHT);
        if (target instanceof AbstractClientPlayer player) {
            g.face(player.getSkin().body().texturePath(), 6, 6, 52, true);
        } else {
            g.round(6, 6, 52, 52, 7, 0x6623303c);
            g.mobPortrait(target, 6, 6, 52);
        }
        g.round(67, 42, 120, 18, 7, 0xff1b3c45);
        float width = 120 * animatedFraction;
        if (width > .01f) g.roundHorizontalGradient(67, 42, width, 18, Math.min(7, width * .5f), 0xff106354, 0xff00fceb);
        for (Star star : stars) {
            float t = Math.clamp((now - star.born) / (float) STAR_LIFETIME_MS, 0, 1);
            float travel = 18 + star.distance * t * (2 - t);
            float x = 32 + star.dx * travel, y = 31 + star.dy * travel - 12 * t + 21 * t * t;
            int color = ARGB.color(Math.round(255 * (1 - t * t)), g.accentLight(.34f + .62f * star.brightness));
            g.star(x, y, star.radius * (1 - .65f * t), star.spin * (.25f + t), color);
        }
        AtlasFont.MEDIUM.draw(g, name, 67, 15, 16, 0xfffafbff);
        AtlasFont.REGULAR.draw(g, label, 67, 31, 14, 0xffeceff4);
    }
}
