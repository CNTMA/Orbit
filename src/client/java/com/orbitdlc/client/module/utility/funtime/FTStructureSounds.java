package com.orbitdlc.client.module.utility.funtime;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

final class FTStructureSounds {
    enum Kind { TRAP, PLAST }

    private record Cue(Identifier sound, float volume, float pitch) {
        boolean matches(Heard heard) {
            return sound.equals(heard.sound) && Math.abs(volume - heard.volume) <= 0.06f
                    && Math.abs(pitch - heard.pitch) <= 0.06f;
        }
    }

    private record Heard(Identifier sound, float volume, float pitch, long time) {}

    private record Signature(Kind kind, int seconds, List<Cue> cues) {
        List<Heard> match(List<Heard> sounds) {
            if (sounds.size() < cues.size()) return List.of();
            var available = new ArrayList<>(sounds);
            var matched = new ArrayList<Heard>(cues.size());
            for (var cue : cues) {
                int index = 0;
                while (index < available.size() && !cue.matches(available.get(index))) index++;
                if (index == available.size()) return List.of();
                matched.add(available.remove(index));
            }
            return matched;
        }
    }

    record Placement(Kind kind, int seconds, BlockPos block, long time) {}

    private static final Identifier DRAGON_GROWL = Identifier.withDefaultNamespace("entity.ender_dragon.growl");
    private static final Cue EVOKER_FANGS = cue("entity.evoker_fangs.attack", .5f, .85f);
    private static final Cue TOAST = cue("ui.toast.challenge_complete", .35f, 1.5f);
    private static final Cue GROWL = cue("entity.ender_dragon.growl", .2f, 1.5f);
    private static final Cue DRAGON_HURT = cue("entity.ender_dragon.hurt", .6f, .5f);
    private static final Cue PISTON = cue("block.piston.extend", .7f, .5f);
    private static final Cue WITHER = cue("entity.wither.break_block", .7f, 1f);
    private static final List<Signature> SIGNATURES = List.of(
            signature(Kind.TRAP, 30, cue("entity.wither.break_block", .5f, 1f), EVOKER_FANGS, TOAST, GROWL),
            signature(Kind.PLAST, 20, WITHER, EVOKER_FANGS, TOAST, GROWL),
            trap(cue("entity.wither.ambient", .7f, .5f), cue("entity.zombie_villager.converted", .55f, .85f), DRAGON_HURT),
            trap(WITHER, DRAGON_HURT),
            trap(DRAGON_HURT, cue("block.piston.extend", .6f, .5f)),
            trap(PISTON),
            trap(cue("entity.blaze.shoot", .7f, 1f), cue("entity.ghast.hurt", .6f, .5f), cue("block.piston.contract", .45f, .5f)),
            trap(cue("entity.blaze.hurt", .7f, .5f), cue("entity.ender_dragon.flap", .7f, .85f), cue("block.shulker_box.close", .6f, 1.5f)),
            trap(cue("block.beacon.power_select", .7f, 1f), cue("entity.phantom.ambient", .6f, .5f), cue("entity.ender_dragon.hurt", .55f, .5f)),
            trap(cue("item.armor.equip_netherite", .7f, .5f), cue("block.piston.contract", .45f, 1.5f), cue("entity.skeleton.death", .45f, .5f)),
            trap(PISTON, cue("entity.evoker.cast_spell", .7f, .85f), DRAGON_HURT),
            trap(cue("entity.lightning_bolt.impact", .25f, .75f), cue("entity.blaze.shoot", .6f, .75f), cue("block.lava.pop", .7f, .5f)),
            trap(cue("entity.enderman.ambient", .7f, .5f), cue("entity.ender_dragon.flap", .7f, .85f), cue("block.shulker_box.close", .6f, .5f)),
            trap(cue("item.armor.equip_netherite", .35f, .65f), cue("block.piston.extend", .45f, .75f)),
            trap(cue("block.glass.break", .7f, 2f), cue("block.snow.break", .2f, 1.5f)),
            trap(cue("entity.lightning_bolt.thunder", .7f, 1f), cue("entity.phantom.death", .6f, .5f)),
            signature(Kind.PLAST, 20, cue("block.anvil.place", .7f, 1.1f)))
            .stream().sorted(Comparator.<Signature>comparingInt(s -> s.cues.size()).reversed()).toList();

    private final Map<BlockPos, List<Heard>> groups = new HashMap<>();
    private final List<Placement> placements = new ArrayList<>();
    private long lastGrowl = Long.MIN_VALUE;

    void hear(ClientboundSoundPacket packet, Vec3 player, long now) {
        var sound = packet.getSound().value().location();
        var pos = new Vec3(packet.getX(), packet.getY(), packet.getZ());
        if (pos.distanceToSqr(player) > 24 * 24) return;
        if (sound.equals(DRAGON_GROWL)) lastGrowl = now;
        if (packet.getSource() != SoundSource.RECORDS) return;
        groups.computeIfAbsent(BlockPos.containing(pos), key -> new ArrayList<>())
                .add(new Heard(sound, packet.getVolume(), packet.getPitch(), now));
    }

    boolean recentGrowl(long now) {
        return lastGrowl != Long.MIN_VALUE && now - lastGrowl < 500;
    }

    void tick(long now, List<? extends Player> players) {
        placements.removeIf(placement -> now - placement.time > 1500);
        groups.entrySet().removeIf(entry -> {
            var sounds = entry.getValue();
            sounds.removeIf(sound -> now - sound.time > 1000);
            for (var signature : SIGNATURES) {
                var matched = signature.match(sounds);
                if (matched.isEmpty()) continue;
                var block = entry.getKey();
                var held = nearestStructureItem(players, Vec3.atCenterOf(block));
                var kind = held == null ? signature.kind : held;
                placements.removeIf(placement -> placement.block.equals(block));
                placements.add(new Placement(kind, signature.seconds, block,
                        matched.stream().mapToLong(Heard::time).max().orElse(now)));
                sounds.removeAll(matched);
                break;
            }
            return sounds.isEmpty();
        });
    }

    Placement takePlacement(Kind kind, Vec3 origin, long started, long now) {
        var best = placements.stream()
                .filter(placement -> Math.abs(placement.time - started) <= 1200 && now - placement.time <= 1200
                        && origin.distanceToSqr(Vec3.atCenterOf(placement.block)) <= 64)
                .min(Comparator.<Placement, Boolean>comparing(placement -> placement.kind != kind)
                        .thenComparingDouble(placement -> origin.distanceToSqr(Vec3.atCenterOf(placement.block))))
                .orElse(null);
        if (best != null) placements.remove(best);
        return best;
    }

    void clear() {
        groups.clear();
        placements.clear();
        lastGrowl = Long.MIN_VALUE;
    }

    private static Kind nearestStructureItem(List<? extends Player> players, Vec3 center) {
        double closest = 9;
        Kind found = null;
        for (var player : players) {
            double distance = player.position().distanceToSqr(center);
            if (distance > closest) continue;
            var held = classify(player.getMainHandItem());
            if (held == null) held = classify(player.getOffhandItem());
            if (held != null) {
                closest = distance;
                found = held;
            }
        }
        return found;
    }

    static Kind classify(ItemStack stack) {
        if (stack.isEmpty()) return null;
        var data = stack.get(DataComponents.CUSTOM_DATA);
        if (data != null) {
            var values = data.copyTag().getCompoundOrEmpty("PublicBukkitValues");
            for (String key : List.of("minecraft:ftid", "minecraft:don-item")) {
                String value = values.getStringOr(key, "");
                if ("trap".equals(value)) return Kind.TRAP;
                if ("stratum".equals(value)) return Kind.PLAST;
            }
            if (values.getIntOr("minecraft:trap", 0) == 1) return Kind.TRAP;
            if (values.getIntOr("minecraft:stratum", 0) == 1) return Kind.PLAST;
        }
        String name = normalize(stack.getHoverName().getString());
        if (name.contains("трапка")) return Kind.TRAP;
        if (name.contains("пласт")) return Kind.PLAST;
        var lore = stack.get(DataComponents.LORE);
        if (lore == null) return null;
        boolean trap = false, plast = false;
        for (var line : lore.lines()) {
            String text = normalize(line.getString());
            trap |= text.contains("нерушимая клетка");
            plast |= text.contains("нерушимая стена");
        }
        return trap == plast ? null : trap ? Kind.TRAP : Kind.PLAST;
    }

    private static String normalize(String text) {
        return text.toLowerCase(Locale.ROOT).replace('ё', 'е');
    }

    private static Cue cue(String sound, float volume, float pitch) {
        return new Cue(Identifier.withDefaultNamespace(sound), volume, pitch);
    }

    private static Signature trap(Cue... cues) { return signature(Kind.TRAP, 15, cues); }

    private static Signature signature(Kind kind, int seconds, Cue... cues) {
        return new Signature(kind, seconds, List.of(cues));
    }
}
