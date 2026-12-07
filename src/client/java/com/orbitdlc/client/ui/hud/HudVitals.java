package com.orbitdlc.client.ui.hud;

import brokke.cc.util.animation.Animation;
import brokke.cc.util.animation.Easing;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;

import java.util.ArrayList;
import java.util.List;

import static com.orbitdlc.client.ui.hud.HudLook.*;

final class HudVitals {
    enum Context { NONE, EXPERIENCE, JUMP, LOCATOR }
    private static final int HEALTH = 0xFFDF8495;
    private static final int HUNGER = 0xFFDBA878;
    private static final int ABSORPTION = 0xFFE9C981;
    private static final int XP = 0xFFACC69B;
    private static final int AIR = 0xFF92C4DF;
    private static final int ARMOR = 0xFFB8BDD7;
    private static final int JUMP = 0xFFC2ACE0;
    private static final int TRACK = 0xFF34323B;
    private final Animation health = new Animation();
    private final Animation damageTrail = new Animation();
    private final Animation food = new Animation();
    private final Animation shield = new Animation();
    private final Animation experience = new Animation();
    private final Animation jump = new Animation();
    private final Animation armor = new Animation();
    private final Animation air = new Animation();
    private final Animation mount = new Animation();
    private final Animation extra = new Animation();
    private int level = -1;
    private boolean fresh = true;

    private record Meter(HudIcon icon, String value, float progress, int color) {}
    record Layout(int height, int extraHeight, boolean survival, Context context) {}

    void reset() {
        fresh = true;
        level = -1;
    }

    static boolean survival(Minecraft client) {
        return client.gameMode != null && client.gameMode.canHurtPlayer() && client.getCameraEntity() == client.player;
    }

    static Context context(Minecraft client) {
        if (client.gameMode == null || client.player == null) return Context.NONE;
        var player = client.player;
        var ride = player.jumpableVehicle();
        boolean xp = client.gameMode.hasExperience();
        if (player.connection.getWaypointManager().hasWaypoints()) {
            if (ride != null && (player.getJumpRidingScale() > 0 || ride.getJumpCooldown() > 0)) return Context.JUMP;
            if (xp && player.experienceDisplayStartTick + 100 > player.tickCount) return Context.EXPERIENCE;
            return Context.LOCATOR;
        }
        if (ride != null) return Context.JUMP;
        return xp ? Context.EXPERIENCE : Context.NONE;
    }

    Layout layout(Minecraft client, boolean animated) {
        var player = client.player;
        boolean survival = survival(client);
        Context context = context(client);
        float maxHealth = Math.max(1f, player.getMaxHealth());
        float life = fraction(player.getHealth(), maxHealth);
        update(health, life, animated, 8);
        update(damageTrail, life, animated && life < damageTrail.value(), 3.4f);
        update(food, fraction(player.getFoodData().getFoodLevel(), 20), animated, 7.5f);
        update(shield, fraction(player.getAbsorptionAmount(), maxHealth), animated, 7);
        if (level != player.experienceLevel && !fresh) experience.set(0);
        level = player.experienceLevel;
        update(experience, Math.clamp(player.experienceProgress, 0, 1), animated, 6.5f);
        update(jump, Math.clamp(player.getJumpRidingScale(), 0, 1), animated, 15);
        update(armor, fraction(player.getArmorValue(), 20), animated, 8);
        update(air, fraction(player.getAirSupply(), player.getMaxAirSupply()), animated, 8);
        var vehicle = vehicle(client);
        update(mount, vehicle == null ? 0f : fraction(vehicle.getHealth(), vehicle.getMaxHealth()), animated, 8);
        boolean extras = survival && (player.getArmorValue() > 0 || showsAir(client) || vehicle != null);
        update(extra, extras ? 1f : 0f, animated, 8);
        fresh = false;
        int extraHeight = survival ? Math.round(extra.value() * 14) : 0;
        int contextualHeight = context == Context.EXPERIENCE || context == Context.JUMP
                || context == Context.LOCATOR && client.gameMode.hasExperience() ? 12 : 0;
        return new Layout((survival ? 20 : 0) + extraHeight + contextualHeight, extraHeight, survival, context);
    }

    private void update(Animation animation, float value, boolean animated, float speed) {
        if (fresh || !animated) animation.set(value);
        else animation.animate(value, 0, speed, Easing.CUBIC_OUT);
    }

    void draw(GuiGraphicsExtractor graphics, Minecraft client, Layout layout, int x, int y, int width, float opacity) {
        var player = client.player;
        Font font = client.font;
        int left = x + 8;
        int innerWidth = width - 16;
        if (layout.extraHeight() > 0) {
            var extras = new ArrayList<Meter>(3);
            int armorValue = player.getArmorValue();
            if (armorValue > 0) extras.add(new Meter(HudIcon.ARMOR, Integer.toString(armorValue), armor.value(), ARMOR));
            if (showsAir(client)) extras.add(new Meter(HudIcon.AIR,
                    Integer.toString((Math.max(0, player.getAirSupply()) + 19) / 20) + "s", air.value(), AIR));
            var vehicle = vehicle(client);
            if (vehicle != null) extras.add(new Meter(HudIcon.HEART,
                    points(vehicle.getHealth()) + "/" + points(vehicle.getMaxHealth()), mount.value(), JUMP));
            drawExtras(graphics, font, extras, left, y + layout.extraHeight() - 8, innerWidth, opacity * extra.value());
            y += layout.extraHeight();
        }
        if (layout.survival()) {
            int column = (innerWidth - 10) / 2;
            float absorption = player.getAbsorptionAmount();
            String life = points(player.getHealth()) + "/" + points(player.getMaxHealth());
            if (absorption > 0f) life += " +" + points(absorption);
            int lifeColor = player.hasEffect(MobEffects.WITHER) ? 0xFFB4A2C2
                    : player.hasEffect(MobEffects.POISON) ? 0xFFAFCA83 : HEALTH;
            vital(graphics, font, HudIcon.HEART, life, left, y, column, health.value(), lifeColor, opacity);
            fill(graphics, left, y + 14, column, 3, damageTrail.value(), 0xFF64444F, opacity, health.value());
            if (shield.value() > 0) fill(graphics, left, y + 14, column, 1, shield.value(), ABSORPTION, opacity, 0);
            int hunger = player.getFoodData().getFoodLevel();
            int hungerColor = player.hasEffect(MobEffects.HUNGER) ? 0xFFBAC582 : HUNGER;
            vital(graphics, font, HudIcon.FOOD, hunger + "/20", left + column + 10, y, column, food.value(), hungerColor, opacity);
            y += 20;
        }
        if (layout.context() == Context.EXPERIENCE || layout.context() == Context.JUMP
                || layout.context() == Context.LOCATOR && client.gameMode.hasExperience()) {
            boolean jumping = layout.context() == Context.JUMP;
            int color = jumping ? JUMP : XP;
            String value = jumping ? points(jump.value() * 100) + "%" : "Lv " + level;
            (jumping ? HudIcon.JUMP : HudIcon.EXPERIENCE).draw(graphics, left + 4, y + 5, color, opacity);
            int right = x + width - 8;
            int valueX = right - measure(font, value);
            label(graphics, font, value, valueX, y + 5, alpha(color, opacity));
            bar(graphics, left + 12, y + 4, valueX - left - 18, 3, jumping ? jump.value() : experience.value(), color, opacity);
        }
    }

    private static void drawExtras(GuiGraphicsExtractor graphics, Font font, List<Meter> meters,
                                   int x, int y, int width, float opacity) {
        if (meters.isEmpty() || opacity < .02f) return;
        int column = width / meters.size();
        for (var meter : meters) {
            meter.icon().draw(graphics, x + 4, y, meter.color(), opacity);
            label(graphics, font, meter.value(), x + 11, y, alpha(MUTED, opacity));
            int widthUsed = 16 + measure(font, meter.value());
            int barWidth = Math.min(32, column - widthUsed - 6);
            if (barWidth > 4) bar(graphics, x + widthUsed, y - 1, barWidth, 2, meter.progress(), meter.color(), opacity);
            x += column;
        }
    }

    private static void vital(GuiGraphicsExtractor graphics, Font font, HudIcon icon, String label, int x, int y,
                              int width, float progress, int color, float opacity) {
        icon.draw(graphics, x + 4, y + 7, color, opacity);
        HudLook.label(graphics, font, label, x + width - measure(font, label), y + 7, alpha(TEXT, opacity));
        bar(graphics, x, y + 14, width, 3, progress, color, opacity);
    }

    private static void bar(GuiGraphicsExtractor graphics, int x, int y, int width, int height,
                            float value, int color, float opacity) {
        shape(graphics, x, y, width, height, 2, alpha(TRACK, opacity));
        fill(graphics, x, y, width, height, value, color, opacity, 0);
    }

    private static void fill(GuiGraphicsExtractor graphics, int x, int y, int width, int height,
                             float value, int color, float opacity, float start) {
        int first = Math.round(width * start);
        int end = Math.round(width * value);
        if (end > first) shape(graphics, x + first, y, end - first, height, 2, alpha(color, opacity));
    }

    private static float fraction(float value, float max) { return Math.clamp(value / Math.max(1f, max), 0f, 1f); }
    private static String points(float value) { return Integer.toString((int) Math.ceil(Math.max(0f, value))); }
    private static boolean showsAir(Minecraft client) {
        return client.player.isUnderWater() || client.player.getAirSupply() < client.player.getMaxAirSupply();
    }
    private static LivingEntity vehicle(Minecraft client) {
        return client.player.getVehicle() instanceof LivingEntity living && living.showVehicleHealth() ? living : null;
    }
}
