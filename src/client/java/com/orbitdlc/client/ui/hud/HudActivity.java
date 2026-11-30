package com.orbitdlc.client.ui.hud;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

final class HudActivity {
    private static final long TOAST_LIFE = 3_400_000_000L;
    static final HudLook.Icon CHECK = HudIcon.CHECK;
    static final HudLook.Icon INFO = HudIcon.INFO;
    private static final Map<String, Bind> BINDS = Map.of(
            "gui", new Bind("ClickGUI", HudIcon.KEYBOARD, false),
            "click_pearl", new Bind("Click Pearl", HudLook.item(Items.ENDER_PEARL), true),
            "quick_rocket", new Bind("Quick Rocket", HudLook.item(Items.FIREWORK_ROCKET), true),
            "mace_swap", new Bind("Mace Swap", HudLook.item(Items.MACE), true),
            "elytra_swap", new Bind("Elytra Swap", HudLook.item(Items.ELYTRA), true),
            "cs_knives_inspect", new Bind("Inspect Knife", HudIcon.KNIFE, false),
            "world_lyrics_restart", new Bind("Restart Lyrics", HudIcon.WAVEFORM, false));
    private static final class CooldownItems {
        private static final List<TrackedItem> TRACKED = List.of(
                new TrackedItem(new ItemStack(Items.ENDER_PEARL), "Ender pearl"),
                new TrackedItem(new ItemStack(Items.GOLDEN_APPLE), "Golden apple"),
                new TrackedItem(new ItemStack(Items.ENCHANTED_GOLDEN_APPLE), "Enchanted golden apple"),
                new TrackedItem(new ItemStack(Items.TOTEM_OF_UNDYING), "Totem"),
                new TrackedItem(new ItemStack(Items.FIREWORK_ROCKET), "Firework rocket"));
    }

    private record Bind(String label, HudLook.Icon icon, boolean quick) {}
    private record TrackedItem(ItemStack item, String label) {}
    record Toast(HudLook.Pill pill, long time) {}
    record Badge(String key, HudLook.Pill pill) {}

    private final ArrayDeque<Toast> notifications = new ArrayDeque<>();
    private final Map<Holder<MobEffect>, Integer> effects = new LinkedHashMap<>();
    private final Map<TrackedItem, Integer> cooldowns = new LinkedHashMap<>();
    private net.minecraft.client.player.LocalPlayer player;

    void tick(Minecraft client, boolean notify) {
        if (player != client.player) {
            clear();
            player = client.player;
        }
        if (player == null) return;
        long now = System.nanoTime();
        notifications.removeIf(toast -> now - toast.time >= TOAST_LIFE);
        if (notify) updateEffects();
        else effects.clear();
        updateCooldowns(notify);
    }

    void clear() {
        notifications.clear();
        effects.clear();
        cooldowns.clear();
        player = null;
    }

    void notice(HudLook.Icon icon, String text, String suffix) {
        if (notifications.size() >= 3) notifications.removeFirst();
        notifications.addLast(new Toast(new HudLook.Pill(icon, text, suffix), System.nanoTime()));
    }

    List<Toast> notifications() { return List.copyOf(notifications); }

    List<Badge> cooldowns() {
        return cooldowns.entrySet().stream().map(entry -> new Badge(entry.getKey().label,
                new HudLook.Pill(HudLook.item(entry.getKey().item), String.valueOf((entry.getValue() + 19) / 20), "s"))).toList();
    }

    private void updateEffects() {
        var current = new LinkedHashMap<Holder<MobEffect>, Integer>();
        for (var effect : player.getActiveEffects()) current.put(effect.getEffect(), effect.getDuration());
        effects.forEach((effect, ticks) -> {
            if (ticks >= 0 && ticks <= 3 && !current.containsKey(effect)) {
                notice(effectIcon(effect), effect.value().getDisplayName().getString(), "ended");
            }
        });
        effects.clear();
        effects.putAll(current);
    }

    private void updateCooldowns(boolean notify) {
        var tracker = player.getCooldowns();
        for (var item : CooldownItems.TRACKED) {
            var instance = tracker.cooldowns.get(tracker.getCooldownGroup(item.item));
            int remaining = instance == null ? 0 : instance.endTime() - tracker.tickCount;
            if (remaining > 0) {
                cooldowns.put(item, remaining);
            } else {
                Integer previous = cooldowns.remove(item);
                if (notify && previous != null && previous <= 2) {
                    notice(HudLook.item(item.item), item.label + " cooldown", "ended");
                }
            }
        }
    }

    static List<HudLook.Row> keyRows(Minecraft client) {
        var rows = new ArrayList<HudLook.Row>();
        for (KeyMapping key : client.options.keyMappings) {
            var bind = bind(key);
            if (bind != null) rows.add(new HudLook.Row(bind.icon, bind.label, keyLabel(key)));
        }
        return rows;
    }

    static List<Badge> quickKeys(Minecraft client) {
        var pills = new ArrayList<Badge>();
        for (KeyMapping key : client.options.keyMappings) {
            var bind = bind(key);
            if (bind != null && bind.quick) pills.add(new Badge(key.getName(), new HudLook.Pill(bind.icon, keyLabel(key))));
        }
        return pills;
    }

    private static Bind bind(KeyMapping key) {
        String name = key.getName();
        return key.isUnbound() || !name.startsWith("key.orbitdlc.") ? null : BINDS.get(name.substring("key.orbitdlc.".length()));
    }

    private static String keyLabel(KeyMapping key) {
        return switch (key.saveString()) {
            case "key.mouse.left" -> "M1";
            case "key.mouse.right" -> "M2";
            case "key.mouse.middle" -> "M3";
            case "key.keyboard.left.shift" -> "LShift";
            case "key.keyboard.right.shift" -> "RShift";
            default -> key.getTranslatedKeyMessage().getString();
        };
    }

    static HudLook.Icon effectIcon(Holder<MobEffect> effect) {
        return effect.unwrapKey().map(key -> HudLook.texture(Identifier.fromNamespaceAndPath(
                key.identifier().getNamespace(), "textures/mob_effect/" + key.identifier().getPath() + ".png")))
                .orElse(INFO);
    }

    static String minutes(int seconds) {
        return String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
    }
}
