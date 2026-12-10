package dev.orbitvisual.gui;

import dev.orbitvisual.module.TargetHudModule;
import dev.orbitvisual.module.TargetHudModule.Mode;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.util.ARGB;

import static dev.orbitvisual.gui.AtlasFont.MEDIUM;
import static dev.orbitvisual.gui.ClickGui.inside;

final class TargetHudSettings implements ModuleSettings {
    private static final Mode[] MODES = Mode.values();
    private static final int LEFT_WIDTH = 134, RIGHT_WIDTH = 164, HEIGHT = 38;
    private static final int TRACK_X = 25, TRACK_Y = 197, TRACK_WIDTH = 280;
    private final TargetHudModule module;
    private final float[] selected = new float[MODES.length];
    private boolean sizing, sizeFocused;

    TargetHudSettings(TargetHudModule module) {
        this.module = module;
        selected[module.mode().ordinal()] = 1;
    }

    @Override public float height() { return module.mode() == Mode.SQUARE ? 218 : 168; }

    @Override public void advance(float seconds) {
        for (Mode mode : MODES) {
            int i = mode.ordinal();
            selected[i] = Motion.approach(selected[i], module.mode() == mode ? 1 : 0, seconds, 20);
        }
    }

    @Override public void draw(OrbitGraphics g, float x, float y, float mx, float my) {
        MEDIUM.draw(g, "Режим", x + 17, y + 18, 14, 0xffe6eef3);
        for (Mode mode : MODES) {
            float left = x + left(mode), top = y + top(mode), width = width(mode);
            float active = selected[mode.ordinal()];
            boolean hovered = inside(mx, my, left, top, width, HEIGHT);
            g.controlGlass(left, top, width, HEIGHT);
            g.round(left + 1, top + 1, width - 2, HEIGHT - 2, 7, g.accent(Math.round(active * 62) + (hovered ? 19 : 0)));
            int ink = ARGB.srgbLerp(active, 0xffc7d5de, g.accentLight(.42f));
            glyph(g, mode, left + 16, top + HEIGHT / 2f, ink);
            MEDIUM.draw(g, mode.label, left + 31, top + HEIGHT / 2f, 13, ink);
            if (active > .01f) {
                int check = g.accent(Math.round(active * 240));
                g.line(left + width - 16, top + 19, left + width - 13, top + 22, 1.6f, check);
                g.line(left + width - 13, top + 22, left + width - 7, top + 15, 1.6f, check);
            }
        }
        if (module.mode() == Mode.SQUARE) {
            g.controlGlass(x + 13, y + 163, 304, 48);
            float start = x + TRACK_X, track = y + TRACK_Y;
            String value = module.squareSize() + "%";
            MEDIUM.draw(g, "Размер квадрата", start, y + 178, 13, 0xffdce7ed);
            MEDIUM.draw(g, value, start + TRACK_WIDTH - MEDIUM.width(value, 13), y + 178, 13, g.accentLight(.28f));
            float fill = TRACK_WIDTH * (float)(module.squareSize() - TargetHudModule.MIN_SQUARE_SIZE)
                    / (TargetHudModule.MAX_SQUARE_SIZE - TargetHudModule.MIN_SQUARE_SIZE);
            g.round(start, track, TRACK_WIDTH, 3, 1.5f, g.surface(185));
            if (fill > 0) g.round(start, track, fill, 3, 1.5f, g.accent());
            dot(g, start + fill, track + 1.5f, sizeFocused ? 5 : 4, g.accentLight(.65f));
        }
    }

    private static void glyph(OrbitGraphics g, Mode mode, float x, float y, int ink) {
        switch (mode) {
            case SOULS -> {
                for (int sign = -1; sign <= 1; sign += 2) {
                    g.line(x + sign * 2, y + sign * 5, x + sign * 6, y, 1, ink);
                    g.line(x + sign * 6, y, x + sign * 5, y - sign * 5, 2, ink);
                    dot(g, x + sign * 5, y - sign * 5, 1.7f, ink);
                }
            }
            case INVOKER -> {
                dot(g, x - 4.5f, y + 3, 3.2f, ink);
                dot(g, x + 4.5f, y + 3, 3.2f, ink);
                dot(g, x, y - 5, 3.2f, ink);
            }
            case JELLO -> {
                for (int i = 0; i < 2; i++) {
                    float h = y - 4 + i * 6;
                    g.line(x - 7, h, x, h + 2.5f, 1.5f, ink);
                    g.line(x, h + 2.5f, x + 7, h, 1.5f, ink);
                }
            }
            case CRYSTALS -> {
                g.line(x, y - 8, x + 5.2f, y - 1, 1.5f, ink);
                g.line(x + 5.2f, y - 1, x, y + 8, 1.5f, ink);
                g.line(x, y + 8, x - 5.2f, y - 1, 1.5f, ink);
                g.line(x - 5.2f, y - 1, x, y - 8, 1.5f, ink);
                g.line(x - 5.2f, y - 1, x + 5.2f, y - 1, 1, ink);
                g.line(x + 1.4f, y - 1, x, y + 7, 1, ink);
            }
            case SQUARE -> {
                g.line(x - 6, y - 6, x + 6, y - 6, 1.7f, ink);
                g.line(x + 6, y - 6, x + 6, y + 6, 1.7f, ink);
                g.line(x + 6, y + 6, x - 6, y + 6, 1.7f, ink);
                g.line(x - 6, y + 6, x - 6, y - 6, 1.7f, ink);
            }
            case SNAKE -> {
                for (int sign = -1; sign <= 1; sign += 2) {
                    g.line(x + sign * 7, y + sign * 1.5f, x + sign * 4, y + sign * 3.5f, 1.2f, ink);
                    g.line(x + sign * 4, y + sign * 3.5f, x - sign * 1.5f, y + sign * 3.5f, 1.8f, ink);
                    g.line(x - sign * 1.5f, y + sign * 3.5f, x - sign * 6, y + sign * 2.5f, 2.4f, ink);
                }
            }
        }
    }

    private static void dot(OrbitGraphics g, float x, float y, float radius, int ink) {
        g.round(x - radius, y - radius, radius * 2, radius * 2, radius, ink);
    }

    @Override public boolean click(float x, float y, boolean select) {
        if (module.mode() == Mode.SQUARE && inside(x, y, 13, TRACK_Y - 10, 304, 23)) {
            sizeFocused = sizing = true;
            return drag(x, y);
        }
        for (Mode mode : MODES) {
            if (inside(x, y, left(mode), top(mode), width(mode), HEIGHT)) {
                blur();
                module.setMode(mode);
                return true;
            }
        }
        return false;
    }

    @Override public boolean keyPressed(KeyEvent event) {
        if (module.mode() == Mode.SQUARE && event.isCycleFocus() && !event.hasShiftDown() && !sizeFocused) {
            sizeFocused = true;
            return true;
        }
        if (sizeFocused && (event.isLeft() || event.isRight())) {
            int amount = event.hasShiftDown() ? 5 : 1;
            module.setSquareSize(module.squareSize() + (event.isRight() ? amount : -amount));
            module.save();
            return true;
        }
        if (sizeFocused && event.isCycleFocus() && event.hasShiftDown()) {
            sizeFocused = false;
            return true;
        }
        int step;
        if (event.isUp()) step = -2;
        else if (event.isDown()) step = 2;
        else if (event.isLeft() || event.isCycleFocus() && event.hasShiftDown()) step = -1;
        else if (event.isRight() || event.isCycleFocus()) step = 1;
        else return false;
        sizeFocused = false;
        module.setMode(MODES[Math.floorMod(module.mode().ordinal() + step, MODES.length)]);
        return true;
    }

    @Override public boolean drag(float x, float y) {
        if (!sizing) return false;
        float fraction = Math.clamp((x - TRACK_X) / TRACK_WIDTH, 0f, 1f);
        module.setSquareSize(TargetHudModule.MIN_SQUARE_SIZE + Math.round(fraction
                * (TargetHudModule.MAX_SQUARE_SIZE - TargetHudModule.MIN_SQUARE_SIZE)));
        return true;
    }

    @Override public boolean release() {
        if (!sizing) return false;
        sizing = false;
        module.save();
        return true;
    }

    @Override public void blur() {
        release();
        sizeFocused = false;
    }

    private static int left(Mode mode) { return mode.ordinal() % 2 == 0 ? 13 : 13 + LEFT_WIDTH + 6; }
    private static int top(Mode mode) { return 32 + mode.ordinal() / 2 * 43; }
    private static int width(Mode mode) { return mode.ordinal() % 2 == 0 ? LEFT_WIDTH : RIGHT_WIDTH; }
}
