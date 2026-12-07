package com.orbitdlc.client.ui.hud;

import brokke.cc.util.animation.Animation;
import brokke.cc.util.animation.Easing;

import java.util.LinkedHashMap;

final class HudMotion<T> {
    private final LinkedHashMap<String, Entry<T>> entries = new LinkedHashMap<>();

    @FunctionalInterface
    interface Painter<T> { void draw(T value, float x, float y, float size, float opacity); }

    void show(String key, T value, float x, float y, float size, boolean animated) {
        var entry = entries.computeIfAbsent(key, ignored -> new Entry<>(x, y, size));
        entry.value = value;
        entry.targetX = x;
        entry.targetY = y;
        entry.targetSize = size;
        entry.animated = animated;
        entry.present = true;
    }

    void draw(boolean animated, Painter<T> painter) {
        var iterator = entries.values().iterator();
        boolean dragging = HudDrag.dragging();
        while (iterator.hasNext()) {
            var entry = iterator.next();
            if (animated && entry.animated) {
                entry.opacity.animate(entry.present ? 1f : 0f, 0, entry.present ? 8f : 7f, Easing.CUBIC_OUT);
            } else {
                entry.opacity.set(entry.present ? 1f : 0f);
            }
            if (!entry.present && entry.opacity.isDone()) {
                iterator.remove();
                continue;
            }
            if (animated && entry.animated && !dragging) {
                entry.x.animate(entry.targetX, 0, 9f, Easing.CUBIC_OUT);
                entry.y.animate(entry.targetY, 0, 9f, Easing.CUBIC_OUT);
                entry.size.animate(entry.targetSize, 0, 9f, Easing.CUBIC_OUT);
            } else {
                entry.x.set(entry.targetX);
                entry.y.set(entry.targetY);
                entry.size.set(entry.targetSize);
            }
            float opacity = entry.opacity.value();
            if (opacity > 0.018f) painter.draw(entry.value, entry.x.value(), entry.y.value(), entry.size.value(), opacity);
            entry.present = false;
        }
    }

    void clear() { entries.clear(); }

    private static final class Entry<T> {
        private final Animation x, y, size;
        private final Animation opacity = new Animation();
        private T value;
        private float targetX, targetY, targetSize;
        private boolean present, animated;

        Entry(float x, float y, float size) {
            this.x = new Animation(x);
            this.y = new Animation(y);
            this.size = new Animation(size);
        }
    }
}
