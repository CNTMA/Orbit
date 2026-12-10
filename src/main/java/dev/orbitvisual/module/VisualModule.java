package dev.orbitvisual.module;

import com.mojang.blaze3d.platform.InputConstants;
import dev.orbitvisual.OrbitVisual;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import org.lwjgl.sdl.SDLScancode;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Properties;

public abstract class VisualModule {
    public static final int NO_KEY = InputConstants.UNKNOWN.getValue();
    private static final SoundEvent TOGGLE_SOUND = SoundEvent.createVariableRangeEvent(OrbitVisual.id("ui.module_toggle"));
    private static final float DISABLED_PITCH = (float) Math.pow(2, -2.0 / 12.0);
    private final Path config;
    private final String prefix;
    private final String name;
    private boolean enabled;
    private int key = NO_KEY;
    private boolean dirty;
    private final Properties defaults = new Properties();

    protected VisualModule(Path config, String prefix, String name) {
        this.config = config;
        this.prefix = prefix + ".";
        this.name = name;
    }

    public final String name() { return name; }
    public boolean enabled() { return enabled; }
    public int key() { return key; }

    protected void applyState(boolean enabled, int key) {
        this.enabled = enabled;
        this.key = key;
    }

    public void activate() { toggle(); }

    public final void toggle() {
        applyState(!enabled(), key());
        changed();
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(TOGGLE_SOUND, enabled() ? 1f : DISABLED_PITCH, 1f));
        HudModule hud = OrbitVisual.hud();
        if (hud != null) hud.moduleToggled(this);
    }

    public final void bind(int key) {
        if (key == key()) return;
        applyState(enabled(), key);
        changed();
    }

    protected final void changed() {
        markDirty();
        save();
    }

    protected final void markDirty() { dirty = true; }

    protected final void load() {
        writeState(defaults);
        if (!Files.isRegularFile(config)) return;
        var properties = new Properties();
        try (var reader = Files.newBufferedReader(config)) {
            properties.load(reader);
        } catch (IOException | IllegalArgumentException e) {
            OrbitVisual.LOGGER.warn("Could not load {}", config, e);
            return;
        }
        readState(properties);
    }

    private void readState(Properties properties) {
        int storedKey = number(properties, "key", NO_KEY);
        applyState(flag(properties, "enabled", false),
                storedKey > NO_KEY && storedKey < SDLScancode.SDL_SCANCODE_COUNT ? storedKey : NO_KEY);
        readOptions(properties);
    }

    final void writeState(Properties properties) {
        put(properties, "enabled", enabled());
        put(properties, "key", key());
        writeOptions(properties);
    }

    final void applyProfile(Properties profile) {
        var merged = new Properties(defaults);
        merged.putAll(profile);
        readState(merged);
        markDirty();
    }

    public final void save() {
        try {
            persist();
        } catch (IOException e) {
            OrbitVisual.LOGGER.warn("Could not save {}", config, e);
        }
    }

    final void persist() throws IOException {
        if (!dirty) return;
        var properties = new Properties();
        writeState(properties);
        store(config, properties);
        dirty = false;
    }

    static void store(Path path, Properties properties) throws IOException {
        Files.createDirectories(path.getParent());
        Path temp = Files.createTempFile(path.getParent(), "orbitvisual-", ".tmp");
        try {
            try (var writer = Files.newBufferedWriter(temp)) { properties.store(writer, "OrbitVisual"); }
            try {
                Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    protected final int number(Properties properties, String option, int fallback) {
        try {
            return Integer.parseInt(read(properties, option, Integer.toString(fallback)));
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    protected final boolean flag(Properties properties, String option, boolean fallback) {
        return Boolean.parseBoolean(read(properties, option, Boolean.toString(fallback)));
    }

    protected final String read(Properties properties, String option, String fallback) {
        return properties.getProperty(prefix + option, fallback);
    }

    protected final void put(Properties properties, String option, Object value) {
        properties.setProperty(prefix + option, value.toString());
    }

    protected abstract void readOptions(Properties properties);
    protected abstract void writeOptions(Properties properties);
}
