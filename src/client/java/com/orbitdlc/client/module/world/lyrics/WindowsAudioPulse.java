package com.orbitdlc.client.module.world.lyrics;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Base64;
import java.util.Locale;

final class WindowsAudioPulse {
    private static final boolean WINDOWS = System.getProperty("os.name").toLowerCase(Locale.ROOT).startsWith("windows");
    private static final Sample SILENCE = new Sample(0, 0, 0);
    private volatile Sample sample = SILENCE;
    private volatile double threshold = 1.45;
    private Process process;
    private boolean starting;
    private long retryAt;
    private int generation;

    private record Sample(long measured, long beat, double level) {}

    synchronized void poll(int sensitivity) {
        threshold = 2.1 - sensitivity * 0.013;
        if (!WINDOWS || starting || process != null || System.nanoTime() < retryAt) return;
        starting = true;
        int request = generation;
        Thread.startVirtualThread(() -> capture(request));
    }

    double pulse(long now) {
        var current = sample;
        if (current.measured == 0 || now - current.measured > 350_000_000L) return 0;
        double beat = current.beat == 0 ? 0 : Math.exp(-(now - current.beat) / 170_000_000.0);
        return Math.clamp(beat * 0.86 + current.level * 0.14, 0, 1);
    }

    private void capture(int request) {
        Process active = null;
        try {
            synchronized (this) {
                if (request != generation) return;
                active = start();
                process = active;
                starting = false;
            }
            try (var input = new BufferedReader(new InputStreamReader(active.getInputStream(), StandardCharsets.UTF_8))) {
                double average = 0;
                double previous = 0;
                long lastBeat = 0;
                String line;
                while ((line = input.readLine()) != null) {
                    int separator = line.indexOf(',');
                    if (separator <= 0) continue;
                    double bass = Double.parseDouble(line.substring(0, separator));
                    double level = Double.parseDouble(line.substring(separator + 1));
                    long now = System.nanoTime();
                    if (bass > Math.max(0.0015, average * threshold) && bass > previous * 1.12
                            && (lastBeat == 0 || now - lastBeat >= 170_000_000L)) lastBeat = now;
                    average += (bass - average) * 0.055;
                    previous = bass;
                    synchronized (this) {
                        if (request != generation) return;
                        sample = new Sample(now, lastBeat, Math.min(1, level * 6));
                    }
                }
            }
        } catch (IOException | RuntimeException ignored) {
            // Device changes and exclusive sessions can invalidate loopback. Retry with the current default endpoint.
        } finally {
            if (active != null) active.destroyForcibly();
            synchronized (this) {
                if (request == generation) {
                    process = null;
                    starting = false;
                    sample = SILENCE;
                    retryAt = System.nanoTime() + 5_000_000_000L;
                }
            }
        }
    }

    synchronized void stop() {
        generation++;
        if (process != null) process.destroyForcibly();
        process = null;
        starting = false;
        sample = SILENCE;
        retryAt = 0;
    }

    private static Process start() throws IOException {
        try (var script = WindowsAudioPulse.class.getResourceAsStream("/assets/orbitdlc/windows-loopback.ps1")) {
            if (script == null) throw new IOException("Missing Windows audio helper");
            var text = new String(script.readAllBytes(), StandardCharsets.UTF_8);
            var encoded = Base64.getEncoder().encodeToString(text.getBytes(StandardCharsets.UTF_16LE));
            var executable = Path.of(System.getenv("SystemRoot"), "System32", "WindowsPowerShell", "v1.0", "powershell.exe");
            return new ProcessBuilder(executable.toString(), "-NoProfile", "-NonInteractive", "-WindowStyle", "Hidden",
                    "-EncodedCommand", encoded).redirectError(ProcessBuilder.Redirect.DISCARD).start();
        }
    }
}
