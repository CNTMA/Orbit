package dev.orbitvisual.gui;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.renderpearl.api.textures.FilterMode;
import dev.orbitvisual.OrbitVisual;
import dev.orbitvisual.module.WorldParticlesModule;
import dev.orbitvisual.module.WorldParticlesModule.Mode;
import dev.orbitvisual.module.WorldParticlesModule.Slider;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

import static dev.orbitvisual.gui.AtlasFont.MEDIUM;
import static dev.orbitvisual.gui.AtlasFont.REGULAR;
import static dev.orbitvisual.gui.ClickGui.inside;

final class WorldParticlesSettings implements ModuleSettings {
    private static final Identifier ATLAS = OrbitVisual.id("textures/effect/world_particles.png");
    private static final Mode[] MODES = Mode.values();
    private static final Slider[] SLIDERS = Slider.values();
    private static final int[] MIX_PREVIEW = {0, 3, 9};
    private static final int COL_X = 13, COL_STEP = 155, COL_WIDTH = 149, TILE_HEIGHT = 31, TILE_STEP = 35;
    private static final int TRACK_X = 25, TRACK_WIDTH = 280, FIRST_SLIDER = 280, ROW_HEIGHT = 33;
    private static final int COLOR_Y = FIRST_SLIDER + SLIDERS.length * ROW_HEIGHT + 12;
    private static final int COLOR_INDEX = MODES.length + SLIDERS.length;
    private final WorldParticlesModule module;
    private final ColorSetting color;
    private final float[] selections = new float[MODES.length], fills = new float[SLIDERS.length];
    private int focused = -1;
    private boolean dragging;

    WorldParticlesSettings(WorldParticlesModule module, Font font) {
        this.module = module;
        color = new ColorSetting(font, "Цвет частиц", COLOR_Y, module::color, module::renderedColor, module::setColor, module::save);
        selections[module.mode().ordinal()] = 1;
        for (int i = 0; i < SLIDERS.length; i++) fills[i] = fraction(SLIDERS[i]);
    }

    @Override public ColorSetting color() { return color; }
    @Override public float height() { return COLOR_Y + 47; }

    @Override public void advance(float seconds) {
        for (int i = 0; i < MODES.length; i++) {
            selections[i] = Motion.approach(selections[i], module.mode() == MODES[i] ? 1 : 0, seconds, 24);
        }
        for (int i = 0; i < SLIDERS.length; i++) {
            float value = fraction(SLIDERS[i]);
            fills[i] = dragging && focused == MODES.length + i ? value : Motion.approach(fills[i], value, seconds, 24);
        }
        color.advance(seconds);
    }

    @Override public void draw(OrbitGraphics g, float x, float y, float mx, float my) {
        MEDIUM.draw(g, "Форма частиц", x + 17, y + 18, 14, 0xffeff5f5);
        TextureSetup atlas = OrbitGraphics.texture(ATLAS, FilterMode.LINEAR);
        int tint = 0xff000000 | module.renderedColor();
        for (Mode mode : MODES) {
            int i = mode.ordinal();
            float left = x + left(mode), top = y + top(mode), width = width(mode);
            float center = top + TILE_HEIGHT / 2f;
            boolean hovered = inside(mx, my, left, top, width, TILE_HEIGHT);
            g.controlGlass(left, top, width, TILE_HEIGHT);
            int opacity = Math.round(selections[i] * 66) + (focused == i ? 31 : hovered ? 18 : 0);
            if (opacity > 0) g.round(left + 1, top + 1, width - 2, TILE_HEIGHT - 2, 7, g.accent(opacity));
            if (mode == Mode.MIX) {
                for (int j = 0; j < MIX_PREVIEW.length; j++) {
                    sprite(g, atlas, MIX_PREVIEW[j], left + 9 + j * 16, center - 8, 16, tint);
                }
            } else {
                sprite(g, atlas, mode.tile(), left + 8, center - 10, 20, tint);
            }
            MEDIUM.draw(g, mode.label, left + (mode == Mode.MIX ? 68 : 35), center, 13,
                    module.mode() == mode ? g.accentLight(.48f) : 0xffdee9ee);
            if (module.mode() == mode) {
                g.line(left + width - 17, center, left + width - 13, center + 3, 1.5f, g.accent());
                g.line(left + width - 13, center + 3, left + width - 7, center - 4, 1.5f, g.accent());
            }
        }

        g.controlGlass(x + COL_X, y + FIRST_SLIDER - 29, 304, SLIDERS.length * ROW_HEIGHT + 32);
        MEDIUM.draw(g, "Параметры частиц", x + TRACK_X, y + FIRST_SLIDER - 14, 14, 0xffeff5f5);
        for (int i = 0; i < SLIDERS.length; i++) {
            Slider slider = SLIDERS[i];
            float top = y + FIRST_SLIDER + i * ROW_HEIGHT;
            boolean active = focused == MODES.length + i;
            if (active || inside(mx, my, x + COL_X, top, 304, ROW_HEIGHT)) {
                g.round(x + COL_X + 3, top, 298, ROW_HEIGHT - 1, 7, g.accent(active ? 38 : 20));
            }
            REGULAR.draw(g, slider.label, x + TRACK_X, top + 8, 13, 0xffdce7ed);
            String value = slider.format(module.value(slider));
            MEDIUM.draw(g, value, x + TRACK_X + TRACK_WIDTH - MEDIUM.width(value, 13), top + 8, 13, g.accentLight(.28f));
            float length = TRACK_WIDTH * fills[i];
            g.round(x + TRACK_X, top + 21, TRACK_WIDTH, 3, 1.5f, g.surface(185));
            g.round(x + TRACK_X, top + 21, length, 3, 1.5f, g.accent());
            g.round(x + TRACK_X + length - 4, top + 18.5f, 8, 8, 4, g.accentLight(.65f));
        }
        color.draw(g, x, y);
        if (focused == COLOR_INDEX) g.round(x + COL_X + 2, y + COLOR_Y + 8, 2, 21, 1, g.accent());
    }

    private static void sprite(OrbitGraphics g, TextureSetup atlas, int tile, float x, float y, int size, int tint) {
        float u = tile % 5 / 5f, v = tile / 5 / 2f;
        g.element(RenderPipelines.GUI_TEXTURED, atlas, x, y, size, size,
                vertices -> g.quad(vertices, x, y, size, size, u, v, u + .2f, v + .5f, tint));
    }

    private static int left(Mode mode) { return COL_X + (mode == Mode.MIX ? 0 : mode.tile() % 2 * COL_STEP); }
    private static int top(Mode mode) { return 31 + (mode == Mode.MIX ? 0 : 1 + mode.tile() / 2) * TILE_STEP; }
    private static int width(Mode mode) { return mode == Mode.MIX ? 304 : COL_WIDTH; }
    private float fraction(Slider slider) { return (module.value(slider) - slider.min) / (float) (slider.max - slider.min); }

    @Override public boolean click(float x, float y, boolean select) {
        if (color.click(x, y, select)) {
            focused = COLOR_INDEX;
            return true;
        }
        release();
        for (Mode mode : MODES) {
            if (inside(x, y, left(mode), top(mode), width(mode), TILE_HEIGHT)) {
                focused = mode.ordinal();
                module.setMode(mode);
                return true;
            }
        }
        if (inside(x, y, COL_X, FIRST_SLIDER, 304, SLIDERS.length * ROW_HEIGHT)) {
            focused = MODES.length + (int) (y - FIRST_SLIDER) / ROW_HEIGHT;
            dragging = true;
            return drag(x, y);
        }
        return false;
    }

    @Override public boolean drag(float x, float y) {
        if (color.drag(x, y)) return true;
        if (!dragging) return false;
        Slider slider = SLIDERS[focused - MODES.length];
        float amount = Mth.clamp((x - TRACK_X) / TRACK_WIDTH, 0, 1);
        module.set(slider, slider.min + Math.round(amount * (slider.max - slider.min)));
        return true;
    }

    @Override public boolean release() {
        if (color.release()) return true;
        if (!dragging) return false;
        dragging = false;
        module.save();
        return true;
    }

    @Override public void blur() {
        release();
        focused = -1;
        color.close();
    }

    @Override public boolean keyPressed(KeyEvent event) {
        if (color.keyPressed(event)) return true;
        if (color.capturesInput()) return false;
        if (event.isCycleFocus() || event.isDown() || event.isUp()) {
            release();
            int step = event.isUp() || event.isCycleFocus() && event.hasShiftDown() ? -1 : 1;
            if (!event.isCycleFocus() && focused > 0 && focused < MODES.length - 2 && event.isDown()) step = 2;
            if (event.isUp() && focused >= 3 && focused < MODES.length) step = -2;
            focused = Math.floorMod((focused == -1 && step < 0 ? 0 : focused) + step, COLOR_INDEX + 1);
            return true;
        }
        if (focused < 0) focused = module.mode().ordinal();
        if (focused < MODES.length) {
            if (event.isLeft() || event.isRight()) {
                focused = Math.floorMod(focused + (event.isLeft() ? -1 : 1), MODES.length);
            } else if (!event.isConfirmation() && event.key() != InputConstants.KEY_SPACE) return false;
            module.setMode(MODES[focused]);
            return true;
        }
        if (focused == COLOR_INDEX) {
            if (event.key() == InputConstants.KEY_HOME) {
                module.setColor(-1);
                module.save();
            } else if (event.isConfirmation() || event.key() == InputConstants.KEY_SPACE) {
                color.click(296, COLOR_Y + 18, false);
            } else return false;
            return true;
        }
        Slider slider = SLIDERS[focused - MODES.length];
        int value = module.value(slider), step = event.hasShiftDown() ? 5 : 1;
        if (event.isLeft()) value -= step;
        else if (event.isRight()) value += step;
        else if (event.key() == InputConstants.KEY_HOME) value = slider.min;
        else if (event.key() == InputConstants.KEY_END) value = slider.max;
        else return false;
        module.set(slider, value);
        module.save();
        return true;
    }
}
