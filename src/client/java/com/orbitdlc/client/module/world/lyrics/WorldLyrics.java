package com.orbitdlc.client.module.world.lyrics;

import brokke.cc.util.render.display.rounded.RoundedRectRenderState;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;
import com.orbitdlc.OrbitDLC;
import com.orbitdlc.client.media.MusicPlayer;
import com.orbitdlc.client.module.Category;
import com.orbitdlc.client.module.Module;
import com.orbitdlc.client.ui.ClickGui;
import com.orbitdlc.client.ui.ModuleSettings;
import com.orbitdlc.client.ui.OrbitButton;
import com.orbitdlc.client.ui.OrbitTheme;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

import java.awt.Desktop;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.EnumSet;

public final class WorldLyrics extends Module {
    enum Option {
        FOLLOW("Следовать за камерой"), BOLD("Жирный Manrope"),
        GLOW("Мягкое свечение"), THROUGH_WALLS("Сквозь блоки"),
        THEME("Цвет темы"), KARAOKE("Подсветка по словам"), TITLE("Название трека"), PAUSED("Показывать на паузе"),
        BEAT("Пульсация в такт"), STATUS("Статус трека");

        final String label;
        Option(String label) { this.label = label; }
    }

    enum Setting {
        SIZE("Размер текста", "%", 40, 260, 100),
        DISTANCE("Дистанция", " см", 200, 1800, 850),
        HEIGHT("Высота от камеры", " см", -300, 400, 12),
        HORIZONTAL("Смещение вбок", " см", -600, 600, 0),
        SPREAD("Разброс по ширине", " см", 0, 1400, 780),
        VERTICAL_SPREAD("Разброс по высоте", " см", 0, 650, 350),
        DEPTH("Разброс в глубину", " см", 0, 800, 300),
        TILT("Наклон строк", "°", 0, 45, 11),
        RISE("Подъём строки", " см", 0, 400, 76),
        DRIFT("Боковой полёт", " см", 0, 420, 135),
        HOLD("Затухание после строки", " мс", 0, 2200, 550),
        FADE("Плавность появления", " мс", 0, 1200, 170),
        WIDTH("Ширина переноса", "", 50, 340, 112),
        GAP("Межстрочный отступ", "", 0, 14, 1),
        OPACITY("Непрозрачность", "%", 15, 100, 100),
        GLOW_STRENGTH("Сила свечения", "%", 0, 180, 110),
        GLOW_RADIUS("Мягкость свечения", "%", 35, 185, 100),
        OFFSET("Сдвиг синхронизации", " мс", -5000, 5000, 0),
        PULSE("Сила пульсации", "%", 0, 80, 18),
        SENSITIVITY("Чувствительность баса", "%", 0, 100, 52),
        RED("Красный", "", 0, 255, 255), GREEN("Зелёный", "", 0, 255, 255), BLUE("Синий", "", 0, 255, 255);

        final String label, unit;
        final int min, max, initial;
        Setting(String label, String unit, int min, int max, int initial) {
            this.label = label;
            this.unit = unit;
            this.min = min;
            this.max = max;
            this.initial = initial;
        }
    }

    private static final int FLIGHT_LAYOUT_VERSION = 1;
    private static final int SYNC_VERSION = 1;
    private static final EnumSet<Option> DEFAULT = EnumSet.of(Option.BOLD, Option.GLOW, Option.KARAOKE,
            Option.BEAT, Option.STATUS);
    private static final EnumSet<Option> KEEP_OPTIONS = EnumSet.of(Option.THEME, Option.BEAT, Option.STATUS,
            Option.PAUSED, Option.THROUGH_WALLS);
    private static final EnumSet<Setting> KEEP_SETTINGS = EnumSet.of(Setting.OFFSET, Setting.SENSITIVITY,
            Setting.RED, Setting.GREEN, Setting.BLUE);
    public static final WorldLyrics INSTANCE = new WorldLyrics();

    private final EnumSet<Option> options = EnumSet.copyOf(DEFAULT);
    private final EnumMap<Setting, Integer> settings = new EnumMap<>(Setting.class);
    private final MusicPlayer media = new MusicPlayer();
    private final WindowsAudioPulse audio = new WindowsAudioPulse();
    private final WorldLyricsSource source = new WorldLyricsSource();
    private final WorldLyricsRender renderer = new WorldLyricsRender(this);
    private KeyMapping restart;
    private MusicPlayer.Track track = MusicPlayer.Track.EMPTY;
    private WorldLyricsSource.Track song;
    private Object world;
    private volatile Loaded loaded;
    private Thread lookup;
    private volatile int generation;
    private long retryAt;
    private boolean audioEnabled;

    record Loaded(LrcLyrics lyrics, String status, boolean retry) {}
    record Frame(LrcLyrics lyrics, long position, String title, double pulse) {}

    private WorldLyrics() {
        super("world_lyrics", Category.VISUALS);
        for (var setting : Setting.values()) settings.put(setting, setting.initial);
    }

    public void register() {
        restart = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.orbitdlc.world_lyrics_restart",
                InputConstants.UNKNOWN.getValue(), KeyMapping.Category.MISC));
        LevelRenderEvents.COLLECT_SUBMITS.register(renderer::submit);
        HudElementRegistry.attachElementAfter(VanillaHudElements.BOSS_BAR, OrbitDLC.id("world_lyrics_status"),
                (graphics, delta) -> drawStatus(graphics));
    }

    @Override
    public String description() { return "Displays synchronized lyrics as animated text in the world."; }

    boolean has(Option option) { return options.contains(option); }
    int value(Setting setting) { return settings.get(setting); }
    int color() {
        if (has(Option.THEME)) return OrbitTheme.accent();
        return (value(Setting.RED) << 16) | (value(Setting.GREEN) << 8) | value(Setting.BLUE);
    }

    @Override
    public JsonObject saveSettings() {
        var json = super.saveSettings();
        json.addProperty("layoutVersion", FLIGHT_LAYOUT_VERSION);
        json.addProperty("syncVersion", SYNC_VERSION);
        for (var option : Option.values()) json.addProperty(option.name(), has(option));
        for (var setting : Setting.values()) json.addProperty(setting.name(), value(setting));
        return json;
    }

    @Override
    public void loadSettings(JsonObject json) {
        boolean flightLayout = json.has("layoutVersion") && json.get("layoutVersion").getAsInt() >= FLIGHT_LAYOUT_VERSION;
        boolean syncConfigured = json.has("syncVersion") && json.get("syncVersion").getAsInt() >= SYNC_VERSION;
        options.clear();
        for (var option : Option.values()) {
            boolean available = (flightLayout || KEEP_OPTIONS.contains(option)) && json.has(option.name());
            if (available ? json.get(option.name()).getAsBoolean() : DEFAULT.contains(option)) {
                options.add(option);
            }
        }
        for (var setting : Setting.values()) {
            boolean available = (flightLayout || KEEP_SETTINGS.contains(setting)) && json.has(setting.name());
            int value = available ? json.get(setting.name()).getAsInt() : setting.initial;
            if (setting == Setting.OFFSET && !syncConfigured && (value <= setting.min || value >= setting.max)) {
                value = setting.initial;
            }
            settings.put(setting, Math.clamp(value, setting.min, setting.max));
        }
        renderer.clear();
    }

    public ModuleSettings settings(ClickGui parent) {
        return new ModuleSettings("World Lyrics", parent) {
            @Override
            protected void init() {
                bind("Обновить поиск текста", 0, restart);
                chip("Повторить поиск текста", 1, button -> refresh());
                chip("Открыть папку LRC", 2, button -> openFolder());
                var labels = Option.values();
                int offset = choicesAt(Arrays.stream(labels).map(option -> option.label).toList(),
                        index -> has(labels[index]), index -> {
                            if (!options.remove(labels[index])) options.add(labels[index]);
                            renderer.clear();
                        }, 72);
                for (var setting : Setting.values()) {
                    slider(setting.label, setting.unit, offset, setting.min, setting.max,
                            () -> value(setting), number -> {
                                settings.put(setting, number);
                                renderer.clear();
                            });
                    offset += 24;
                }
            }

            @Override
            protected String summary() { return status(); }
        };
    }

    public void tick(Minecraft client) {
        boolean pressed = false;
        while (restart.consumeClick()) pressed = true;
        if (!isEnabled()) return;
        if (pressed) refresh();
        if (world != client.level) {
            world = client.level;
            renderer.clear();
        }
        if (has(Option.BEAT) && world != null) {
            audioEnabled = true;
            audio.poll(value(Setting.SENSITIVITY));
        } else if (audioEnabled) {
            audioEnabled = false;
            audio.stop();
        }

        long now = System.nanoTime();
        var current = media.pollLyrics();
        track = current;
        var nextSong = current.hasTitle() ? WorldLyricsSource.Track.from(current) : null;
        if (!java.util.Objects.equals(song, nextSong)) {
            song = nextSong;
            load(song);
        } else if (song != null && loaded != null && loaded.retry && now >= retryAt) {
            load(song);
        }
    }

    Frame frame(long now) {
        var ready = loaded;
        if (!isEnabled() || ready == null || ready.lyrics == null || ready.lyrics.isEmpty()) return null;
        if (!track.hasTitle() || !track.timeline() || (!track.playing() && !has(Option.PAUSED))) return null;
        return new Frame(ready.lyrics, track.positionAt(now) + value(Setting.OFFSET), trackTitle(), audio.pulse(now));
    }

    private String trackTitle() {
        return track.artist() == null || track.artist().isBlank() ? track.title() : track.artist() + " — " + track.title();
    }

    private void drawStatus(GuiGraphicsExtractor graphics) {
        var client = Minecraft.getInstance();
        if (!isEnabled() || !has(Option.STATUS) || client.level == null || client.player == null) return;
        if (track.hasTitle() && !track.playing() && !has(Option.PAUSED)) return;
        var frame = frame(System.nanoTime());
        if (frame != null) return;
        String title = track.hasTitle() ? trackTitle() : "World Lyrics";
        String detail = status();
        int maxWidth = Math.max(60, Math.min(290, graphics.guiWidth() - 26));
        var label = client.font.substrByWidth(Component.literal(title).setStyle(OrbitButton.HEADING), maxWidth);
        var subtitle = client.font.substrByWidth(Component.literal(detail).setStyle(OrbitButton.TYPE), maxWidth);
        var heading = Component.literal(label.getString()).setStyle(OrbitButton.HEADING);
        var body = Component.literal(subtitle.getString()).setStyle(OrbitButton.TYPE);
        int width = Math.max(client.font.width(heading), client.font.width(body)) + 20;
        int x = graphics.guiWidth() / 2;
        int y = 48;
        RoundedRectRenderState.submit(graphics, x - width / 2, y, width, 28, 5, 0xD519171D);
        graphics.centeredText(client.font, heading, x, y + 4, 0xFFFFFFFF);
        graphics.centeredText(client.font, body, x, y + 15, 0xFFD7C9E0);
    }

    private void refresh() {
        renderer.clear();
        if (isEnabled() && song != null) load(song);
    }

    private void load(WorldLyricsSource.Track requested) {
        cancelLookup();
        renderer.clear();
        if (requested == null) return;
        retryAt = System.nanoTime() + 30_000_000_000L;
        int request = generation;
        lookup = Thread.startVirtualThread(() -> {
            Loaded response;
            try {
                LrcLyrics lyrics = source.local(requested);
                if (lyrics == null || lyrics.isEmpty()) lyrics = source.online(requested);
                response = lyrics == null || lyrics.isEmpty()
                        ? new Loaded(null, "Текст с таймкодами не найден", false)
                        : new Loaded(lyrics, "", false);
            } catch (InterruptedException cancelled) {
                Thread.currentThread().interrupt();
                return;
            } catch (IOException | RuntimeException unavailable) {
                response = new Loaded(null, "Поиск текста временно недоступен", true);
            }
            finishLookup(request, response);
        });
    }

    private synchronized void finishLookup(int request, Loaded response) {
        if (request == generation) loaded = response;
    }

    private String status() {
        if (!isEnabled()) return "Включите World Lyrics";
        if (!track.hasTitle()) return track.error() ? "Системная медиасессия недоступна" : "Ожидание трека";
        if (loaded == null) return "Загрузка синхронного текста…";
        if (!loaded.status.isEmpty()) return loaded.status;
        if (!track.timeline()) {
            return "com.dotify.app".equals(track.source())
                    ? "Dotify не передаёт позицию трека" : "Приложение не передаёт позицию";
        }
        if (track.estimatedPosition()) return "≈ Позиция трека по часам Dotify";
        return track.title();
    }

    private void openFolder() {
        Thread.startVirtualThread(() -> {
            try {
                var directory = Files.createDirectories(WorldLyricsSource.directory());
                Desktop.getDesktop().open(directory.toFile());
            } catch (IOException | RuntimeException failure) {
                var client = Minecraft.getInstance();
                client.execute(() -> client.gui.hud.getChat().addClientSystemMessage(
                        Component.literal(WorldLyricsSource.directory().toAbsolutePath().toString())));
            }
        });
    }

    private synchronized void cancelLookup() {
        generation++;
        if (lookup != null) lookup.interrupt();
        loaded = null;
        lookup = null;
    }

    @Override
    protected void onDisable() { stop(); }

    public void stop() {
        audio.stop();
        audioEnabled = false;
        media.stop();
        cancelLookup();
        renderer.close();
        track = MusicPlayer.Track.EMPTY;
        song = null;
        world = null;
    }
}
