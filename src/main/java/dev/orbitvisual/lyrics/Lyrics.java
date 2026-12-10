package dev.orbitvisual.lyrics;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;

public record Lyrics(List<Cue> words, List<Cue> lines) {
    public record Cue(long start, long end, String text) {}
    private record Row(long start, String text) {}
    private static final String CLOCK = "(\\d{1,4}):([0-5]\\d)(?:[.:](\\d{1,3}))?";
    private static final Pattern LINE = Pattern.compile("\\[" + CLOCK + "\\]");
    private static final Pattern WORD = Pattern.compile("<" + CLOCK + ">");
    private static final Pattern OFFSET = Pattern.compile("(?im)^\\s*\\[offset:\\s*([+-]?\\d{1,8})\\s*\\]");
    public static final Lyrics EMPTY = new Lyrics(List.of(), List.of());

    public static Lyrics parse(String lrc, long duration) {
        var rows = new ArrayList<Row>();
        var offsetTag = OFFSET.matcher(lrc);
        long offset = offsetTag.find() ? Long.parseLong(offsetTag.group(1)) : 0;
        for (String line : lrc.split("\\R")) {
            var matches = LINE.matcher(line).results().toList();
            if (matches.isEmpty()) continue;
            String text = line.substring(matches.getLast().end()).strip();
            for (var match : matches) rows.add(new Row(time(match) - offset, text));
        }
        rows.sort(Comparator.comparingLong(Row::start));
        var lines = new ArrayList<Cue>();
        var words = new ArrayList<Cue>();
        for (int i = 0; i < rows.size(); i++) {
            var row = rows.get(i);
            long start = row.start();
            long next = i + 1 < rows.size() ? rows.get(i + 1).start() : duration > start ? duration : start + 4500;
            String plain = WORD.matcher(row.text()).replaceAll("").strip();
            if (plain.isEmpty() || next <= start) continue;
            // A long instrumental break after a line must not stretch its words across the break.
            long end = next - start <= 7000 ? next : Math.min(next, start + Math.max(2200, plain.codePointCount(0, plain.length()) * 125L));
            var marks = WORD.matcher(row.text()).results().toList();
            if (marks.isEmpty()) {
                distribute(words, start, end, plain);
            } else {
                distribute(words, start, Math.min(next, time(marks.getFirst()) - offset),
                        row.text().substring(0, marks.getFirst().start()).strip());
                for (int j = 0; j < marks.size(); j++) {
                    var mark = marks.get(j);
                    long at = time(mark) - offset;
                    long until = j + 1 < marks.size() ? time(marks.get(j + 1)) - offset : Math.max(end, at + 450);
                    int stop = j + 1 < marks.size() ? marks.get(j + 1).start() : row.text().length();
                    String segment = row.text().substring(mark.end(), stop).strip();
                    distribute(words, at, Math.min(next, until), segment);
                    end = Math.min(next, Math.max(end, until));
                }
            }
            lines.add(new Cue(start, end, plain));
        }
        words.sort(Comparator.comparingLong(Cue::start));
        return new Lyrics(List.copyOf(words), List.copyOf(lines));
    }

    private static long time(MatchResult match) {
        String fraction = match.group(3);
        int ms = fraction == null ? 0 : Integer.parseInt((fraction + "00").substring(0, 3));
        return Long.parseLong(match.group(1)) * 60000 + Integer.parseInt(match.group(2)) * 1000L + ms;
    }

    private static void distribute(List<Cue> result, long start, long end, String text) {
        if (text.isBlank() || end <= start) return;
        var tokens = text.split("\\s+");
        int total = 0;
        for (String token : tokens) total += weight(token);
        int done = 0;
        for (String token : tokens) {
            long at = start + (end - start) * done / total;
            done += weight(token);
            result.add(new Cue(at, start + (end - start) * done / total, token));
        }
    }

    private static int weight(String token) {
        return 2 + Math.min(10, token.codePointCount(0, token.length()));
    }

    public static int indexAt(List<Cue> cues, long ms) {
        int low = 0, high = cues.size();
        while (low < high) {
            int mid = (low + high) >>> 1;
            if (cues.get(mid).start() <= ms) low = mid + 1;
            else high = mid;
        }
        return low - 1;
    }
}
