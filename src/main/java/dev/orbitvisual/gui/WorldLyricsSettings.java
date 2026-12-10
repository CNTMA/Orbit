package dev.orbitvisual.gui;

import dev.orbitvisual.module.WorldLyricsModule;
import net.minecraft.client.input.KeyEvent;
import static dev.orbitvisual.gui.AtlasFont.MEDIUM;
import static dev.orbitvisual.gui.AtlasFont.REGULAR;

final class WorldLyricsSettings implements ModuleSettings {
    private static final int HEADER = 64;
    private final WorldLyricsModule module;
    private final SliderSettings sliders;
    WorldLyricsSettings(WorldLyricsModule module) {
        this.module = module;
        sliders = new SliderSettings(module);
    }
    public float height() { return HEADER + sliders.height(); }
    public void advance(float seconds) { sliders.advance(seconds); }
    public void draw(OrbitGraphics g, float x, float y, float mx, float my) {
        g.controlGlass(x + 13, y + 9, 94, 29);
        g.controlGlass(x + 112, y + 9, 94, 29);
        g.controlGlass(x + 211, y + 9, 106, 29);
        MEDIUM.centered(g, module.lines() ? "По строкам" : "По словам", x + 60, y + 23, 13, g.accentLight(.65f));
        MEDIUM.centered(g, module.themeColor() ? "Цвет темы" : "Белый текст", x + 159, y + 23, 13, 0xfff0f3f5);
        MEDIUM.centered(g, module.dotifyOnly() ? "Плеер: Dotify" : "Плеер: Авто", x + 264, y + 23, 13, 0xfff0f3f5);
        REGULAR.draw(g, module.status(), x + 23, y + 52, 12, 0xffbbcad0);
        sliders.draw(g, x, y + HEADER, mx, my);
    }
    public boolean click(float x, float y, boolean select) {
        if (ClickGui.inside(x, y, 13, 9, 94, 29)) { module.toggleLines(); return true; }
        if (ClickGui.inside(x, y, 112, 9, 94, 29)) { module.toggleColor(); return true; }
        if (ClickGui.inside(x, y, 211, 9, 106, 29)) { module.togglePlayer(); return true; }
        return sliders.click(x, y - HEADER, select);
    }
    public boolean drag(float x, float y) { return sliders.drag(x, y - HEADER); }
    public boolean release() { return sliders.release(); }
    public boolean keyPressed(KeyEvent event) { return sliders.keyPressed(event); }
    public void blur() { sliders.blur(); }
}
