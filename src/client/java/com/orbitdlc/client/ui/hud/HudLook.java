package com.orbitdlc.client.ui.hud;

import brokke.cc.util.render.display.rounded.RoundedRectRenderState;
import com.orbitdlc.OrbitDLC;
import com.orbitdlc.client.ui.OrbitButton;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;

final class HudLook {
    static final int MARGIN = 12;
    static final int CHIP = 16;
    static final int GAP = 2;
    static final int TEXT = 0xFFF5F4F6;
    static final int MUTED = 0xFFAAA8AD;
    private static final int SURFACE = 0xE0161616;
    private static final float FONT_SCALE = 0.80f;
    private static final Identifier LOGO_TEXTURE = OrbitDLC.id("black_hole.png");
    static final Icon LOGO = (graphics, x, y, opacity) -> {
        // Trim the transparent margins of the existing logo without stretching it.
        var texture = Minecraft.getInstance().getTextureManager().getTexture(LOGO_TEXTURE).getTexture();
        int width = texture.getWidth(0), height = texture.getHeight(0);
        graphics.blit(RenderPipelines.GUI_TEXTURED, LOGO_TEXTURE, x - 5, y - 4, width * .04f, height * .10f,
                10, 8, Math.round(width * .92f), Math.round(height * .74f), width, height, alpha(-1, opacity));
    };

    private HudLook() {}

    @FunctionalInterface
    interface Icon { void draw(GuiGraphicsExtractor graphics, int x, int y, float opacity); }

    record Pill(Icon icon, String label, String suffix) {
        Pill(Icon icon, String label) { this(icon, label, ""); }
    }

    record Row(Icon icon, String label, String detail, String value) {
        Row(Icon icon, String label, String value) { this(icon, label, "", value); }
    }

    static Icon texture(Identifier texture) {
        return (graphics, x, y, opacity) -> image(graphics, texture, x - 4, y - 4, 8, opacity);
    }

    static void image(GuiGraphicsExtractor graphics, Identifier texture, int x, int y, int size, float opacity) {
        var image = Minecraft.getInstance().getTextureManager().getTexture(texture).getTexture();
        int width = image.getWidth(0), height = image.getHeight(0);
        graphics.blit(RenderPipelines.GUI_TEXTURED, texture, x, y, 0, 0,
                size, size, width, height, width, height, alpha(0xFFFFFFFF, opacity));
    }

    static Icon item(ItemStack stack) {
        return item(stack.getItem());
    }

    static Icon item(Item item) {
        var icon = com.google.common.base.Suppliers.memoize(() -> {
            var id = BuiltInRegistries.ITEM.getKey(item == Items.ENCHANTED_GOLDEN_APPLE ? Items.GOLDEN_APPLE : item);
            return texture(Identifier.fromNamespaceAndPath(id.getNamespace(), "textures/item/" + id.getPath() + ".png"));
        });
        return (graphics, x, y, opacity) -> icon.get().draw(graphics, x, y, opacity);
    }

    static int measure(Font font, String label) {
        return Math.round(font.width(text(label)) * FONT_SCALE);
    }

    static String fit(Font font, String label, int width) {
        return font.substrByWidth(text(label), Math.max(0, (int) (width / FONT_SCALE))).getString();
    }

    static void label(GuiGraphicsExtractor graphics, Font font, String label, float x, float centerY, int color) {
        graphics.pose().pushMatrix();
        graphics.pose().translate(x, centerY - 3.5f).scale(FONT_SCALE);
        graphics.text(font, text(label), 0, 0, color, false);
        graphics.pose().popMatrix();
    }

    private static Component text(String value) {
        return Component.literal(value).setStyle(OrbitButton.CLICK_GUI_TYPE);
    }

    static int pillWidth(Font font, Pill pill) {
        return 23 + measure(font, pill.label) + (pill.suffix.isEmpty() ? 0 : 2 + measure(font, pill.suffix));
    }

    static int stripWidth(Font font, List<HudActivity.Badge> badges) {
        return badges.stream().mapToInt(badge -> pillWidth(font, badge.pill())).sum() + Math.max(0, badges.size() - 1) * GAP;
    }

    static void pill(GuiGraphicsExtractor graphics, Font font, Pill pill, int x, int y, int width, float opacity) {
        panel(graphics, x, y, Math.max(width, pillWidth(font, pill)), CHIP, opacity);
        pill.icon.draw(graphics, x + 9, y + 8, opacity);
        label(graphics, font, pill.label, x + 17, y + 8, alpha(TEXT, opacity));
        if (!pill.suffix.isEmpty()) label(graphics, font, pill.suffix, x + 19 + measure(font, pill.label), y + 8, alpha(MUTED, opacity));
    }

    static int tableHeight(int rows) { return CHIP + 8 + rows * 12; }

    static void table(GuiGraphicsExtractor graphics, Font font, Pill caption, int x, int y, int width, int height,
                      float opacity) {
        pill(graphics, font, caption, x, y, 0, opacity);
        shape(graphics, x, y + 11, 7, 5, 0, alpha(SURFACE, opacity));
        panel(graphics, x, y + CHIP + 1, width, height - CHIP - 1, opacity);
    }

    static void row(GuiGraphicsExtractor graphics, Font font, Row row, int x, int center, int width, float opacity) {
        int right = x + width - 6;
        int valueWidth = measure(font, row.value);
        int available = right - valueWidth - x - 19;
        String label = fit(font, row.label, available);
        row.icon.draw(graphics, x + 9, center, opacity);
        label(graphics, font, label, x + 17, center, alpha(TEXT, opacity));
        int nameWidth = measure(font, label);
        if (!row.detail.isEmpty()) label(graphics, font, fit(font, row.detail, available - nameWidth - 2),
                x + 19 + nameWidth, center, alpha(MUTED, opacity));
        label(graphics, font, row.value, right - valueWidth, center, alpha(MUTED, opacity));
    }

    static int alpha(int color, float opacity) {
        int alpha = Math.round((color >>> 24) * Math.clamp(opacity, 0f, 1f));
        return (color & 0xFFFFFF) | (alpha << 24);
    }

    static void panel(GuiGraphicsExtractor graphics, int x, int y, int width, int height, float opacity) {
        int radius = Math.min(7, height / 2);
        shape(graphics, x - 3, y + 1, width + 6, height + 5, radius + 3, alpha(0x0B000000, opacity));
        shape(graphics, x - 1, y + 1, width + 2, height + 2, radius + 1, alpha(0x1D000000, opacity));
        shape(graphics, x, y, width, height, radius, alpha(SURFACE, opacity));
    }

    static void shape(GuiGraphicsExtractor graphics, int x, int y, int w, int h, int r, int color) {
        RoundedRectRenderState.submit(graphics, x, y, w, h, r, color);
    }
}
