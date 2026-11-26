package com.orbitdlc.client;

import brokke.cc.util.render.display.rounded.RoundedRectRenderState;
import com.orbitdlc.OrbitDLC;
import com.orbitdlc.client.module.Category;
import com.orbitdlc.client.module.Module;
import java.util.Comparator;
import java.util.Locale;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/**
 * HUD card in the style of the glass HUD: the 3 nearest players with their distance,
 * health bar and armor. Drag it while the chat or ClickGUI is open.
 */
public final class NearbyPlayers extends Module {
    public static final NearbyPlayers INSTANCE = new NearbyPlayers();

    private static final int COUNT = 3;
    private static final int ROW = 24;
    private static final int TEXT = 0xFFF4F5FA;
    private static final int ACCENT = 0xFFF2CFE4;

    private NearbyPlayers() {
        super("nearby_players", Category.VISUALS);
        HudElementRegistry.addLast(OrbitDLC.id("nearby_players"), (graphics, delta) -> render(graphics));
    }

    @Override
    public String description() {
        return "Glass HUD card with the 3 nearest players: distance, health and armor.";
    }

    private void render(GuiGraphicsExtractor graphics) {
        Minecraft client = Minecraft.getInstance();
        var self = client.player;
        if (!isEnabled() || self == null || client.level == null || self.isSpectator()) {
            return;
        }
        var nearest = client.level.players().stream()
                .filter(other -> other != self && other.isAlive() && !other.isSpectator())
                .sorted(Comparator.comparingDouble(other -> self.distanceToSqr(other)))
                .limit(COUNT)
                .toList();
        boolean editing = editing(client);
        if (nearest.isEmpty() && !editing) {
            return;
        }

        int width = Math.min(150, graphics.guiWidth() - 24);
        if (width < 90) {
            return;
        }
        int height = 22 + (nearest.isEmpty() ? 14 : nearest.size() * ROW);
        var box = HudDrag.position(HudDrag.Widget.NEARBY, graphics,
                graphics.guiWidth() - width - 12, Math.max(8, graphics.guiHeight() / 2 - height / 2), width, height);
        int x = box.x();
        int y = box.y();

        // Card frame and title, the same as the other glass cards.
        panel(graphics, x, y, width, height);
        draw(graphics, client, "Nearby", x + 8, y + 6, TEXT);
        shape(graphics, x + width - 12, y + 7, 4, 4, 2, Theme.color(ACCENT));
        graphics.fill(x + 7, y + 17, x + width - 7, y + 18, 0x34B8C5EE);

        if (nearest.isEmpty()) {
            draw(graphics, client, "No players nearby", x + 8, y + 22, TEXT);
            return;
        }

        int rowY = y + 22;
        for (var other : nearest) {
            String distance = Math.round(Math.sqrt(self.distanceToSqr(other))) + " m";
            int distanceWidth = client.font.width(text(distance));
            String name = client.font.substrByWidth(text(other.getGameProfile().name()),
                    Math.max(0, width - 22 - distanceWidth)).getString();
            draw(graphics, client, name, x + 8, rowY, TEXT);
            draw(graphics, client, distance, x + width - 8 - distanceWidth, rowY, Theme.color(ACCENT));

            float health = other.getHealth();
            String stats = String.format(Locale.ROOT, "%.0f HP · %d AR", health, other.getArmorValue());
            int statsWidth = client.font.width(text(stats));
            draw(graphics, client, stats, x + width - 8 - statsWidth, rowY + 11, TEXT);

            int barWidth = Math.max(10, width - 16 - statsWidth - 6);
            shape(graphics, x + 8, rowY + 13, barWidth, 4, 2, 0x6D8298BA);
            float fraction = Math.clamp(health / Math.max(1f, other.getMaxHealth()), 0f, 1f);
            int fill = Math.round(barWidth * fraction);
            if (fill > 0) {
                shape(graphics, x + 8, rowY + 13, Math.max(fill, 4), 4, 2, OrbitTheme.accent());
            }
            rowY += ROW;
        }
    }

    private static boolean editing(Minecraft client) {
        return client.gui.screen() instanceof ClickGui
                || client.gui.screen() instanceof net.minecraft.client.gui.screens.ChatScreen;
    }

    private static Component text(String value) {
        return Component.literal(value).setStyle(OrbitButton.TYPE);
    }

    private static void draw(GuiGraphicsExtractor graphics, Minecraft client, String label, int x, int y, int color) {
        graphics.text(client.font, text(label), x, y, color, false);
    }

    private static void panel(GuiGraphicsExtractor graphics, int x, int y, int w, int h) {
        int radius = Math.min(11, h / 2);
        shape(graphics, x, y + 2, w, h, radius, 0x52090B13);
        GlassBackdrop.submit(graphics, x, y, w, h, radius);
    }

    ModuleSettings settings(ClickGui parent) {
        return new ModuleSettings("NearbyPlayers", parent) {
            @Override protected void init() {
                // Настроек нет, но метод нужен для работы правого клика
            }
        };
    }

    private static void shape(GuiGraphicsExtractor graphics, int x, int y, int w, int h, int radius, int color) {
        RoundedRectRenderState.submit(graphics, x, y, w, h, radius, color);
    }
}
