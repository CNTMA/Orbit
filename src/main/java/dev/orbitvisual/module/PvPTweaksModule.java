package dev.orbitvisual.module;

import dev.orbitvisual.OrbitVisual;

import java.nio.file.Path;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Properties;

public final class PvPTweaksModule extends VisualModule {
    public enum Option {
        FIRE("Огонь на экране"),
        IN_BLOCK("Внутри блока"),
        WATER("Подводный фильтр"),
        HURT_CAMERA("Тряска при уроне"),
        PUMPKIN("Маска тыквы"),
        FROST("Морозный узор"),
        PORTAL("Эффект портала");

        public final String label;
        private final String key;

        Option(String label) {
            this.label = label;
            key = name().toLowerCase(Locale.ROOT);
        }
    }

    private final EnumSet<Option> hidden = EnumSet.allOf(Option.class);

    public PvPTweaksModule(Path config) {
        super(config, "pvpTweaks", "PvP Tweaks");
        load();
    }

    public boolean hidden(Option option) { return hidden.contains(option); }

    public void toggle(Option option) { setHidden(option, !hidden(option)); }

    public void setHidden(Option option, boolean hide) {
        if (hide ? hidden.add(option) : hidden.remove(option)) changed();
    }

    public static boolean suppresses(Option option) {
        var module = OrbitVisual.pvpTweaks();
        return module != null && module.enabled() && module.hidden(option);
    }

    @Override protected void readOptions(Properties properties) {
        for (Option option : Option.values()) {
            if (flag(properties, option.key, true)) hidden.add(option);
            else hidden.remove(option);
        }
    }

    @Override protected void writeOptions(Properties properties) {
        for (Option option : Option.values()) put(properties, option.key, hidden(option));
    }
}
