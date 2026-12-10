package dev.orbitvisual.gui;

import dev.orbitvisual.OrbitVisual;
import dev.orbitvisual.module.AnimationsModule;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.MultilineTextField;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.WeakHashMap;

/** Temporary presentation of accepted edits. Minecraft always owns the underlying text and cursor. */
public final class TypingAnimation {
    private static final WeakHashMap<Object, TypingAnimation> FIELDS = new WeakHashMap<>();
    private static final int MAX_PULSES = 10;
    private final ArrayList<Pulse> pulses = new ArrayList<>();
    private String value;

    private record Pulse(int start, int end, long created) {}
    record Effect(float rise, float scale, float alpha) {
        static final Effect STILL = new Effect(0, 1, 1);
    }

    @FunctionalInterface
    interface RunConsumer { void draw(int start, int end, Effect effect); }

    private TypingAnimation() {}

    public static boolean enabled() {
        var m = OrbitVisual.animations();
        return m != null && m.enabled() && m.typing() && m.strength() > 0;
    }

    public static void reset(Object field) { FIELDS.remove(field); }

    public static void accepted(Object field, String before, String after, int start, int replacedEnd, int cursor) {
        if (before.equals(after)) return;
        if (!enabled() || cursor <= start || cursor > after.length()
                || before.length() - replacedEnd != after.length() - cursor
                || !after.regionMatches(0, before, 0, start)
                || !after.regionMatches(cursor, before, replacedEnd, before.length() - replacedEnd)) {
            reset(field);
            return;
        }
        var animation = FIELDS.computeIfAbsent(field, ignored -> new TypingAnimation());
        if (animation.value != before) animation.pulses.clear();
        animation.pulses.removeIf(pulse -> pulse.end > start);
        if (animation.pulses.size() >= MAX_PULSES) animation.pulses.removeFirst();
        animation.pulses.add(new Pulse(start, cursor, System.nanoTime()));
        animation.value = after;
    }

    static TypingAnimation active(Object field, String value) {
        var animation = FIELDS.get(field);
        if (animation == null) return null;
        if (animation.value == value && enabled()) {
            long cutoff = System.nanoTime() - OrbitVisual.animations().durationMs() * 1_000_000L;
            animation.pulses.removeIf(pulse -> pulse.created <= cutoff);
            if (!animation.pulses.isEmpty()) return animation;
        }
        reset(field);
        return null;
    }

    private Effect effect(Pulse p, long now) {
        var module = OrbitVisual.animations();
        float t = Math.clamp((now - p.created) / (module.durationMs() * 1_000_000f), 0, 1);
        float rest = 1 - t;
        float amp = rest * rest * module.strength();
        float rise = switch (module.style()) {
            case GLIDE -> 4 * amp;
            case ZOOM -> amp;
            case SPRING -> (float) Math.cos(t * 7.3) * 4.5f * amp;
        };
        float scale = module.style() == AnimationsModule.Style.ZOOM ? 1 - .30f * amp : 1;
        return new Effect(rise, scale, 1 - .68f * amp);
    }

    void runs(int start, int end, RunConsumer draw) {
        long now = System.nanoTime();
        int pos = start;
        for (Pulse p : pulses) {
            if (p.end <= pos || p.start >= end) continue;
            int visibleStart = Math.max(pos, p.start);
            if (pos < visibleStart) draw.draw(pos, visibleStart, Effect.STILL);
            pos = Math.min(end, p.end);
            draw.draw(visibleStart, pos, effect(p, now));
        }
        if (pos < end) draw.draw(pos, end, Effect.STILL);
    }

    public static boolean draw(Object field, String value, int start, GuiGraphicsExtractor g, Font font,
                               FormattedCharSequence text, int x, int y, int color, boolean shadow) {
        var animation = active(field, value);
        if (animation == null || start >= animation.pulses.getLast().end) return false;
        int[] cursor = {start};
        boolean[] logical = {true};
        text.accept((index, style, cp) -> {
            if (cursor[0] >= value.length() || value.codePointAt(cursor[0]) != cp) logical[0] = false;
            cursor[0] += Character.charCount(cp);
            return true;
        });
        int end = cursor[0];
        if (end <= animation.pulses.getFirst().start || end == start) return false;
        // Keep bidirectional visual order, masking and custom formatters intact when offsets don't map.
        if (!logical[0]) {
            render(g, font, text, x, y, color, shadow, animation.effect(animation.pulses.getLast(), System.nanoTime()));
        } else {
            float[] pen = {x};
            animation.runs(start, end, (from, to, effect) -> {
                FormattedCharSequence span = from == start && to == end ? text : sink -> {
                    int[] pos = {start};
                    return text.accept((index, style, cp) -> {
                        int local = pos[0];
                        pos[0] += Character.charCount(cp);
                        return local < from || local >= to || sink.accept(index, style, cp);
                    });
                };
                render(g, font, span, pen[0], y, color, shadow, effect);
                pen[0] += font.getSplitter().stringWidth(span);
            });
        }
        return true;
    }

    public static boolean drawPlain(MultilineTextField field, int start, GuiGraphicsExtractor g, Font font,
                                    String text, int x, int y, int color, boolean shadow) {
        if (!FIELDS.containsKey(field)) return false;
        var ordered = Language.getInstance().getVisualOrder(FormattedText.of(text));
        return draw(field, field.value(), start, g, font, ordered, x, y, color, shadow);
    }

    private static void render(GuiGraphicsExtractor g, Font font, FormattedCharSequence text, float x, float y,
                               int color, boolean shadow, Effect effect) {
        var pose = g.pose();
        pose.pushMatrix();
        try {
            pose.translate(x, y + effect.rise + (1 - effect.scale) * font.lineHeight).scale(effect.scale);
            int alpha = Math.round((color >>> 24) * effect.alpha);
            g.text(font, text, 0, 0, (color & 0x00ffffff) | alpha << 24, shadow);
        } finally {
            pose.popMatrix();
        }
    }
}
