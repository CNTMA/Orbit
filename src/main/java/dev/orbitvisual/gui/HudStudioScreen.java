package dev.orbitvisual.gui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.orbitvisual.OrbitVisual;
import dev.orbitvisual.module.HudModule;
import dev.orbitvisual.module.HudModule.Widget;
import dev.orbitvisual.module.ThemeModule;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.util.ARGB;

import static dev.orbitvisual.gui.AtlasFont.MEDIUM;
import static dev.orbitvisual.gui.AtlasFont.REGULAR;
import static dev.orbitvisual.gui.ClickGui.inside;

public final class HudStudioScreen extends Screen {
    private static final float WIDTH = 264, HEIGHT = 414, TRACK_START = 27, TRACK_END = 237;
    private static final int TEXT = 0xfff0f7fa, MUTED = 0xffb6c6d0, TILE = 0x68101822;
    private static final Widget[] WIDGETS = Widget.values();
    private static final Control[] FULL_ORDER = Control.values();
    private static final Control[] FOLDED_ORDER = {Control.DOCK, Control.FOLD};
    private static final Control[] SLIDERS = {Control.X, Control.Y, Control.SCALE, Control.STEP};
    private final Screen parent;
    private final HudModule hud = OrbitVisual.hud();
    private Widget selected = Widget.WATERMARK;
    private Control focus, dragging;
    private boolean leftDock, folded, menuOpen, keyboardFocus;
    private int menuIndex;
    private long lastFrame;
    private float entrance, dock, body = 1, menu, detail = 1;
    private final float[] fills = new float[Control.values().length], hover = new float[Control.values().length];

    public HudStudioScreen(Screen parent) {
        super(Component.literal("HUD Studio"));
        this.parent = parent;
    }

    public Widget selected() { return selected; }

    public void select(Widget widget) {
        if (selected != widget) detail = 0;
        selected = widget;
        focus = null;
        menuOpen = false;
        menuIndex = widget.ordinal();
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {}

    @Override public void onClose() {
        if (minecraft.gui.screen() == this) minecraft.gui.setScreen(parent);
    }

    @Override public void removed() {
        HudOverlay.leaveStudio();
        hud.save();
        super.removed();
    }

    @Override public Component getNarrationMessage() {
        if (hud == null || selected == null) return getTitle();
        String context = menuOpen ? WIDGETS[menuIndex].label : selected.label;
        if (focus != null && !menuOpen) {
            context += ", " + focus.label;
            if (focus.numeric()) context += ", " + format(focus, value(focus));
            if (focus == Control.GRID || focus == Control.SNAP)
                context += checked(focus) ? ", включено" : ", выключено";
        }
        return Component.literal("HUD Studio. " + context);
    }

    private Layout layout() {
        float s = Math.min(Math.max(0.5f, height / 810f), Math.min((height - 8f) / HEIGHT, width / (WIDTH * 2.15f)));
        s = Math.max(0.01f, s);
        float left = Mth.lerp(dock, width - (WIDTH + 14) * s, 14 * s);
        left += (1 - entrance) * 34 * s * (1 - 2 * dock);
        return new Layout(left, (height - HEIGHT * s) / 2, s);
    }

    @Override public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        long now = System.nanoTime();
        boolean first = lastFrame == 0;
        float dt = first ? 1 / 60f : Math.clamp((now - lastFrame) * 1.0e-9f, 0, .075f);
        lastFrame = now;
        entrance = Motion.approach(entrance, 1, dt, 15);
        dock = Motion.approach(dock, leftDock ? 1 : 0, dt, 16);
        body = Motion.approach(body, folded ? 0 : 1, dt, 19);
        menu = Motion.approach(menu, menuOpen ? 1 : 0, dt, 22);
        detail = Motion.approach(detail, 1, dt, 15);
        for (Control c : Control.values()) {
            float wanted = c.numeric() ? (value(c) - c.min) / (float)(c.max - c.min)
                    : c == Control.GRID || c == Control.SNAP ? (checked(c) ? 1 : 0) : 0;
            int i = c.ordinal();
            fills[i] = first || dragging == c ? wanted : Motion.approach(fills[i], wanted, dt, 22);
        }
        Layout layout = layout();
        float x = layout.localX(mouseX), y = layout.localY(mouseY);
        for (Control c : Control.values()) {
            boolean over = c == Control.DOCK || c == Control.FOLD
                    ? inside(x, y, c == Control.DOCK ? 199 : 228, 8, 26, 27)
                    : !folded && (!menuOpen || c == Control.PICK) && inside(x, y, 14, c.y - (c.numeric() ? 28 : 15), 236, c.numeric() ? 38 : 30);
            hover[c.ordinal()] = Motion.approach(hover[c.ordinal()], over || keyboardFocus && focus == c ? 1 : 0, dt, 17);
        }
        var window = minecraft.getWindow();
        var theme = ThemeModule.active();
        var g = new OrbitGraphics(graphics, layout.left, layout.top, layout.scale, entrance,
                GlassBackdrop.prepare(window.getWidth(), window.getHeight()), theme.accent, theme.glass);
        float h = Mth.lerp(body, 44, HEIGHT);
        g.panelGlass(WIDTH, h);
        g.roundHorizontalGradient(5, 5, WIDTH - 10, 34, 9, g.accent(67), g.surface(36));
        g.roundHorizontalGradient(13, 9, 27, 26, 8, g.accent(104), g.surface(156));
        g.icon(0, 17, 12, 19, g.accentLight(0.19f));
        MEDIUM.draw(g, "HUD Studio", 49, 22, 21, TEXT);
        headerButton(g, Control.DOCK, 199);
        headerButton(g, Control.FOLD, 228);
        if (inside(x, y, 199, 8, 26, 27))
            graphics.setTooltipForNextFrame(Component.literal(leftDock ? "Перенести вправо" : "Перенести влево"), mouseX, mouseY);
        if (inside(x, y, 228, 8, 26, 27))
            graphics.setTooltipForNextFrame(Component.literal(folded ? "Развернуть панель" : "Свернуть панель"), mouseX, mouseY);
        if (body <= .005f) return;
        OrbitGraphics panel = g;
        g = g.clipped(0, 44, WIDTH, h - 44, body);
        REGULAR.draw(g, "Виджет", 16, 51, 12, MUTED);
        g.controlGlass(14, 60, WIDTH - 28, 34);
        g.roundHorizontalGradient(14, 60, WIDTH - 28, 34, 8, g.accent(38 + (int)(38 * hover[Control.PICK.ordinal()])), g.accent(6));
        g.round(26, 74, 6, 6, 3, g.accent());
        float labelSize = Math.min(16f, 16f * 181f / MEDIUM.width(selected.label, 16));
        MEDIUM.draw(g, selected.label, 39, 77, labelSize, TEXT);
        g.chevron(233, 77, menu, MUTED);
        var bodyGraphics = g;
        g = g.transform(0, 0, (1 - detail) * 9, 0, 1, .45f + detail * .55f);
        g.controlGlass(14, 105, WIDTH - 28, 138);
        drawSlider(g, Control.X, x, y);
        drawSlider(g, Control.Y, x, y);
        drawSlider(g, Control.SCALE, x, y);
        g = bodyGraphics;
        g.controlGlass(14, 251, WIDTH - 28, 110);
        drawToggle(g, Control.GRID);
        drawToggle(g, Control.SNAP);
        drawSlider(g, Control.STEP, x, y);
        float active = hover[Control.DONE.ordinal()];
        g.roundHorizontalGradient(14, 369, 236, 31, 8, g.accentLight(.34f + active * .25f), g.accent(210 + (int)(45 * active)));
        MEDIUM.centered(g, "Готово", 132, 384, 15, 0xff112728);
        if (menu > .004f) drawMenu(panel.clipped(14, 96, WIDTH - 28, Math.min(Math.max(0, h - 96), (WIDGETS.length * 26 + 4) * menu), menu), x, y);
    }

    private void headerButton(OrbitGraphics g, Control control, int x) {
        g.round(x, 9, 25, 26, 7, ARGB.srgbLerp(hover[control.ordinal()], TILE, g.accent(115)));
        if (control == Control.FOLD) {
            g.line(x + 7, 22, x + 17, 22, 1.7f, TEXT);
            if (body < .98f) g.line(x + 12, 22 - 5 * (1 - body), x + 12, 22 + 5 * (1 - body), 1.7f, TEXT);
        } else {
            float tip = leftDock ? x + 17 : x + 7, tail = leftDock ? x + 7 : x + 17;
            float back = leftDock ? tip - 4 : tip + 4;
            g.line(tail, 22, tip, 22, 1.6f, TEXT);
            g.line(tip, 22, back, 18, 1.6f, TEXT);
            g.line(tip, 22, back, 26, 1.6f, TEXT);
        }
    }

    private void drawSlider(OrbitGraphics g, Control control, float mx, float my) {
        float y = control.y;
        boolean active = !menuOpen && (focus == control || inside(mx, my, 17, y - 28, 230, 36));
        REGULAR.draw(g, control.label, TRACK_START, y - 16, 14, active ? TEXT : MUTED);
        int value = value(control);
        float intensity = hover[control.ordinal()];
        g.round(173, y - 26, 53, 20, 6, g.accent(27 + (int)(34 * intensity)));
        MEDIUM.centered(g, format(control, value), 200, y - 16, 13, g.accentLight(0.55f));
        arrow(g, 160, y - 16, -1, active && inside(mx, my, 149, y - 27, 23, 21));
        arrow(g, 238, y - 16, 1, active && inside(mx, my, 226, y - 27, 23, 21));
        float t = fills[control.ordinal()];
        float handle = Mth.lerp(t, TRACK_START, TRACK_END);
        g.round(TRACK_START, y - 1.6f, TRACK_END - TRACK_START, 3.2f, 1.6f, 0x60758390);
        if (handle > TRACK_START) g.roundHorizontalGradient(TRACK_START, y - 1.6f, handle - TRACK_START, 3.2f, 1.6f, g.accent(165), g.accentLight(.45f));
        float radius = 4 + 3 * intensity;
        g.round(handle - radius, y - radius, radius * 2, radius * 2, radius, g.accent((int)(76 * intensity)));
        g.round(handle - 3.7f, y - 3.7f, 7.4f, 7.4f, 3.7f, g.accentLight(0.65f));
    }

    private void arrow(OrbitGraphics g, float x, float y, int dir, boolean hover) {
        if (hover) g.round(x - 9, y - 8, 18, 16, 5, g.accent(64));
        g.line(x - dir * 1.4f, y - 3, x + dir * 1.6f, y, 1.4f, MUTED);
        g.line(x + dir * 1.6f, y, x - dir * 1.4f, y + 3, 1.4f, MUTED);
    }

    private boolean checked(Control control) {
        return control == Control.GRID ? hud.gridVisible() : hud.snapToGrid();
    }

    private void drawToggle(OrbitGraphics g, Control control) {
        float y = control.y;
        g.round(18, y - 13, 228, 26, 6, g.accent((int)(38 * hover[control.ordinal()])));
        REGULAR.draw(g, control.label, TRACK_START, y, 14, TEXT);
        g.toggle(207, y - 8, fills[control.ordinal()]);
    }

    private void drawMenu(OrbitGraphics g, float x, float y) {
        g.controlGlass(14, 96, WIDTH - 28, WIDGETS.length * 26 + 4);
        g.round(14, 96, WIDTH - 28, WIDGETS.length * 26 + 4, 8, 0xb516202c);
        for (Widget widget : WIDGETS) {
            int i = widget.ordinal(), top = 97 + i * 26;
            boolean hover = inside(x, y, 16, top, WIDTH - 32, 26);
            if (hover || keyboardFocus && i == menuIndex || widget == selected) {
                g.round(17, top + 1, WIDTH - 34, 24, 5, g.accent(widget == selected ? 65 : 35));
            }
            REGULAR.draw(g, widget.label, 27, top + 13, 14, TEXT);
            if (widget == selected) g.round(230, top + 10, 6, 6, 3, g.accent());
        }
    }

    private int value(Control control) {
        return switch (control) {
            case X -> Math.round(HudOverlay.studioPosition(selected).x() * 1000);
            case Y -> Math.round(HudOverlay.studioPosition(selected).y() * 1000);
            case SCALE -> Math.round(hud.scale(selected) * 100);
            case STEP -> hud.gridStep();
            default -> throw new IllegalArgumentException(control.name());
        };
    }

    private static String format(Control control, int value) {
        if (control == Control.STEP) return value + " px";
        if (control == Control.SCALE) return value + "%";
        return value / 10 + (value % 10 == 0 ? "" : "," + value % 10) + "%";
    }

    private void setValue(Control control, int next) {
        int value = Mth.clamp(next, control.min, control.max);
        switch (control) {
            case X -> hud.move(selected, value / 1000f, HudOverlay.studioPosition(selected).y());
            case Y -> hud.move(selected, HudOverlay.studioPosition(selected).x(), value / 1000f);
            case SCALE -> hud.setScale(selected, value / 100f);
            case STEP -> hud.setGridStep(value);
        }
    }

    private void point(Control control, float x) {
        float t = Mth.clamp((x - TRACK_START) / (TRACK_END - TRACK_START), 0, 1);
        setValue(control, Math.round(Mth.lerp(t, control.min, (float) control.max)));
    }

    private void activate(Control control) {
        focus = control;
        switch (control) {
            case PICK -> { menuOpen = !menuOpen; menuIndex = selected.ordinal(); }
            case GRID -> hud.toggleGridVisible();
            case SNAP -> hud.toggleSnapToGrid();
            case DOCK -> { leftDock = !leftDock; menuOpen = false; }
            case FOLD -> { folded = !folded; menuOpen = false; }
            case DONE -> onClose();
        }
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) return false;
        keyboardFocus = false;
        var layout = layout();
        float x = layout.localX(event.x()), y = layout.localY(event.y());
        if (!inside(x, y, 0, 0, WIDTH, Mth.lerp(body, 44, HEIGHT))) {
            menuOpen = false;
            focus = null;
            return HudOverlay.press(event);
        }
        if (inside(x, y, 199, 6, 28, 32)) activate(Control.DOCK);
        else if (inside(x, y, 228, 6, 28, 32) || folded && y < 44) activate(Control.FOLD);
        else if (!folded && inside(x, y, 14, 60, 236, 34)) activate(Control.PICK);
        else if (menuOpen) {
            int i = Mth.floor((y - 97) / 26);
            if (inside(x, y, 14, 96, WIDTH - 28, (WIDGETS.length * 26 + 4) * menu)
                    && i >= 0 && i < WIDGETS.length) select(WIDGETS[i]);
            menuOpen = false;
        } else if (!folded) {
            if (inside(x, y, 14, 369, 236, 31)) activate(Control.DONE);
            else if (inside(x, y, 18, 256, 228, 28)) activate(Control.GRID);
            else if (inside(x, y, 18, 287, 228, 28)) activate(Control.SNAP);
            else for (Control control : SLIDERS) {
                if (!inside(x, y, 16, control.y - 28, 232, 38)) continue;
                focus = control;
                if (y >= control.y - 6) {
                    dragging = control;
                    point(control, x);
                } else if (x >= 149 && x < 172 || x >= 226) {
                    int amount = event.hasShiftDown() ? 10 : 1;
                    setValue(control, value(control) + (x < 172 ? -amount : amount));
                }
                break;
            }
        }
        return true;
    }

    @Override public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        if (dragging != null && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            point(dragging, layout().localX(event.x()));
            return true;
        }
        return HudOverlay.drag(event);
    }

    @Override public boolean mouseReleased(MouseButtonEvent event) {
        if (dragging != null && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            dragging = null;
            hud.save();
            return true;
        }
        return HudOverlay.release(event);
    }

    @Override public boolean keyPressed(KeyEvent event) {
        if (event.isEscape()) {
            onClose();
            return true;
        }
        int key = event.key();
        keyboardFocus = true;
        if (key == InputConstants.KEY_TAB) {
            menuOpen = false;
            Control[] order = folded ? FOLDED_ORDER : FULL_ORDER;
            int i = event.hasShiftDown() ? 0 : -1;
            for (int j = 0; j < order.length; j++) if (order[j] == focus) i = j;
            focus = order[Math.floorMod(i + (event.hasShiftDown() ? -1 : 1), order.length)];
            return true;
        }
        boolean confirm = event.isConfirmation() || key == InputConstants.KEY_SPACE;
        boolean decrease = key == InputConstants.KEY_LEFT || key == InputConstants.KEY_UP;
        boolean increase = key == InputConstants.KEY_RIGHT || key == InputConstants.KEY_DOWN;
        if (menuOpen) {
            if (confirm) { select(WIDGETS[menuIndex]); focus = Control.PICK; }
            else if (decrease || increase) menuIndex = Math.floorMod(menuIndex + (decrease ? -1 : 1), WIDGETS.length);
            else if (key == InputConstants.KEY_HOME) menuIndex = 0;
            else if (key == InputConstants.KEY_END) menuIndex = WIDGETS.length - 1;
            return true;
        }
        if (focus != null && !focus.numeric() && confirm) {
            activate(focus);
            return true;
        }
        if (focus != null && focus.numeric()) {
            if (key == InputConstants.KEY_HOME || key == InputConstants.KEY_END) {
                setValue(focus, key == InputConstants.KEY_HOME ? focus.min : focus.max);
                return true;
            }
            if (decrease || increase) {
                setValue(focus, value(focus) + (decrease ? -1 : 1) * (event.hasShiftDown() ? 10 : 1));
                return true;
            }
        } else if (focus == null && (decrease || increase)) {
            Control axis = key == InputConstants.KEY_LEFT || key == InputConstants.KEY_RIGHT ? Control.X : Control.Y;
            setValue(axis, value(axis) + (decrease ? -1 : 1) * (event.hasShiftDown() ? 10 : 1));
            return true;
        }
        return super.keyPressed(event);
    }

    private enum Control {
        PICK("Виджет", 77), X("Позиция X", 142, 0, 1000), Y("Позиция Y", 185, 0, 1000),
        SCALE("Размер", 228, 50, 200), GRID("Показывать сетку", 270), SNAP("Привязка к сетке", 301),
        STEP("Шаг сетки", 351, 4, 64), DONE("Готово", 384), DOCK("Сменить сторону панели", 22), FOLD("Свернуть или развернуть", 22);
        final String label;
        final int y, min, max;
        Control(String label, int y) { this(label, y, 0, 0); }
        Control(String label, int y, int min, int max) {
            this.label = label; this.y = y; this.min = min; this.max = max;
        }
        boolean numeric() { return max > min; }
    }

    private record Layout(float left, float top, float scale) {
        float localX(double raw) { return (float) ((raw - left) / scale); }
        float localY(double raw) { return (float) ((raw - top) / scale); }
    }
}
