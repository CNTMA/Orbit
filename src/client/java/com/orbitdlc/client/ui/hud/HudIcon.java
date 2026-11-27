package com.orbitdlc.client.ui.hud;

import com.orbitdlc.OrbitDLC;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

enum HudIcon implements HudLook.Icon {
    FPS(0, 0), PING(1, 0), SPEED(2, 0), POSITION(3, 0), CLOCK(4, 0), KEYBOARD(5, 0),
    POTIONS(0, 1), CHECK(1, 1), INFO(2, 1), KNIFE(3, 1), WAVEFORM(4, 1), BIOME(5, 1),
    HEART(0, 2), FOOD(1, 2), ARMOR(2, 2), AIR(3, 2), EXPERIENCE(4, 2), JUMP(5, 2);

    private static final Identifier ATLAS = OrbitDLC.id("textures/hud/icons.png");
    private static final int CELL = 24;
    private static final int SIZE = 8;
    private static final int TINT = 0xFFE1D1FF;
    private final int u;
    private final int v;

    HudIcon(int column, int row) {
        u = column * CELL;
        v = row * CELL;
    }

    @Override
    public void draw(GuiGraphicsExtractor graphics, int x, int y, float opacity) {
        draw(graphics, x, y, TINT, opacity);
    }

    void draw(GuiGraphicsExtractor graphics, int x, int y, int color, float opacity) {
        graphics.blit(RenderPipelines.GUI_TEXTURED, ATLAS, x - SIZE / 2, y - SIZE / 2, u, v,
                SIZE, SIZE, CELL, CELL, CELL * 6, CELL * 3, HudLook.alpha(color, opacity));
    }
}
