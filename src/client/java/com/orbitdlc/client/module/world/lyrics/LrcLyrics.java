package com.orbitdlc.client.module.world.lyrics;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Pattern;

final class LrcLyrics {
    private static final String TIME = "(\\d{1,4}):([0-5]\\d)(?:[.:](\\d{1,3}))?";
    private static final Pattern LINE = Pattern.compile("\\[" + TIME + "\\]");
    private static final Pattern WORD = Pattern.compile("<" + TIME + ">");
    private static final Pattern OFFSET = Pattern.compile("(?im)^\\[offset:([+-]?\\d{1,7})\\]\\s*$");

    record Word(long time, int end) {}

    record Line(long time, String text, List<Word> words) {
        int sungCharacters(long position) {
            if (words.isEmpty()) return text.length();
            int sung = 0;
            for (var word : words) {
                if (word.time > position) break;
                sung = word.end;
            }
            return sung;
        }
    }

    private final List<Line> lines;

    private LrcLyrics(List<Line> lines) { this.lines = lines; }

    static LrcLyrics parse(String source) {
        var all = new ArrayList<Line>();
        var offset = OFFSET.matcher(source);
        long shift = offset.find() ? Long.parseLong(offset.group(1)) : 0;
        for (String raw : source.lines().toList()) {
            String row = raw.replace("\uFEFF", "").strip();
            var tags = LINE.matcher(row);
            var times = new ArrayList<Long>();
            int cursor = 0;
            while (tags.find(cursor) && tags.start() == cursor) {
                times.add(milliseconds(tags.group(1), tags.group(2), tags.group(3)) - shift);
                cursor = tags.end();
            }
            if (times.isEmpty()) continue;
            String timedText = row.substring(cursor).stripLeading();
            var markers = WORD.matcher(timedText);
            var words = new ArrayList<Word>();
            var plain = new StringBuilder();
            int start = 0;
            long wordTime = times.getFirst();
            while (markers.find()) {
                if (markers.start() > start) {
                    plain.append(timedText, start, markers.start());
                    words.add(new Word(wordTime, plain.length()));
                }
                wordTime = milliseconds(markers.group(1), markers.group(2), markers.group(3)) - shift;
                start = markers.end();
            }
            if (start < timedText.length()) {
                plain.append(timedText.substring(start));
                if (start > 0) words.add(new Word(wordTime, plain.length()));
            }
            String text = plain.toString();
            for (long time : times) all.add(new Line(time, text, times.size() == 1 ? List.copyOf(words) : List.of()));
        }
        all.sort(Comparator.comparingLong(Line::time));
        return new LrcLyrics(all.stream().allMatch(line -> line.text().isBlank()) ? List.of() : List.copyOf(all));
    }

    private static long milliseconds(String minutes, String seconds, String fraction) {
        int millis = fraction == null ? 0 : Integer.parseInt((fraction + "00").substring(0, 3));
        return Long.parseLong(minutes) * 60_000 + Long.parseLong(seconds) * 1000 + millis;
    }

    int indexAt(long position) {
        int lo = 0, hi = lines.size();
        while (lo < hi) {
            int mid = (lo + hi) >>> 1;
            if (lines.get(mid).time <= position) lo = mid + 1;
            else hi = mid;
        }
        return lo - 1;
    }

    Line line(int index) { return lines.get(index); }
    int size() { return lines.size(); }
    boolean isEmpty() { return lines.isEmpty(); }
}
