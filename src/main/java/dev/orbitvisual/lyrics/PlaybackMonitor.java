package dev.orbitvisual.lyrics;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.orbitvisual.lyrics.LyricsSource.Track;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Base64;
import java.util.concurrent.TimeUnit;

public final class PlaybackMonitor implements AutoCloseable {
    public record Playback(Track track, long position, long nanos, double rate, boolean playing, Lyrics lyrics) {
        public long positionAt(long now) {
            long ms = Math.max(0, position + (playing ? (long)((now - nanos) / 1_000_000.0 * rate) : 0));
            return track.seconds() > 0 ? Math.min(ms, track.seconds() * 1000) : ms;
        }
        public boolean fresh(long now) { return now - nanos <= TimeUnit.SECONDS.toNanos(3); }
    }

    private final Path folder;
    private final LinkedHashMap<Track, Lyrics> cache = new LinkedHashMap<>(16, .75f, true);
    private volatile Playback current;
    private volatile String status = "Поиск плеера";
    private volatile boolean closed;
    private final Thread reader;
    private Process process;
    private Thread lookup;
    private long retryAt;
    private final LyricsSource source;
    private final DotifyClock dotifyClock = new DotifyClock();
    private final boolean dotifyOnly;

    public PlaybackMonitor(Path folder) {
        this(folder, false);
    }

    public PlaybackMonitor(Path folder, boolean dotifyOnly) {
        this.folder = folder;
        this.dotifyOnly = dotifyOnly;
        source = new LyricsSource(folder);
        reader = Thread.ofPlatform().daemon().name("OrbitVisual media session").unstarted(this::run);
    }

    public void start() { reader.start(); }

    public Playback current() { return current; }
    public String status() { return status; }

    private void run() {
        if (!com.sun.jna.Platform.isWindows()) {
            status = "Источник медиасессии доступен в Windows";
            return;
        }
        while (!closed) {
            Process child = null;
            try {
                Files.createDirectories(folder);
                String command;
                try (var script = PlaybackMonitor.class.getResourceAsStream("/assets/orbitvisual/media/windows-session.ps1")) {
                    if (script == null) throw new IOException("Missing media bridge");
                    command = new String(script.readAllBytes(), StandardCharsets.UTF_8);
                }
                Path shell = Path.of(System.getenv("SystemRoot"), "System32/WindowsPowerShell/v1.0/powershell.exe");
                var builder = new ProcessBuilder(shell.toString(), "-NoLogo", "-NoProfile", "-NonInteractive", "-Command", command);
                builder.environment().put("ORBIT_LYRICS_PLAYER", dotifyOnly ? "dotify" : "auto");
                child = builder.redirectError(ProcessBuilder.Redirect.DISCARD).start();
                try (var helper = PlaybackMonitor.class.getResourceAsStream("/assets/orbitvisual/media/DotifyBar.cs");
                     var pipe = child.getOutputStream()) {
                    if (helper != null) pipe.write(Base64.getEncoder().encode(helper.readAllBytes()));
                    pipe.write('\n');
                }
                synchronized (this) {
                    if (closed) return;
                    process = child;
                }
                try (var input = child.inputReader(StandardCharsets.UTF_8)) {
                    for (String line; !closed && (line = input.readLine()) != null;) {
                        accept(JsonParser.parseString(line).getAsJsonObject());
                    }
                }
            } catch (IOException | RuntimeException ignored) {
                // The system media service can disappear during a session switch.
            } finally {
                if (child != null) child.destroyForcibly();
                synchronized (this) { process = null; idle("Ожидание медиасессии Windows"); }
            }
            if (!closed) try { Thread.sleep(4000); } catch (InterruptedException e) { return; }
        }
    }

    private synchronized void accept(JsonObject data) {
        if (closed) return;
        if (!data.has("position")) { idle("Ожидание музыки с таймкодами"); return; }
        Track track = Track.from(LyricsSource.text(data, "artist"), LyricsSource.text(data, "title"),
                LyricsSource.text(data, "album"), data.get("duration").getAsLong());
        var old = current;
        boolean changed = old == null || !track.equals(old.track());
        if (changed) {
            cancelLookup();
            retryAt = 0;
        }
        long now = System.nanoTime();
        long ms = data.get("position").getAsLong();
        boolean playing = data.get("playing").getAsBoolean();
        double rate = data.get("rate").getAsDouble();
        long wall = System.currentTimeMillis();
        if (playing) ms += (long)(Math.clamp(wall - data.get("measured").getAsLong(), 0, 1000) * rate);
        boolean dotify = "com.dotify.app".equalsIgnoreCase(LyricsSource.text(data, "session")) && data.has("raw");
        if (dotify) ms = dotifyClock.update(track, data, ms, playing, rate, now, wall);
        Lyrics lyrics = changed ? cache.get(track) : old.lyrics();
        current = new Playback(track, ms, now, rate, playing, lyrics);
        if (lyrics != null) {
            status = !playing ? "На паузе" : dotify && dotifyClock.followsBar() ? "Синхронизация со шкалой Dotify" : "Синхронизация с плеером";
            return;
        }
        if (lookup == null && (retryAt == 0 || now - retryAt >= 0)) {
            status = "Поиск синхронного текста";
            lookup = Thread.ofVirtual().name("OrbitVisual lyrics lookup").start(() -> resolve(track));
        }
    }

    private void resolve(Track track) {
        Lyrics result = null;
        try {
            result = source.find(track);
        } catch (InterruptedException e) { return; }
        catch (IOException | RuntimeException ignored) { }
        synchronized (this) {
            var sample = current;
            if (closed || lookup != Thread.currentThread() || sample == null || !track.equals(sample.track())) return;
            lookup = null;
            if (result == null || result.words().isEmpty()) {
                retryAt = System.nanoTime() + TimeUnit.SECONDS.toNanos(result == null ? 20 : 60);
                status = result == null ? "Источник текста недоступен" : "У трека нет синхронного текста";
                return;
            }
            cache.put(track, result);
            if (cache.size() > 24) cache.pollFirstEntry();
            current = new Playback(track, sample.position(), sample.nanos(), sample.rate(), sample.playing(), result);
            status = sample.playing() ? "Синхронизация с плеером" : "На паузе";
        }
    }

    private void idle(String message) {
        current = null;
        cancelLookup();
        status = message;
    }
    private void cancelLookup() {
        if (lookup != null) lookup.interrupt();
        lookup = null;
    }
    @Override public synchronized void close() {
        closed = true;
        cancelLookup();
        reader.interrupt();
        if (process != null) process.destroyForcibly();
        current = null;
    }
}
