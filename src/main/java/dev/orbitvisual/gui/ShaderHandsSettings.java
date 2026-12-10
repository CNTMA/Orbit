package dev.orbitvisual.gui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.orbitvisual.module.ShaderHandsModule;
import dev.orbitvisual.module.ShaderHandsModule.Slider;
import net.minecraft.client.gui.Font;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.util.Mth;

import static dev.orbitvisual.gui.AtlasFont.MEDIUM;
import static dev.orbitvisual.gui.AtlasFont.REGULAR;
import static dev.orbitvisual.gui.ClickGui.inside;

final class ShaderHandsSettings implements ModuleSettings {
    private static final float LEFT = 13;
    private static final float WIDTH = 304;
    private static final float TRACK_X = LEFT + 12;
    private static final float TRACK_WIDTH = WIDTH - 24;
    private static final float ROW_HEIGHT = 27;
    private static final float FIRE_Y = 107;
    private static final float TRAIL_Y = 235;
    private static final float COLOR_Y = 337;

    private final ShaderHandsModule module;
    private final ColorSetting color;
    private final float[] positions = new float[Slider.values().length];
    private float flameAmount;
    private float trailAmount;
    private Slider focused;
    private boolean dragging;

    ShaderHandsSettings(ShaderHandsModule module, Font font) {
        this.module = module;
        color = new ColorSetting(font, "Цвет эффекта", COLOR_Y, module::color, module::renderedColor,
                module::setColor, module::save);
        for (Slider slider : Slider.values()) positions[slider.ordinal()] = fraction(slider);
        flameAmount = module.flame() ? 1 : 0;
        trailAmount = module.cameraTrail() ? 1 : 0;
    }

    @Override public ColorSetting color() { return color; }
    @Override public float height() { return COLOR_Y + 48; }

    @Override public void advance(float seconds) {
        for (Slider slider : Slider.values()) {
            int i = slider.ordinal();
            float target = fraction(slider);
            positions[i] = dragging && focused == slider ? target : Motion.approach(positions[i], target, seconds, 23);
        }
        flameAmount = Motion.approach(flameAmount, module.flame() ? 1 : 0, seconds, 19);
        trailAmount = Motion.approach(trailAmount, module.cameraTrail() ? 1 : 0, seconds, 19);
        color.advance(seconds);
    }

    @Override public void draw(OrbitGraphics g, float x, float y, float mx, float my) {
        g.controlGlass(x + LEFT, y + 10, WIDTH, 88);
        group(g, x, y + FIRE_Y, 119, "Пламя", flameAmount);
        group(g, x, y + TRAIL_Y, 93, "Шлейф камеры", trailAmount);
        for (Slider slider : Slider.values()) {
            float top = y + row(slider);
            float track = x + TRACK_X;
            String value = module.value(slider) + "%";
            REGULAR.draw(g, slider.label, track, top + 6, 13, 0xd7e9efee);
            MEDIUM.draw(g, value, track + TRACK_WIDTH - MEDIUM.width(value, 13), top + 6, 13, g.accentLight(0.2f));
            float fill = positions[slider.ordinal()] * TRACK_WIDTH;
            g.round(track, top + 17, TRACK_WIDTH, 3, 1.5f, g.surface(focused == slider ? 225 : 180));
            g.round(track, top + 17, fill, 3, 1.5f, g.accent());
            g.round(track + fill - 4, top + 14.5f, 8, 8, 4, g.accentLight(0.7f));
        }
        color.draw(g, x, y);
    }

    private void group(OrbitGraphics g, float x, float top, float height, String name, float amount) {
        g.controlGlass(x + LEFT, top, WIDTH, height);
        MEDIUM.draw(g, name, x + TRACK_X, top + 16, 14, 0xffeff5f5);
        g.toggle(x + LEFT + WIDTH - 45, top + 8, amount);
    }

    @Override public boolean click(float x, float y, boolean select) {
        if (color.click(x, y, select)) {
            focused = null;
            return true;
        }
        blur();
        if (inside(x, y, LEFT, FIRE_Y, WIDTH, 30)) {
            module.toggleFlame();
            return true;
        }
        if (inside(x, y, LEFT, TRAIL_Y, WIDTH, 30)) {
            module.toggleCameraTrail();
            return true;
        }
        for (Slider slider : Slider.values()) {
            if (!inside(x, y, LEFT, row(slider) - 2, WIDTH, ROW_HEIGHT)) continue;
            focused = slider;
            dragging = true;
            return drag(x, y);
        }
        return false;
    }

    @Override public boolean drag(float x, float y) {
        if (color.drag(x, y)) return true;
        if (!dragging || focused == null) return false;
        module.set(focused, Math.round(Mth.clamp((x - TRACK_X) / TRACK_WIDTH, 0, 1) * focused.max));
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
        color.close();
        focused = null;
    }

    @Override public boolean keyPressed(KeyEvent event) {
        if (color.keyPressed(event)) return true;
        if (focused == null) return false;
        int value = module.value(focused);
        if (event.isLeft()) value--;
        else if (event.isRight()) value++;
        else if (event.key() == InputConstants.KEY_HOME) value = 0;
        else if (event.key() == InputConstants.KEY_END) value = focused.max;
        else return false;
        module.set(focused, value);
        module.save();
        return true;
    }

    private float fraction(Slider slider) {
        return module.value(slider) / (float) slider.max;
    }

    private static float row(Slider slider) {
        int i = slider.ordinal();
        if (i < Slider.HEIGHT.ordinal()) return 16 + i * ROW_HEIGHT;
        if (i < Slider.TRAIL.ordinal()) return FIRE_Y + 34 + (i - Slider.HEIGHT.ordinal()) * ROW_HEIGHT;
        return TRAIL_Y + 34 + (i - Slider.TRAIL.ordinal()) * ROW_HEIGHT;
    }
}
