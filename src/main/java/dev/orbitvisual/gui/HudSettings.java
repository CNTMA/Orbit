package dev.orbitvisual.gui;

import dev.orbitvisual.module.HudModule;
import dev.orbitvisual.module.HudModule.Widget;
import net.minecraft.client.gui.Font;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.util.ARGB;

import static dev.orbitvisual.gui.AtlasFont.MEDIUM;
import static dev.orbitvisual.gui.AtlasFont.REGULAR;
import static dev.orbitvisual.gui.ClickGui.inside;

final class HudSettings implements ModuleSettings {
    private static final float COLOR_Y = 14 + Widget.values().length * 37;
    private final HudModule hud;
    private final ColorSetting color;
    private final float[] switches = new float[Widget.values().length];

    HudSettings(HudModule hud, Font font) {
        this.hud = hud;
        color = new ColorSetting(font, "Цвет акцента", COLOR_Y, hud::accent, hud::renderedAccent, hud::setAccent, hud::save);
        for (Widget widget : Widget.values()) switches[widget.ordinal()] = hud.shows(widget) ? 1 : 0;
    }

    @Override public float height() { return COLOR_Y + 114; }
    @Override public ColorSetting color() { return color; }

    @Override public void advance(float seconds) {
        for (Widget widget : Widget.values()) {
            int i = widget.ordinal();
            switches[i] = Motion.approach(switches[i], hud.shows(widget) ? 1 : 0, seconds, 19);
        }
        color.advance(seconds);
    }

    @Override public void draw(OrbitGraphics g, float x, float y, float mx, float my) {
        for (Widget widget : Widget.values()) {
            float row = y + row(widget);
            float amount = switches[widget.ordinal()];
            g.controlGlass(x + 13, row, 304, 31);
            MEDIUM.draw(g, widget.label, x + 24, row + 15, 14, ARGB.srgbLerp(amount, 0xc3e6eeef, 0xffeef7fc));
            g.toggle(x + 277, row + 7, amount);
        }
        color.draw(g, x, y);
        g.controlGlass(x + 13, y + COLOR_Y + 47, 304, 32);
        MEDIUM.centered(g, "Сбросить позиции", x + 165, y + COLOR_Y + 63, 14, g.accentLight(0.45f));
        REGULAR.centered(g, "Для настройки откройте HUD Studio в чате", x + 165, y + COLOR_Y + 95, 12, 0xc0e2edf2);
    }

    @Override public boolean click(float x, float y, boolean select) {
        if (color.click(x, y, select)) return true;
        for (Widget widget : Widget.values()) {
            if (inside(x, y, 13, row(widget), 304, 31)) {
                hud.toggle(widget);
                return true;
            }
        }
        if (inside(x, y, 13, COLOR_Y + 47, 304, 32)) {
            hud.resetLayout();
            return true;
        }
        return false;
    }

    private static float row(Widget widget) { return 9 + widget.ordinal() * 37; }

    @Override public boolean drag(float x, float y) { return color.drag(x, y); }
    @Override public boolean release() { return color.release(); }
    @Override public void blur() { color.close(); }
    @Override public boolean keyPressed(KeyEvent event) { return color.keyPressed(event); }
}
