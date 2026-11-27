package com.orbitdlc.client.media;

import com.google.gson.Gson;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Base64;
import java.util.Locale;

public final class MusicPlayer {
    public record Track(String title, String artist, String cover, boolean playing, boolean previous, boolean toggle, boolean next,
                 boolean error, String album, String source, long positionMs, long durationMs, double rate,
                 boolean timeline, boolean estimatedPosition, long sampledAt) {
        public static final Track EMPTY = new Track(null, null, null, false, false, false, false, false,
                null, null, 0, 0, 1, false, false, 0);
        static final Track ERROR = new Track(null, null, null, false, false, false, false, true,
                null, null, 0, 0, 1, false, false, 0);

        public boolean hasTitle() {
            return title != null && !title.isBlank();
        }

        Track timestamped() {
            return new Track(title, artist, cover, playing, previous, toggle, next, error, album, source,
                    positionMs, durationMs, rate, timeline, estimatedPosition, System.nanoTime());
        }

        public long positionAt(long now) {
            long position = positionMs;
            if (playing && sampledAt != 0) {
                position += Math.round((now - sampledAt) / 1_000_000.0 * (rate > 0 ? rate : 1));
            }
            return durationMs > 0 ? Math.clamp(position, 0, durationMs) : Math.max(0, position);
        }
    }

    private static final boolean WINDOWS = System.getProperty("os.name").toLowerCase(Locale.ROOT).startsWith("windows");
    private static final Gson GSON = new Gson();
    private volatile Track track = Track.EMPTY;
    private Process process;
    private boolean busy;
    private long nextPoll;
    private int generation;

    public synchronized Track poll() {
        if (!WINDOWS) return Track.ERROR;
        if (System.nanoTime() >= nextPoll) request("status");
        return track;
    }

    public synchronized Track pollLyrics() {
        if (!WINDOWS) return Track.ERROR;
        if (System.nanoTime() >= nextPoll) request("lyrics");
        return track;
    }

    public Track current() {
        return track;
    }

    public synchronized boolean control(String command) {
        return request(command);
    }

    private boolean request(String command) {
        if (!WINDOWS || busy) return false;
        busy = true;
        nextPoll = System.nanoTime() + (command.equals("lyrics") ? 350_000_000L : 1_000_000_000L);
        int requestGeneration = generation;
        Thread.startVirtualThread(() -> exchange(command, requestGeneration));
        return true;
    }

    private BufferedReader responses;

    private void exchange(String command, int requestGeneration) {
        Track result = Track.ERROR;
        Process active = null;
        try {
            BufferedReader reader;
            synchronized (this) {
                if (requestGeneration != generation) return;
                if (process == null || !process.isAlive()) {
                    process = start();
                    responses = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8));
                }
                active = process;
                reader = responses;
            }
            Process watched = active;
            // Release a blocked read if the Windows media service stops responding.
            try (var timeout = java.util.concurrent.Executors.newSingleThreadScheduledExecutor(Thread.ofVirtual().factory())) {
                var deadline = timeout.schedule(() -> watched.destroyForcibly(), 8, java.util.concurrent.TimeUnit.SECONDS);
                try {
                    var input = active.getOutputStream();
                    input.write((command + "\n").getBytes(StandardCharsets.US_ASCII));
                    input.flush();
                    String response = reader.readLine();
                    if (response == null) throw new IOException("Windows media helper exited");
                    result = GSON.fromJson(response, Track.class);
                } finally {
                    deadline.cancel(false);
                }
            }
        } catch (IOException | RuntimeException failure) {
            if (active != null) active.destroyForcibly();
        } finally {
            synchronized (this) {
                if (requestGeneration == generation) {
                    track = result == null ? Track.ERROR : result.timestamped();
                    if (track.error()) nextPoll = System.nanoTime() + 4_000_000_000L;
                    busy = false;
                }
            }
        }
    }

    public synchronized void stop() {
        generation++;
        if (process != null) process.destroyForcibly();
        process = null;
        responses = null;
        track = Track.EMPTY;
        busy = false;
        nextPoll = 0;
    }

    private static Process start() throws IOException {
        try (var resource = MusicPlayer.class.getResourceAsStream("/assets/orbitdlc/windows-media.ps1")) {
            if (resource == null) throw new IOException("Missing Windows media helper");
            var script = new String(resource.readAllBytes(), StandardCharsets.UTF_8);
            var encoded = Base64.getEncoder().encodeToString(script.getBytes(StandardCharsets.UTF_16LE));
            var executable = Path.of(System.getenv("SystemRoot"), "System32", "WindowsPowerShell", "v1.0", "powershell.exe");
            return new ProcessBuilder(executable.toString(), "-NoProfile", "-NonInteractive", "-WindowStyle", "Hidden",
                    "-EncodedCommand", encoded).redirectError(ProcessBuilder.Redirect.DISCARD).start();
        }
    }
}

