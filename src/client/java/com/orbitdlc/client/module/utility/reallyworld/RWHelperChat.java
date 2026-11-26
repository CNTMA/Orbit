package com.orbitdlc.client.module.utility.reallyworld;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.orbitdlc.OrbitDLC;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

final class RWHelperChat {
    private static final String FILTER_RESOURCE = "/assets/orbitdlc/rw/chat-filter.json";
    private static final Filter FILTER = loadFilter();

    private RWHelperChat() {}

    static boolean containsProhibitedWord(String message) {
        String text = message.toLowerCase(Locale.ROOT);
        return FILTER.words().stream().anyMatch(text::contains)
                || FILTER.patterns().stream().anyMatch(pattern -> pattern.matcher(text).find());
    }

    private static Filter loadFilter() {
        try (var input = RWHelperChat.class.getResourceAsStream(FILTER_RESOURCE)) {
            if (input == null) throw new IOException("Missing " + FILTER_RESOURCE);
            var json = JsonParser.parseReader(new InputStreamReader(input, StandardCharsets.UTF_8)).getAsJsonObject();
            var words = strings(json.getAsJsonArray("words"));
            var patterns = strings(json.getAsJsonArray("patterns")).stream()
                    .map(pattern -> Pattern.compile(pattern, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE))
                    .toList();
            return new Filter(words, patterns);
        } catch (IOException | RuntimeException error) {
            OrbitDLC.LOGGER.error("Could not load the RW Helper chat filter", error);
            return new Filter(List.of(), List.of());
        }
    }

    private static List<String> strings(JsonArray entries) {
        return entries.asList().stream().map(JsonElement::getAsString).toList();
    }

    private record Filter(List<String> words, List<Pattern> patterns) {}
}
