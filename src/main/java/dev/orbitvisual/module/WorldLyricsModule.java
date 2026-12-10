package dev.orbitvisual.module;

import dev.orbitvisual.lyrics.PlaybackMonitor;
import java.nio.file.Path;
import java.util.Properties;

public final class WorldLyricsModule extends SliderModule {
    private final Path lyricsFolder;
    private PlaybackMonitor monitor;
    private boolean lines, themeColor, dotifyOnly;
    private boolean runningDotifyOnly;

    public WorldLyricsModule(Path config) {
        super(config, "worldlyrics", "WorldLyrics",
                new Slider("distance", "Расположение", "Дальность", 3, 18, 8, " бл."),
                new Slider("height", "Расположение", "Высота над прицелом", 0, 45, 17, "°"),
                new Slider("spread", "Расположение", "Разброс", 0, 100, 82, "%"),
                new Slider("scale", "Оформление", "Размер текста", 40, 220, 100, "%"),
                new Slider("opacity", "Оформление", "Яркость", 15, 100, 100, "%"),
                new Slider("trail", "Оформление", "Затухание", 100, 2500, 950, " мс"),
                new Slider("count", "Оформление", "Слов одновременно", 1, 8, 3, ""),
                new Slider("rise", "Оформление", "Подъём слов", 0, 100, 26, "%"),
                new Slider("offset", "Синхронизация", "Опережение текста", -3000, 3000, 0, " мс"));
        lyricsFolder = config.resolveSibling("orbitvisual").resolve("lyrics");
    }

    public void tick() {
        if (monitor != null && runningDotifyOnly != dotifyOnly) close();
        if (enabled() && monitor == null) {
            runningDotifyOnly = dotifyOnly;
            monitor = new PlaybackMonitor(lyricsFolder, dotifyOnly);
            monitor.start();
        }
        else if (!enabled() && monitor != null) close();
    }
    public void close() {
        if (monitor != null) monitor.close();
        monitor = null;
    }
    public PlaybackMonitor.Playback playback() { return monitor == null ? null : monitor.current(); }
    public String status() { return monitor == null ? "Модуль выключен" : monitor.status(); }
    public boolean lines() { return lines; }
    public boolean themeColor() { return themeColor; }
    public boolean dotifyOnly() { return dotifyOnly; }
    public void togglePlayer() { dotifyOnly = !dotifyOnly; changed(); }
    public void toggleLines() { lines = !lines; changed(); }
    public void toggleColor() { themeColor = !themeColor; changed(); }
    @Override protected void readOptions(Properties p) {
        super.readOptions(p);
        lines = flag(p, "lines", false);
        themeColor = flag(p, "themeColor", false);
        dotifyOnly = flag(p, "dotifyOnly", false);
    }
    @Override protected void writeOptions(Properties p) {
        super.writeOptions(p);
        put(p, "lines", lines);
        put(p, "themeColor", themeColor);
        put(p, "dotifyOnly", dotifyOnly);
    }
}
