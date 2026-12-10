package dev.orbitvisual.lyrics;

import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.xml.sax.InputSource;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Pattern;

final class TimedText {
    private static final Pattern TOKENS = Pattern.compile("\\s+|\\S+");

    static Lyrics parse(String xml, long duration) throws Exception {
        if (xml.isBlank() || xml.length() > 1024 * 1024) return Lyrics.EMPTY;
        var factory = DocumentBuilderFactory.newDefaultNSInstance();
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
        var doc = factory.newDocumentBuilder().parse(new InputSource(new StringReader(xml)));
        var bodies = doc.getElementsByTagNameNS("*", "body");
        if (bodies.getLength() == 0) return Lyrics.EMPTY;
        var body = (Element)bodies.item(0);
        long length = clock(body.getAttribute("dur"));
        if (duration > 0 && length > 0 && (length > duration + 3500 || length < duration - 20000)) return Lyrics.EMPTY;
        var rows = body.getElementsByTagNameNS("*", "p");
        var words = new ArrayList<Lyrics.Cue>();
        var lines = new ArrayList<Lyrics.Cue>();
        for (int i = 0; i < rows.getLength(); i++) {
            var row = (Element)rows.item(i);
            long start = clock(row.getAttribute("begin")), end = clock(row.getAttribute("end"));
            if (start < 0 || end <= start) continue;
            var line = new Line();
            line.read(row, -1, -1);
            line.finish();
            if (line.cues.isEmpty()) continue;
            words.addAll(line.cues);
            lines.add(new Lyrics.Cue(start, end, line.text.toString().strip()));
        }
        words.sort(Comparator.comparingLong(Lyrics.Cue::start));
        lines.sort(Comparator.comparingLong(Lyrics.Cue::start));
        return new Lyrics(List.copyOf(words), List.copyOf(lines));
    }

    // Whitespace between spans separates words. Adjacent timed Latin syllables form one word.
    private static final class Line {
        final ArrayList<Lyrics.Cue> cues = new ArrayList<>();
        final StringBuilder text = new StringBuilder(), word = new StringBuilder();
        long first, last;

        void read(Node parent, long begin, long end) {
            for (Node node = parent.getFirstChild(); node != null; node = node.getNextSibling()) {
                if (node instanceof Element span) {
                    if (!"span".equals(span.getLocalName()) || span.hasAttributeNS("http://www.w3.org/ns/ttml#metadata", "role")) continue;
                    long at = span.hasAttribute("begin") ? clock(span.getAttribute("begin")) : begin;
                    long until = span.hasAttribute("end") ? clock(span.getAttribute("end")) : end;
                    read(span, at, until);
                } else if (node.getNodeType() == Node.TEXT_NODE || node.getNodeType() == Node.CDATA_SECTION_NODE) {
                    var tokens = TOKENS.matcher(node.getNodeValue());
                    while (tokens.find()) {
                        String piece = tokens.group();
                        if (piece.isBlank()) {
                            finish();
                            if (!text.isEmpty() && text.charAt(text.length() - 1) != ' ') text.append(' ');
                        } else {
                            text.append(piece);
                            if (begin < 0 || end <= begin) continue;
                            int cp = piece.codePointAt(0);
                            var script = Character.UnicodeScript.of(cp);
                            if (script == Character.UnicodeScript.HAN || script == Character.UnicodeScript.HIRAGANA
                                    || script == Character.UnicodeScript.KATAKANA || script == Character.UnicodeScript.HANGUL) finish();
                            if (word.isEmpty()) first = begin;
                            word.append(piece);
                            last = end;
                        }
                    }
                }
            }
        }
        void finish() {
            if (word.isEmpty()) return;
            cues.add(new Lyrics.Cue(first, last, word.toString()));
            word.setLength(0);
        }
    }

    private static long clock(String time) {
        if (time.isEmpty()) return -1;
        try {
            if (time.endsWith("ms")) return Math.round(Double.parseDouble(time.substring(0, time.length() - 2)));
            if (time.endsWith("s")) time = time.substring(0, time.length() - 1);
            double seconds = 0;
            for (String part : time.split(":")) seconds = seconds * 60 + Double.parseDouble(part);
            return Math.round(seconds * 1000);
        } catch (NumberFormatException ignored) { return -1; }
    }
}
