package dev.orbitvisual.gui;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

import static dev.orbitvisual.gui.AtlasFont.REGULAR;

final class MenuTextField extends EditBox {
    private static final float SIZE = 15;

    MenuTextField(Font font, String label, int limit) {
        super(font, 120, 26, Component.literal(label));
        setMaxLength(limit);
    }

    void draw(OrbitGraphics g, float x, float y, float width, float height, String hint) {
        float center = y + height / 2;
        String value = getValue();
        if (value.isEmpty() && !isFocused()) {
            REGULAR.draw(g, hint, x, center, SIZE, 0x94e4e9e9);
            return;
        }

        OrbitGraphics text = g.clipped(x, y, width, height, 1);
        float left = x - offset(width);
        float cursorX = left + REGULAR.width(value.substring(0, getCursorPosition()), SIZE);
        String selected = getHighlighted();
        if (isFocused() && !selected.isEmpty()) {
            int cursor = getCursorPosition();
            int start = value.startsWith(selected, cursor) ? cursor : cursor - selected.length();
            float selectionX = left + REGULAR.width(value.substring(0, Math.max(0, start)), SIZE);
            text.round(selectionX, center - 10, REGULAR.width(selected, SIZE), 20, 2, g.accent(103));
        }
        var typing = TypingAnimation.active(this, value);
        if (typing == null) {
            REGULAR.draw(text, value, left, center, SIZE, 0xfff5f6f7);
        } else {
            float[] pen = {left};
            typing.runs(0, value.length(), (from, to, effect) -> {
                var span = value.substring(from, to);
                var animated = text.transform(pen[0], center + SIZE / 2, 0, effect.rise() * SIZE / 9,
                        effect.scale(), effect.alpha());
                REGULAR.draw(animated, span, pen[0], center, SIZE, 0xfff5f6f7);
                pen[0] += REGULAR.width(span, SIZE);
            });
        }
        if (isFocused() && System.currentTimeMillis() / 500 % 2 == 0) {
            text.round(cursorX, center - 8, 1, 16, 0.5f, g.accent());
        }
    }

    void point(float x, float width, boolean select) {
        setFocused(true);
        String value = getValue();
        float target = x + offset(width);
        float pen = 0;
        int index = 0;
        while (index < value.length()) {
            int end = value.offsetByCodePoints(index, 1);
            float advance = REGULAR.width(value.substring(index, end), SIZE);
            if (target < pen + advance / 2) break;
            pen += advance;
            index = end;
        }
        moveCursorTo(index, select);
    }

    private float offset(float width) {
        float position = REGULAR.width(getValue().substring(0, getCursorPosition()), SIZE);
        return Math.max(0, position - width + 2);
    }
}
