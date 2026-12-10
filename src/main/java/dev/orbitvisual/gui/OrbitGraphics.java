package dev.orbitvisual.gui;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import dev.orbitvisual.module.ThemeModule.Preset;
import dev.orbitvisual.module.WorldParticlesModule;
import dev.orbitvisual.mixin.GuiGraphicsAccess;
import dev.orbitvisual.mixin.RenderPipelinesAccess;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;

import static dev.orbitvisual.OrbitVisual.id;

public final class OrbitGraphics {
    private static final RenderPipeline ROUND = register(gui("rounded", "orbit_quad", "rounded"));
    private static final RenderPipeline COLOR_WHEEL = register(gui("color_wheel", "orbit_quad", "color_wheel").withBindGroupLayout(BindGroupLayouts.SAMPLER0));
    private static final RenderPipeline THEME_SWATCH = register(gui("theme_swatch", "orbit_quad", "theme_swatch")
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0));
    private static final RenderPipeline HUD_GRID = register(gui("hud_grid", "orbit_quad", "hud_grid"));
    private static final RenderPipeline HUD_GLOW = register(gui("hud_glow", "orbit_quad", "hud_glow"));
    private static final RenderPipeline GLASS = register(gui("glass", "orbit_quad", "liquidglass").withBindGroupLayout(BindGroupLayouts.SAMPLER0));
    private static final RenderPipeline SIDE_GLASS = register(gui("side_glass", "orbit_quad", "liquidglass")
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0).withShaderDefine("SIDE_PANEL"));
    private static final RenderPipeline GLASS_CONTROL = register(gui("glass_control", "orbit_quad", "liquidglass")
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0).withShaderDefine("SMALL_GLASS"));
    private static final RenderPipeline HUD_GLASS = register(gui("hud_glass", "orbit_quad", "liquidglass")
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0).withShaderDefine("HUD_GLASS"));
    private static final RenderPipeline FACE = register(gui("face", "orbit_quad", "player_face").withBindGroupLayout(BindGroupLayouts.SAMPLER0));
    private static final RenderPipeline TARGET_FACE = register(gui("target_face", "orbit_quad", "player_face")
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0).withShaderDefine("ROUNDED_SQUARE"));
    static final RenderPipeline MENU_CARD = register(gui("menu_card", "orbit_quad", "menu_card").withBindGroupLayout(BindGroupLayouts.SAMPLER0));
    static final RenderPipeline FONT = register(gui("font", "orbit_quad", "msdf").withBindGroupLayout(BindGroupLayouts.SAMPLER0));
    private static final RenderPipeline ICON = register(gui("icon", "orbit_quad", "icon").withBindGroupLayout(BindGroupLayouts.SAMPLER0));
    private static final Identifier PARTICLE_ATLAS = id("textures/effect/world_particles.png");
    static final RenderPipeline BLUR_X = register(blur("blur_x").withShaderDefine("HORIZONTAL"));
    static final RenderPipeline BLUR_Y = register(blur("blur_y"));
    static final RenderPipeline BLUR_Y_COMPACT = register(blur("blur_y_compact").withShaderDefine("QUARTER_SIZE"));

    private final GuiGraphicsExtractor graphics;
    private final float offsetX;
    private final float offsetY;
    private final float scale;
    private final float opacity;
    private final TextureSetup backdrop;
    private final int accent;
    private final int glassTint;
    private ScreenRectangle clip;
    private boolean clippedOut;

    OrbitGraphics(GuiGraphicsExtractor graphics, float offsetX, float offsetY, float scale, float opacity,
                  TextureSetup backdrop, int accent, int glassTint) {
        this.graphics = graphics;
        this.offsetX = offsetX;
        this.offsetY = offsetY;
        this.scale = scale;
        this.opacity = opacity;
        this.backdrop = backdrop;
        this.accent = accent;
        this.glassTint = glassTint;
    }

    public static void initialize() {
        // Force pipeline registration before Minecraft starts its first shader reload.
    }

    private static RenderPipeline register(RenderPipeline.Builder builder) {
        return RenderPipelinesAccess.orbitvisual$register(builder.build());
    }

    private static RenderPipeline.Builder gui(String name, String vertex, String fragment) {
        return RenderPipeline.builder()
                .withLocation(id("pipeline/" + name))
                .withVertexShader(id("core/" + vertex))
                .withFragmentShader(id("core/" + fragment))
                .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
                .withBindGroupLayout(BindGroupLayouts.PROJECTION)
                .withCull(false)
                .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
                .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
                .withPrimitiveTopology(PrimitiveTopology.QUADS);
    }

    private static RenderPipeline.Builder blur(String name) {
        return RenderPipeline.builder()
                .withLocation(id("pipeline/" + name))
                .withVertexShader("core/screenquad")
                .withFragmentShader(id("core/blur"))
                .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
                .withColorTargetState(ColorTargetState.DEFAULT)
                .withCull(false)
                .withPrimitiveTopology(PrimitiveTopology.TRIANGLES);
    }

    static GpuSampler linearSampler() {
        return RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
    }

    static TextureSetup texture(Identifier path, FilterMode filter) {
        var texture = Minecraft.getInstance().getTextureManager().getTexture(path);
        return TextureSetup.singleTexture(texture.getTextureView(), RenderSystem.getSamplerCache().getClampToEdge(filter));
    }

    void round(float x, float y, float width, float height, float radius, int color) {
        if (width <= 0 || height <= 0) return;
        float halfWidth = width / (2 * radius);
        float halfHeight = height / (2 * radius);
        element(ROUND, TextureSetup.noTexture(), x, y, width, height,
                vertices -> quad(vertices, x, y, width, height, -halfWidth, -halfHeight, halfWidth, halfHeight, color));
    }

    void roundGradient(float x, float y, float width, float height, float radius, int top, int bottom) {
        roundGradient(x, y, width, height, radius, top, bottom, bottom, top);
    }

    void roundHorizontalGradient(float x, float y, float width, float height, float radius, int left, int right) {
        roundGradient(x, y, width, height, radius, left, left, right, right);
    }

    private void roundGradient(float x, float y, float width, float height, float radius,
                               int topLeft, int bottomLeft, int bottomRight, int topRight) {
        float u = width / (2 * radius);
        float v = height / (2 * radius);
        element(ROUND, TextureSetup.noTexture(), x, y, width, height, vertices -> {
            vertex(vertices, x, y, -u, -v, topLeft);
            vertex(vertices, x, y + height, -u, v, bottomLeft);
            vertex(vertices, x + width, y + height, u, v, bottomRight);
            vertex(vertices, x + width, y, u, -v, topRight);
        });
    }

    void colorWheel(float x, float y, float diameter) {
        element(COLOR_WHEEL, backdrop, x, y, diameter, diameter,
                vertices -> quad(vertices, x, y, diameter, diameter, -1, -1, 1, 1, accent()));
    }

    void themeSwatch(float x, float y, float diameter, Preset preset) {
        int top = ARGB.color(255, preset.accent);
        int bottom = ARGB.srgbLerp(0.35f, ARGB.color(255, preset.hud), ARGB.color(255, preset.glass));
        element(THEME_SWATCH, backdrop, x, y, diameter, diameter, vertices -> {
            vertex(vertices, x, y, -1, -1, top);
            vertex(vertices, x, y + diameter, -1, 1, bottom);
            vertex(vertices, x + diameter, y + diameter, 1, 1, bottom);
            vertex(vertices, x + diameter, y, 1, -1, top);
        });
    }

    void hudGrid(float width, float height, float cell, int accent, float alpha) {
        element(HUD_GRID, TextureSetup.noTexture(), 0, 0, width, height,
                vertices -> quad(vertices, 0, 0, width, height, 0, 0, width / cell, height / cell, ARGB.color(Math.round(alpha * 255), accent)));
    }

    void glow(float x, float y, float width, float height, int color) {
        element(HUD_GLOW, TextureSetup.noTexture(), x, y, width, height,
                vertices -> quad(vertices, x, y, width, height, -1, -1, 1, 1, color));
    }

    OrbitGraphics transform(float pivotX, float pivotY, float dx, float dy, float zoom, float alpha) {
        var result = new OrbitGraphics(graphics, offsetX + (dx + pivotX * (1 - zoom)) * scale,
                offsetY + (dy + pivotY * (1 - zoom)) * scale, scale * zoom, opacity * alpha, backdrop, accent, glassTint);
        result.clip = clip;
        result.clippedOut = clippedOut;
        return result;
    }

    void pushPose(float x, float y, float size) {
        graphics.pose().pushMatrix().translate(offsetX + x * scale, offsetY + y * scale).scale(size * scale / 16);
    }

    void toggle(float x, float y, float amount) {
        round(x, y, 32, 16, 8, ARGB.srgbLerp(amount, 0x64090d12, accent(162)));
        round(x + Mth.lerp(amount, 3f, 17f), y + 2, 12, 12, 6, ARGB.srgbLerp(amount, 0xdcecf1f0, accentLight(0.82f)));
    }

    void chevron(float x, float y, float amount, int color) {
        float rise = Mth.lerp(amount, 1.7f, -1.7f);
        line(x - 4, y - rise, x, y + rise, 1.4f, color);
        line(x, y + rise, x + 4, y - rise, 1.4f, color);
    }

    void line(float x0, float y0, float x1, float y1, float thickness, int color) {
        float length = Mth.sqrt(Mth.square(x1 - x0) + Mth.square(y1 - y0));
        float radius = thickness / 2;
        float dx = (x1 - x0) / length * radius;
        float dy = (y1 - y0) / length * radius;
        float extent = length / thickness + 1;
        element(ROUND, TextureSetup.noTexture(), Math.min(x0, x1) - thickness, Math.min(y0, y1) - thickness,
                Math.abs(x1 - x0) + thickness * 2, Math.abs(y1 - y0) + thickness * 2, vertices -> {
                    vertex(vertices, x0 - dx + dy, y0 - dy - dx, -extent, -1, color);
                    vertex(vertices, x0 - dx - dy, y0 - dy + dx, -extent, 1, color);
                    vertex(vertices, x1 + dx - dy, y1 + dy + dx, extent, 1, color);
                    vertex(vertices, x1 + dx + dy, y1 + dy - dx, extent, -1, color);
                });
    }

    int accent() { return accent(255); }
    int accent(int alpha) { return ARGB.color(alpha, accent); }
    int accentLight(float amount) { return ARGB.srgbLerp(amount, accent(), 0xffffffff); }
    int surface(int alpha) { return ARGB.color(alpha, glassTint); }

    void glass(float x, float y, float width, float height, boolean main) {
        glass(main ? GLASS : SIDE_GLASS, x, y, width, height, surface(255));
    }

    void controlGlass(float x, float y, float width, float height) {
        glass(GLASS_CONTROL, x, y, width, height, surface(236));
    }

    void hudGlass(float x, float y, float width, float height, int color) {
        glass(HUD_GLASS, x, y, width, height, color);
    }

    void panelGlass(float width, float height) {
        hudGlass(0, 0, width, height, accent());
    }

    private void glass(RenderPipeline pipeline, float x, float y, float width, float height, int color) {
        element(pipeline, backdrop, x, y, width, height,
                vertices -> quad(vertices, x, y, width, height, -width / 2, -height / 2, width / 2, height / 2, color));
    }

    void face(Identifier skin, float x, float y, float size) {
        face(skin, x, y, size, false);
    }

    void face(Identifier skin, float x, float y, float size, boolean roundedSquare) {
        element(roundedSquare ? TARGET_FACE : FACE, texture(skin, FilterMode.NEAREST), x, y, size, size,
                vertices -> quad(vertices, x, y, size, size, 0, 0, 1, 1, 0xffffffff));
    }

    void mobPortrait(LivingEntity entity, float x, float y, float size) {
        ScreenRectangle area = bounds(x, y, size, size);
        float extent = Math.max(.8f, Math.max(entity.getBbHeight(), entity.getBbWidth()));
        int zoom = Math.max(1, Math.round(area.height() * .87f / extent));
        InventoryScreen.extractEntityInInventoryFollowsMouse(graphics, area.left(), area.top(), area.right(), area.bottom(),
                zoom, 0, area.left() + area.width() * .5f, area.top() + area.height() * .5f, entity);
    }

    void icon(int index, float x, float y, float size, int color) {
        Identifier atlas = id("textures/gui/symbols.png");
        float left = (index % 8) / 8f;
        float top = (index / 8) / 2f;
        element(ICON, texture(atlas, FilterMode.LINEAR), x, y, size, size,
                vertices -> quad(vertices, x, y, size, size, left, top, left + 1 / 8f, top + 1 / 2f, color));
    }

    void star(float x, float y, float radius, float angle, int color) {
        int tile = WorldParticlesModule.Mode.STAR.tile();
        float u = (tile % 5) / 5f, v = (tile / 5) / 2f;
        float c = (float) Math.cos(angle) * radius, s = (float) Math.sin(angle) * radius;
        float extent = Math.abs(c) + Math.abs(s);
        element(ICON, texture(PARTICLE_ATLAS, FilterMode.LINEAR), x - extent, y - extent, extent * 2, extent * 2, vertices -> {
            vertex(vertices, x - c + s, y - s - c, u, v, color);
            vertex(vertices, x - c - s, y - s + c, u, v + .5f, color);
            vertex(vertices, x + c - s, y + s + c, u + .2f, v + .5f, color);
            vertex(vertices, x + c + s, y + s - c, u + .2f, v, color);
        });
    }

    OrbitGraphics clipped(float x, float y, float width, float height, float alpha) {
        var result = new OrbitGraphics(graphics, offsetX, offsetY, scale, opacity * alpha, backdrop, accent, glassTint);
        ScreenRectangle area = bounds(x, y, width, height);
        result.clip = clip == null ? area : clip.intersection(area);
        result.clippedOut = clippedOut || result.clip == null;
        return result;
    }

    void element(RenderPipeline pipeline, TextureSetup sampler, float x, float y, float width, float height, QuadBuilder builder) {
        if (clippedOut || opacity <= 0) return;
        ScreenRectangle area = bounds(x, y, width, height);
        if (clip != null) area = area.intersection(clip);
        if (area != null) {
            var element = new Element(pipeline, sampler, clip, area, builder);
            ((GuiGraphicsAccess) graphics).orbitvisual$renderState().addGuiElement(element);
            ClickGuiCapture.record(graphics, element);
        }
    }

    void quad(VertexConsumer vertices, float x, float y, float width, float height,
              float u0, float v0, float u1, float v1, int color) {
        vertex(vertices, x, y, u0, v0, color);
        vertex(vertices, x, y + height, u0, v1, color);
        vertex(vertices, x + width, y + height, u1, v1, color);
        vertex(vertices, x + width, y, u1, v0, color);
    }

    void vertex(VertexConsumer vertices, float x, float y, float u, float v, int color) {
        vertices.addVertex(offsetX + x * scale, offsetY + y * scale, 0).setUv(u, v).setColor(tinted(color));
    }

    int tinted(int color) {
        return ARGB.color(Math.round((color >>> 24) * opacity), color);
    }

    private ScreenRectangle bounds(float x, float y, float width, float height) {
        int left = (int) Math.floor(offsetX + x * scale);
        int top = (int) Math.floor(offsetY + y * scale);
        int right = (int) Math.ceil(offsetX + (x + width) * scale);
        int bottom = (int) Math.ceil(offsetY + (y + height) * scale);
        return new ScreenRectangle(left, top, right - left, bottom - top);
    }

    interface QuadBuilder {
        void build(VertexConsumer vertices);
    }

    private record Element(RenderPipeline pipeline, TextureSetup textureSetup, ScreenRectangle scissorArea,
                           ScreenRectangle bounds, QuadBuilder builder) implements GuiElementRenderState {
        @Override
        public void buildVertices(VertexConsumer vertices) {
            builder.build(vertices);
        }
    }
}
