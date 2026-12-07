package com.orbitdlc.client.ui;

import brokke.cc.util.render.display.rounded.RoundedRectRenderState;
import com.mojang.blaze3d.platform.NativeImage;
import com.orbitdlc.OrbitDLC;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.awt.Color;
import java.util.function.Consumer;
import java.util.function.Supplier;

final class ThemeColorWheel extends OrbitButton {
    private static final int RESOLUTION = 256;
    private static final Identifier WHEEL = OrbitDLC.id("theme_color_wheel");
    private static boolean registered;
    private final Supplier<String> value;
    private final Consumer<String> update;
    private final float radius;
    private final float centerX;
    private final float centerY;

    ThemeColorWheel(int x, int y, int size, Supplier<String> value, Consumer<String> update) {
        super(Component.literal("Choose hue and saturation"), x, y, size, size, button -> {});
        this.value = value;
        this.update = update;
        radius = size / 2f;
        centerX = x + radius;
        centerY = y + radius;
    }

    private static float hue(double x, double y) {
        return (float) (Math.atan2(y, x) / (2 * Math.PI) + 1) % 1f;
    }

    static int read(String value, int fallback) {
        String hex = value.startsWith("#") ? value.substring(1) : value;
        if (hex.length() != 6) return fallback;
        try {
            return 0xFF000000 | Integer.parseUnsignedInt(hex, 16);
        } catch (NumberFormatException error) {
            return fallback;
        }
    }

    private static void registerTexture() {
        if (registered) return;
        var image = new NativeImage(RESOLUTION, RESOLUTION, false);
        for (int y = 0; y < RESOLUTION; y++) {
            for (int x = 0; x < RESOLUTION; x++) {
                float dx = (x + 0.5f) * 2f / RESOLUTION - 1f;
                float dy = (y + 0.5f) * 2f / RESOLUTION - 1f;
                float distance = (float) Math.hypot(dx, dy);
                int alpha = Math.round(255 * Math.clamp((1f - distance) * 64f, 0f, 1f));
                int rgb = Color.HSBtoRGB(hue(dx, dy), Math.min(distance, 1f), 1f) & 0xFFFFFF;
                image.setPixel(x, y, (alpha << 24) | rgb);
            }
        }
        Minecraft.getInstance().getTextureManager().register(WHEEL, new DynamicTexture(() -> "Themes color wheel", image));
        registered = true;
    }

    @Override
    public boolean isMouseOver(double x, double y) {
        return super.isMouseOver(x, y) && Math.hypot(x - centerX, y - centerY) <= radius;
    }

    @Override
    public void onClick(MouseButtonEvent event, boolean doubleClick) {
        choose(event.x(), event.y());
    }

    @Override
    protected void onDrag(MouseButtonEvent event, double dx, double dy) {
        choose(event.x(), event.y());
    }

    private void choose(double x, double y) {
        double dx = x - centerX;
        double dy = y - centerY;
        float saturation = (float) Math.min(Math.hypot(dx, dy) / radius, 1.0);
        update.accept(OrbitTheme.hex(Color.HSBtoRGB(hue(dx, dy), saturation, 1f)));
    }

    @Override
    protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        registerTexture();
        graphics.blit(WHEEL, getX(), getY(), getX() + getWidth(), getY() + getHeight(), 0f, 1f, 0f, 1f);
        int rgb = read(value.get(), 0xFFFFFFFF);
        float[] hsb = Color.RGBtoHSB(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, null);
        double angle = hsb[0] * 2 * Math.PI;
        float distance = hsb[1] * (radius - 2);
        int x = Math.round(centerX + (float) Math.cos(angle) * distance);
        int y = Math.round(centerY + (float) Math.sin(angle) * distance);
        RoundedRectRenderState.submit(graphics, x - 6, y - 6, 12, 12, 6, 0x99332B38);
        RoundedRectRenderState.submit(graphics, x - 5, y - 5, 10, 10, 5, 0xFFF8F5FA);
        RoundedRectRenderState.submit(graphics, x - 3, y - 3, 6, 6, 3, rgb);
    }
}
