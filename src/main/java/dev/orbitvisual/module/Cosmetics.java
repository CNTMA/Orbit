package dev.orbitvisual.module;

import java.nio.file.Path;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Properties;

public final class Cosmetics extends VisualModule {
    public enum Slot {
        BACK("За спиной"), HEAD("Головные уборы"), COMPANION("Питомцы");

        public final String label;
        Slot(String label) { this.label = label; }
    }

    public enum Piece {
        WINGS(Slot.BACK, "Крылья ангела"),
        HAT(Slot.HEAD, "Новогодняя шапка"),
        CAT(Slot.COMPANION, "Котик"),
        DRAGON_WINGS(Slot.BACK, "Крылья дракона"),
        STAR_HAT(Slot.HEAD, "Шляпа звездочёта"),
        FOX(Slot.COMPANION, "Лисёнок"),
        MONARCH_WINGS(Slot.BACK, "Крылья монарха"),
        AURORA_CROWN(Slot.HEAD, "Корона сияния"),
        RED_PANDA(Slot.COMPANION, "Малая панда"),
        CLOCKWORK_WINGS(Slot.BACK, "Механические крылья"),
        AVIATOR_GOGGLES(Slot.HEAD, "Очки авиатора"),
        SNOW_OWL(Slot.COMPANION, "Полярная сова"),
        CRYSTAL_FAN(Slot.BACK, "Аметистовый веер"),
        KITSUNE_MASK(Slot.HEAD, "Маска кицунэ"),
        POCKET_GOLEM(Slot.COMPANION, "Карманный голем"),
        ASTRAL_CAPE(Slot.BACK, "Звёздный плащ"),
        AXOLOTL_HOOD(Slot.HEAD, "Капюшон аксолотля"),
        JELLYFISH(Slot.COMPANION, "Медуза"),
        EXPLORER_PACK(Slot.BACK, "Рюкзак походника"),
        ORBIT_HALO(Slot.HEAD, "Орбитальный нимб"),
        TURTLE(Slot.COMPANION, "Черепашка"),
        LUNA_MOTH(Slot.BACK, "Крылья лунной моли"),
        PIRATE_TRICORN(Slot.HEAD, "Пиратская треуголка"),
        BABY_DRAGON(Slot.COMPANION, "Дракончик");

        public final Slot slot;
        public final String label;
        public final String key;

        Piece(Slot slot, String label) {
            this.slot = slot;
            this.label = label;
            key = name().toLowerCase(Locale.ROOT);
        }
    }

    private final EnumMap<Slot, Piece> equipped = new EnumMap<>(Slot.class);

    public Cosmetics(Path config) {
        super(config, "cosmetics", "Косметика");
        load();
    }

    public boolean wears(Piece piece) { return equipped.get(piece.slot) == piece; }
    public Piece equipped(Slot slot) { return equipped.get(slot); }

    public void toggle(Piece piece) {
        if (wears(piece)) equipped.remove(piece.slot);
        else equipped.put(piece.slot, piece);
        changed();
    }

    @Override protected void readOptions(Properties properties) {
        equipped.clear();
        for (Piece piece : Piece.values()) {
            if (flag(properties, piece.key, false)) equipped.put(piece.slot, piece);
        }
    }

    @Override protected void writeOptions(Properties properties) {
        for (Piece piece : Piece.values()) put(properties, piece.key, wears(piece));
    }
}
