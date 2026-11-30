package com.orbitdlc.client.module.world.lyrics;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.orbitdlc.client.config.OrbitProfiles;
import com.orbitdlc.client.media.MusicPlayer;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

final class WorldLyricsSource {
    private static final int MAX_LRC_BYTES = 256 * 1024;
    private static final int MAX_RESPONSE_BYTES = 2_000_000;
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build();

    record Track(String title, String artist, String album, long duration) {
        static Track from(MusicPlayer.Track track) {
            String title = track.title().strip();
            String artist = track.artist() == null ? "" : track.artist().strip();
            String clean = title.replaceFirst("(?i)\\s*(?:\\(|\\[)(?:official )?(?:music video|video|audio|lyrics?|lyric video|visualizer)(?:\\)|\\])\\s*$", "");
            if (!clean.isBlank()) title = clean;
            artist = artist.replaceFirst("(?i) - topic$", "");
            int dash = title.indexOf(" - ");
            if (dash > 0 && (artist.isBlank() || artist.equalsIgnoreCase(title.substring(0, dash)))) {
                artist = title.substring(0, dash).strip();
                title = title.substring(dash + 3).strip();
            }
            String album = track.album() == null ? "" : track.album().strip();
            return new Track(title, artist, album, track.durationMs() > 0 ? Math.round(track.durationMs() / 1000.0) : 0);
        }
    }

    private final Map<Track, LrcLyrics> cache = new LinkedHashMap<>(32, .75f, true);
    private long retryAt;

    static Path directory() { return OrbitProfiles.ROOT.resolve("lyrics"); }

    LrcLyrics local(Track track) throws IOException {
        LrcLyrics exact = local(track, track.title);
        if (exact != null && !exact.isEmpty()) return exact;
        String clean = undecorate(track.title);
        return clean.equals(track.title) ? exact : local(track, clean);
    }

    private static LrcLyrics local(Track track, String displayTitle) throws IOException {
        String title = filename(displayTitle);
        if (!track.artist.isBlank()) {
            LrcLyrics found = read(directory().resolve(filename(track.artist) + " - " + title + ".lrc"));
            if (found != null) return found;
        }
        return read(directory().resolve(title + ".lrc"));
    }

    private static String filename(String value) {
        String safe = value.replaceAll("[<>:\"/\\\\|?*\\p{Cntrl}]", "_").replaceAll("[ .]+$", "");
        if (safe.length() > 100) safe = safe.substring(0, 100);
        if (safe.matches("(?i)(CON|PRN|AUX|NUL|COM[1-9]|LPT[1-9])(\\..*)?")) safe = "_" + safe;
        return safe.isBlank() ? "_" : safe;
    }

    private static LrcLyrics read(Path path) throws IOException {
        if (!Files.isRegularFile(path) || Files.size(path) > MAX_LRC_BYTES) return null;
        try (var input = Files.newInputStream(path)) {
            byte[] bytes = input.readNBytes(MAX_LRC_BYTES + 1);
            return bytes.length > MAX_LRC_BYTES ? null : LrcLyrics.parse(new String(bytes, StandardCharsets.UTF_8));
        }
    }

    synchronized LrcLyrics online(Track track) throws IOException, InterruptedException {
        if (cache.containsKey(track)) return cache.get(track);
        if (retryAt != 0 && System.nanoTime() < retryAt) throw new IOException("LRCLIB rate limit");
        if (track.title.length() > 180 || track.artist.length() > 180) return null;
        String query = "track_name=" + encode(undecorate(track.title));
        if (!track.artist.isBlank()) query += "&artist_name=" + encode(track.artist);
        LrcLyrics best = null;
        if (!track.artist.isBlank()) {
            String signature = query;
            if (!track.album.isBlank() && track.album.length() <= 180) signature += "&album_name=" + encode(track.album);
            if (track.duration > 0 && track.duration <= 3600) signature += "&duration=" + track.duration;
            var exact = request("get", signature);
            if (exact != null && exact.isJsonObject()) {
                var record = exact.getAsJsonObject();
                if (score(track, record) > Double.NEGATIVE_INFINITY) best = synced(record);
            }
            if (best == null) Thread.sleep(275);
        }
        if (best == null) {
            var matches = request("search", query);
            double bestScore = Double.NEGATIVE_INFINITY;
            if (matches != null && matches.isJsonArray()) {
                for (var entry : matches.getAsJsonArray()) {
                    if (!entry.isJsonObject()) continue;
                    var record = entry.getAsJsonObject();
                    double score = score(track, record);
                    if (score <= bestScore) continue;
                    var synced = synced(record);
                    if (synced == null) continue;
                    best = synced;
                    bestScore = score;
                }
            }
        }
        if (best != null) {
            cache.put(track, best);
            if (cache.size() > 32) cache.remove(cache.keySet().iterator().next());
        }
        return best;
    }

    private JsonElement request(String endpoint, String query) throws IOException, InterruptedException {
        var request = HttpRequest.newBuilder(URI.create("https://lrclib.net/api/" + endpoint + "?" + query))
                .timeout(Duration.ofSeconds(7)).header("User-Agent", "OrbitDLC/1.0 (Windows World Lyrics)").build();
        var response = HTTP.send(request, info -> HttpResponse.BodySubscribers.limiting(
                HttpResponse.BodySubscribers.ofByteArray(), MAX_RESPONSE_BYTES));
        if (response.statusCode() == 429) {
            long seconds = response.headers().firstValueAsLong("Retry-After").orElse(60);
            retryAt = System.nanoTime() + Duration.ofSeconds(Math.clamp(seconds, 30, 3600)).toNanos();
            throw new IOException("LRCLIB rate limit");
        }
        if (response.statusCode() >= 500) throw new IOException("LRCLIB service unavailable");
        return response.statusCode() == 200
                ? JsonParser.parseString(new String(response.body(), StandardCharsets.UTF_8)) : null;
    }

    private static LrcLyrics synced(JsonObject record) {
        String lrc = string(record, "syncedLyrics");
        if (lrc.isBlank() || lrc.length() > MAX_LRC_BYTES) return null;
        var parsed = LrcLyrics.parse(lrc);
        return parsed.isEmpty() ? null : parsed;
    }

    private static double score(Track track, JsonObject record) {
        if (!normalizedTitle(track.title).equals(normalizedTitle(string(record, "trackName")))) return Double.NEGATIVE_INFINITY;
        String artist = normalize(track.artist);
        String recordArtist = string(record, "artistName");
        boolean sameArtist = !artist.isEmpty() && artist.equals(normalize(recordArtist));
        if (!artist.isEmpty() && !sameArtist && java.util.Arrays.stream(recordArtist.split("[,;&]|(?i)\\s+feat\\.?\\s+"))
                .map(WorldLyricsSource::normalize).noneMatch(artist::equals)) return Double.NEGATIVE_INFINITY;
        double duration = record.has("duration") && !record.get("duration").isJsonNull()
                ? record.get("duration").getAsDouble() : 0;
        double difference = track.duration > 0 && duration > 0 ? Math.abs(track.duration - duration) : 0;
        String album = normalize(track.album);
        boolean sameAlbum = !album.isEmpty() && album.equals(normalize(string(record, "albumName")));
        if (difference > 3 || (artist.isEmpty() && (!sameAlbum && (track.duration == 0 || duration == 0)))) {
            return Double.NEGATIVE_INFINITY;
        }
        return (sameArtist ? 20 : 0) + (sameAlbum ? 10 : 0) - difference;
    }

    private static String normalizedTitle(String title) {
        return normalize(title.replaceFirst("(?i)\\s*(?:\\[|\\()\\s*(?:feat\\.?|ft\\.?)\\s+.+?(?:\\]|\\))\\s*$", ""));
    }

    private static String encode(String value) { return URLEncoder.encode(value, StandardCharsets.UTF_8); }

    private static String undecorate(String title) {
        String clean = title.replaceAll("^[☆★✦✧]+|[☆★✦✧]+$", "").strip();
        return clean.isEmpty() ? title : clean;
    }

    private static String string(JsonObject record, String key) {
        var value = record.get(key);
        return value == null || value.isJsonNull() ? "" : value.getAsString();
    }

    private static String normalize(String text) {
        return text.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]", "");
    }
}
