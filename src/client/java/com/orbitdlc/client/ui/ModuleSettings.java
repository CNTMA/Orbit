package com.orbitdlc.client.ui;


import brokke.cc.util.animation.Animation;
import brokke.cc.util.animation.Easing;
import brokke.cc.util.render.display.rounded.RoundedRectRenderState;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public abstract class ModuleSettings extends Screen {
    private final Screen parent;
    private java.util.function.Consumer<Button> host;
    private int left;
    private int top;
    private int panelWidth;
    private boolean showSummary;

    protected ModuleSettings(String title, Screen parent) {
        super(Component.literal(title));
        this.parent = parent;
    }

    final void embed(int x, int y, int width, java.util.function.Consumer<Button> host) {
        this.left = x;
        this.top = y;
        this.panelWidth = width;
        this.host = host;
        this.showSummary = !summary().isEmpty();
        init();
    }

    protected final int contentX() { return left + 6; }
    protected final int contentY() { return top + (showSummary ? 13 : 0); }
    protected final int contentWidth() { return panelWidth - 12; }

    protected final void settingWidget(Button button) { host.accept(button); }

    protected final void bind(String label, int row, net.minecraft.client.KeyMapping mapping) {
        chip(label + " · " + mapping.getTranslatedKeyMessage().getString(), row, button -> {
            ((ClickGui) parent).captureBind(mapping);
            button.setMessage(Component.literal("Press key or mouse button"));
        });
    }
    protected final void chip(String text, int row, Button.OnPress action) {
        int x = contentX();
        int y = contentY() + row * 24;
        settingWidget(new SettingRow(text, x, y, contentWidth(), 20, action, () -> false, false));
    }

    protected final void choices(java.util.List<String> labels,
                                 java.util.function.IntPredicate selected,
                                 java.util.function.IntConsumer toggle) {
        choicesAt(labels, selected, toggle, 0);
    }

    protected final int choicesAt(java.util.List<String> labels,
                                   java.util.function.IntPredicate selected,
                                   java.util.function.IntConsumer toggle, int offset) {
        int left = contentX();
        int x = left;
        int y = contentY() + offset;
        for (int index = 0; index < labels.size(); index++) {
            int choice = index;
            Component label = Component.literal(labels.get(index)).setStyle(OrbitButton.CLICK_GUI_TYPE);
            int chipWidth = Math.min(contentWidth(), font.width(label) + 14);
            if (x + chipWidth > left + contentWidth()) {
                y += 19;
                x = left;
            }
            settingWidget(new SettingRow(labels.get(index), x, y, chipWidth, 16, button -> toggle.accept(choice),
                    () -> selected.test(choice), true));
            x += chipWidth + 4;
        }
        return y - contentY() + 19;
    }

    protected final void slider(String label, String unit, int offset, int min, int max,
                                java.util.function.IntSupplier read, java.util.function.IntConsumer write) {
        slider(label, offset, min, max, read, write, value -> value + unit);
    }

    protected final void slider(String label, int offset, int min, int max,
                                java.util.function.IntSupplier read, java.util.function.IntConsumer write,
                                java.util.function.IntFunction<String> format) {
        settingWidget(new OrbitButton(Component.literal(label), contentX(), contentY() + offset,
                contentWidth(), 22, button -> {}) {
            private final Animation thumb = new Animation(fraction());
            private final Animation highlight = new Animation();

            private float fraction() {
                return Math.clamp((float) (read.getAsInt() - min) / Math.max(1, max - min), 0f, 1f);
            }

            private void move(double x) {
                double fraction = Math.clamp((x - getX() - sliderStart()) / (double) sliderWidth(), 0, 1);
                write.accept(min + (int) Math.round(fraction * (max - min)));
                thumb.set(fraction());
            }

            private int sliderStart() { return getWidth() * 45 / 100; }

            private int sliderWidth() { return Math.max(1, getWidth() * 35 / 100); }

            @Override public void onClick(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
                move(event.x());
            }

            @Override protected void onDrag(net.minecraft.client.input.MouseButtonEvent event, double dx, double dy) {
                move(event.x());
            }

            @Override public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
                int direction = switch (event.key()) {
                    case com.mojang.blaze3d.platform.InputConstants.KEY_LEFT -> -1;
                    case com.mojang.blaze3d.platform.InputConstants.KEY_RIGHT -> 1;
                    default -> 0;
                };
                if (direction == 0) return false;
                write.accept(Math.clamp(read.getAsInt() + direction, min, max));
                return true;
            }

            @Override protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
                int x = getX(), y = getY(), w = getWidth();
                if (w <= 14) return;
                int value = read.getAsInt();
                var amount = fitted(format.apply(value), w - sliderStart() - sliderWidth() - 6);
                int textWidth = font.width(amount);
                graphics.text(font, fitted(label, sliderStart() - 10), x + 3, y + 7, OrbitTheme.foreground(), false);
                graphics.text(font, amount, x + w - textWidth - 3, y + 7, OrbitTheme.foreground(), false);
                int track = sliderWidth();
                int start = x + sliderStart();
                thumb.animate(fraction(), delta, 12f, Easing.CUBIC_OUT);
                highlight.animate(isHoveredOrFocused() ? 1f : 0f, delta, 12f, Easing.CUBIC_OUT);
                int fill = Math.round(track * thumb.value());
                RoundedRectRenderState.submit(graphics, start, y + 10, track, 2, 1, 0xFF323232);
                if (fill > 0) RoundedRectRenderState.submit(graphics, start, y + 10, fill, 2, 1, OrbitTheme.accent());
                int radius = 2 + Math.round(highlight.value());
                RoundedRectRenderState.submit(graphics, start + fill - radius, y + 11 - radius,
                        radius * 2, radius * 2, radius, OrbitTheme.foreground());
            }
        });
    }

    protected final void toggleAt(String label, int offset, java.util.function.BooleanSupplier enabled, Runnable toggle) {
        settingWidget(new SettingRow(label, contentX(), contentY() + offset, contentWidth(), 20,
                button -> toggle.run(), enabled, false) {
            @Override protected boolean switchRow() { return true; }
        });
    }

    private class SettingRow extends OrbitButton {
        private final boolean choice;
        private final java.util.function.BooleanSupplier selected;
        private final Animation hover = new Animation();
        private final Animation state;

        SettingRow(String label, int x, int y, int w, int h, OnPress action,
                   java.util.function.BooleanSupplier selected, boolean choice) {
            super(Component.literal(label), x, y, w, h, action);
            this.selected = selected;
            this.choice = choice;
            this.state = new Animation(selected.getAsBoolean() ? 1f : 0f);
        }

        protected boolean switchRow() { return false; }

        @Override
        protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
            hover.animate(isHoveredOrFocused() ? 1f : 0f, delta, 9f);
            state.animate(selected.getAsBoolean() ? 1f : 0f, delta, 8f);
            int x = getX(), y = getY(), w = getWidth(), h = getHeight();
            int fill = blend(choice ? 0xFF1A1A1A : 0xFF151515, 0xFF323038,
                    Math.max(hover.value() * 0.7f, choice ? state.value() : 0f));
            RoundedRectRenderState.submit(graphics, x, y, w, h, 5, fill);
            String value = getMessage().getString();
            int separator = choice || switchRow() ? -1 : value.indexOf(" · ");
            int textY = y + (h - 9) / 2;
            int room = w - 12;
            if (switchRow()) {
                int trackX = x + w - 23;
                RoundedRectRenderState.submit(graphics, trackX, y + 6, 17, 8, 4,
                        blend(0xFF443B4D, OrbitTheme.accent(), state.value()));
                RoundedRectRenderState.submit(graphics, trackX + 1 + Math.round(9 * state.value()),
                        y + 7, 6, 6, 3, 0xFFFDF7FF);
                room -= 21;
            } else if (separator >= 0) {
                var right = fitted(value.substring(separator + 3), Math.max(0, w / 2 - 5));
                int width = font.width(right);
                graphics.text(font, right, x + w - width - 6, textY, OrbitTheme.accent(), false);
                room -= width + 5;
                value = value.substring(0, separator);
            }
            var label = fitted(value, room);
            graphics.text(font, label, choice ? x + (w - font.width(label)) / 2 : x + 6,
                    textY, OrbitTheme.foreground(), false);
        }
    }

    private Component fitted(String label, int width) {
        var text = Component.literal(label).setStyle(OrbitButton.CLICK_GUI_TYPE);
        return Component.literal(font.substrByWidth(text, Math.max(0, width)).getString()).setStyle(OrbitButton.CLICK_GUI_TYPE);
    }

    protected String summary() {
        return "";
    }
    protected void drawSummary(GuiGraphicsExtractor graphics, int scrollOffset) {
        if (showSummary) graphics.text(font, fitted(summary(), contentWidth()), contentX() + 2,
                top + 2 - scrollOffset, 0xFF909090, false);
    }

    @Override
    public void onClose() { minecraft.gui.setScreen(parent); }

    @Override
    public boolean isPauseScreen() { return false; }
}
