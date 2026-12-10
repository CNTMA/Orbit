package dev.orbitvisual.lyrics;

import com.google.gson.JsonObject;
import dev.orbitvisual.lyrics.LyricsSource.Track;

/** Reconciles the displayed Dotify playhead with an SMTC anchor that can predate a seek. */
final class DotifyClock {
    private Track track;
    private boolean corrected;
    private double lastRate, position;
    private long nanos, lastRaw, barTime, barPosition;

    long update(Track nextTrack, JsonObject report, long nativeMs, boolean playing, double rate, long now, long wall) {
        long raw = report.get("raw").getAsLong();
        if (!nextTrack.equals(track) || now - nanos > 3_000_000_000L || raw != lastRaw) {
            corrected = false;
            barTime = 0;
        }
        track = nextTrack;
        lastRaw = raw;
        position = corrected ? position + (now - nanos) / 1_000_000.0 * lastRate : nativeMs;
        lastRate = playing ? rate : 0;
        nanos = now;
        if (!report.has("barTime")) return Math.round(position);
        long measured = report.get("barTime").getAsLong();
        long elapsed = wall - measured;
        if (measured <= barTime || elapsed < -50 || elapsed > 800) return Math.round(position);
        long ms = report.get("barPosition").getAsLong();
        long gap = measured - barTime;
        long step = Math.max(1, report.get("barStep").getAsLong());
        // A genuine new boundary stays put on pause or advances with the music.
        // Static decorations or a frozen surface must not continually rewind playback.
        if (barTime != 0 && gap <= 1200 && (ms != barPosition || !playing)
                && Math.abs(ms - barPosition - gap * lastRate) <= 150 + 2 * step) {
            position = ms + Math.round(Math.max(0, elapsed) * lastRate);
            corrected = true;
        }
        barTime = measured;
        barPosition = ms;
        return Math.round(position);
    }

    boolean followsBar() { return corrected; }
}
