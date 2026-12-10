package dev.orbitvisual.lyrics;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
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
import java.util.Locale;
import java.util.regex.Pattern;

final class LyricsSource {
    record Track(String artist, String title, String album, long seconds) {
        static Track from(String artist, String title, String album, long ms) {
            artist = artist.replaceFirst("(?i)\\s*-\\s*Topic$", "").strip();
            title = title.replaceFirst("(?i)\\s*[\\[(](?:official (?:music )?(?:video|audio)|lyrics?|lyric video)[\\])]\\s*$", "").strip();
            String[] parts = title.split(" [–—-] ", 2);
            if (parts.length == 2 && (artist.isBlank() || clean(artist).equals(clean(parts[0])))) {
                artist = parts[0].strip();
                title = parts[1].strip();
            }
            return new Track(artist, title, album.strip(), Math.max(0, Math.round(ms / 1000.0)));
        }
    }

    private static final Pattern UNSAFE = Pattern.compile("[<>:\"/\\\\|?*\\p{Cntrl}]");
    private static final String LRCLIB = "https://lrclib.net/api/";
    private static final String AMLL = "https://api.amll.dev/v1/lyrics/";
    private final Path folder;
    private static class Http {
        static final HttpClient CLIENT = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build();
    }
    LyricsSource(Path folder) { this.folder = folder; }

    Lyrics find(Track track) throws IOException, InterruptedException {
        String base = UNSAFE.matcher(track.artist().isBlank() ? track.title() : track.artist() + " - " + track.title()).replaceAll("_");
        if (!base.isBlank() && base.length() < 220) {
            Path file = folder.resolve(base + ".lrc");
            if (Files.isRegularFile(file) && Files.size(file) <= 1024 * 1024) {
                var local = Lyrics.parse(Files.readString(file), track.seconds() * 1000);
                if (!local.words().isEmpty()) return local;
            }
        }
        if (track.artist().isBlank() || track.title().isBlank()) return Lyrics.EMPTY;
        try {
            var timed = wordTimings(track);
            if (!timed.words().isEmpty()) return timed;
        } catch (InterruptedException cancelled) { throw cancelled; }
        catch (Exception unavailable) { /* Continue with the independent LRC catalogue. */ }
        var query = "artist_name=" + encode(track.artist()) + "&track_name=" + encode(track.title());
        if (!track.album().isBlank() && track.seconds() > 0) {
            var exact = get(LRCLIB + "get-cached?" + query + "&album_name=" + encode(track.album()) + "&duration=" + track.seconds());
            if (exact.isJsonObject()) {
                var lyrics = lyrics(exact.getAsJsonObject(), track);
                if (!lyrics.words().isEmpty()) return lyrics;
            }
        }
        var results = get(LRCLIB + "search?" + query);
        Lyrics best = Lyrics.EMPTY;
        double bestScore = Double.POSITIVE_INFINITY;
        if (results.isJsonArray()) for (var item : results.getAsJsonArray()) {
            var r = item.getAsJsonObject();
            String artist = clean(text(r, "artistName"));
            if (!clean(text(r, "trackName")).equals(clean(track.title())) ||
                    !(artist.equals(clean(track.artist())) || artist.equals(clean(track.artist() + track.artist())))) continue;
            double delta = track.seconds() == 0 ? 0 : Math.abs(r.get("duration").getAsDouble() - track.seconds());
            if (delta > 5) continue;
            double score = delta + (clean(text(r, "albumName")).equals(clean(track.album())) ? 0 : 1);
            if (score >= bestScore) continue;
            var lyrics = lyrics(r, track);
            if (!lyrics.words().isEmpty()) { best = lyrics; bestScore = score; }
        }
        return best;
    }

    private Lyrics wordTimings(Track track) throws Exception {
        var matches = get(AMLL + "search?musicName=" + encode(track.title()) + "&artistName=" + encode(track.artist()) + "&pageSize=8");
        var items = matches.getAsJsonObject().getAsJsonObject("data").getAsJsonArray("items");
        JsonObject candidate = null;
        for (var item : items) {
            var song = item.getAsJsonObject();
            if (!matches(song, "musicNames", track.title()) || !matches(song, "artistNames", track.artist())) continue;
            if (candidate == null) candidate = song;
            if (matches(song, "albumNames", track.album())) { candidate = song; break; }
        }
        if (candidate == null) return Lyrics.EMPTY;
        var entry = get(AMLL + "get?id=" + candidate.get("id").getAsLong()).getAsJsonObject().getAsJsonObject("data");
        return TimedText.parse(text(entry, "lyrics"), track.seconds() * 1000);
    }
    private static boolean matches(JsonObject entry, String key, String value) {
        String normalized = clean(value);
        if (normalized.isEmpty() || !entry.has(key)) return false;
        for (var alias : entry.getAsJsonArray(key)) if (normalized.equals(clean(alias.getAsString()))) return true;
        return false;
    }
    private com.google.gson.JsonElement get(String url) throws IOException, InterruptedException {
        var req = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(7)).header("User-Agent", "OrbitVisual (WorldLyrics)").GET().build();
        var result = Http.CLIENT.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (result.statusCode() == 404) return com.google.gson.JsonNull.INSTANCE;
        if (result.statusCode() != 200) throw new IOException("Lyrics lookup returned HTTP " + result.statusCode());
        return JsonParser.parseString(result.body());
    }

    private static Lyrics lyrics(JsonObject entry, Track track) {
        String lrc = text(entry, "syncedLyrics");
        return lrc.isBlank() ? Lyrics.EMPTY : Lyrics.parse(lrc, track.seconds() * 1000);
    }
    static String text(JsonObject obj, String key) {
        return obj.has(key) && obj.get(key).isJsonPrimitive() ? obj.get(key).getAsString() : "";
    }
    private static String encode(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8); }
    private static String clean(String s) { return s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]", ""); }
}
