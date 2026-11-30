package com.orbitdlc.client.ui;

import brokke.cc.util.animation.Animation;
import brokke.cc.util.animation.Easing;
import brokke.cc.util.render.display.rounded.RoundedRectRenderState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;

public class OrbitButton extends Button {
    public static final Style TYPE = Style.EMPTY.withFont(new net.minecraft.network.chat.FontDescription.Resource(com.orbitdlc.OrbitDLC.id("onest_regular")));
    public static final Style HEADING = Style.EMPTY.withFont(new net.minecraft.network.chat.FontDescription.Resource(com.orbitdlc.OrbitDLC.id("sf_medium")));
    public static final Style CLICK_GUI_TYPE = Style.EMPTY.withFont(new net.minecraft.network.chat.FontDescription.Resource(com.orbitdlc.OrbitDLC.id("click_gui")));

    private final java.util.function.BooleanSupplier selected;
    private final Animation hover = new Animation();
    private final Animation selection = new Animation();
    private final Animation press = new Animation();

    public OrbitButton(Component text, int x, int y, int width, int height, OnPress action) {
        this(text, x, y, width, height, action, () -> false);
    }

    public OrbitButton(Component text, int x, int y, int width, int height, OnPress action,
                java.util.function.BooleanSupplier selected) {
        super(x, y, width, height, text, action, DEFAULT_NARRATION);
        this.selected = selected;
        selection.set(selected.getAsBoolean() ? 1f : 0f);
    }

    @Override
    public void playDownSound(net.minecraft.client.sounds.SoundManager sounds) {}

    @Override
    public void onClick(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
        press.set(1f);
        super.onClick(event, doubleClick);
    }

    @Override
    protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        hover.animate(active && isHoveredOrFocused() ? 1f : 0f, delta, 12f);
        selection.animate(selected.getAsBoolean() ? 1f : 0f, delta, 9f);
        int base = blend(0x40251C25, OrbitTheme.tint(0x88), selection.value());
        int surface = active ? blend(base, OrbitTheme.accent(), 0.35f * hover.value()) : 0x58282027;
        boolean clickGui = Minecraft.getInstance().gui.screen() instanceof ClickGui;
        if (clickGui) {
            press.animate(0f, delta, 10f, Easing.CUBIC_OUT);
            int radius = Math.min(7, getHeight() / 2);
            float emphasis = active ? 0.19f + Math.max(hover.value(), selection.value()) * 0.26f : 0.08f;
            RoundedRectRenderState.submit(graphics, getX(), getY(), getWidth(), getHeight(), radius,
                    blend(blend(0xFF181818, 0xFF36343D, emphasis), OrbitTheme.accent(), 0.20f * press.value()));
        } else {
            background(graphics, surface);
        }
        graphics.centeredText(Minecraft.getInstance().font, Component.literal(getMessage().getString()).setStyle(clickGui ? CLICK_GUI_TYPE : TYPE),
                getX() + getWidth() / 2, getY() + (getHeight() - 9) / 2, active ? 0xFFF4EDFF : 0xFF9B95AB);
    }
    protected void background(GuiGraphicsExtractor graphics, int color) {
        GlassBackdrop.submit(graphics, getX(), getY(), getWidth(), getHeight(), 6);
        RoundedRectRenderState.submit(graphics, getX(), getY(), getWidth(), getHeight(), 6, color);
    }
    public static int blend(int start, int end, float amount) {
        float progress = Math.clamp(amount, 0f, 1f);
        int result = 0;
        for (int shift = 0; shift < 32; shift += 8) {
            int from = (start >>> shift) & 255;
            int to = (end >>> shift) & 255;
            result |= Math.round(from + (to - from) * progress) << shift;
        }
        return result;
    }
}
