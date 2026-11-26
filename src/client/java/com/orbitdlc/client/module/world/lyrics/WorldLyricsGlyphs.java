package com.orbitdlc.client.module.world.lyrics;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.orbitdlc.OrbitDLC;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontFormatException;
import java.awt.RenderingHints;
import java.awt.font.FontRenderContext;
import java.awt.font.LineBreakMeasurer;
import java.awt.font.TextAttribute;
import java.awt.font.TextHitInfo;
import java.awt.font.TextLayout;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.text.AttributedString;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;

final class WorldLyricsGlyphs {
    private static final int PADDING = 36;
    private static final int RASTER_SCALE = 4;
    private static final float FONT_SIZE = 44;
    private static final int CACHE_SIZE = 24;
    private static final FontRenderContext TEXT_CONTEXT = new FontRenderContext(null, true, true);
    private static final RenderPipeline WORLD = pipeline("world_lyrics",
            Optional.of(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false)));
    private static final RenderPipeline THROUGH = pipeline("world_lyrics_through", Optional.empty());

    private final LinkedHashMap<Key, List<Row>> cache = new LinkedHashMap<>(32, .75f, true);
    private Font manrope;
    private int nextTexture;

    private record Key(String text, boolean bold, int wrapWidth) {}

    private record Row(Identifier id, RenderType world, RenderType through, TextLayout layout,
                       int start, int end, int width, int height, int origin, float lineHeight) {
        int highlight(int characters) {
            if (characters >= end) return 32767;
            if (characters <= start) return 0;
            float x = layout.getCaretInfo(TextHitInfo.leading(characters - start))[0] + origin;
            return Math.clamp(Math.round(x / width * 32767), 0, 32767);
        }
    }

    private static RenderPipeline pipeline(String name, Optional<DepthStencilState> depth) {
        return RenderPipelines.register(RenderPipeline.builder()
                .withLocation(OrbitDLC.id("pipeline/" + name))
                .withVertexShader(OrbitDLC.id("core/world_lyrics"))
                .withFragmentShader(OrbitDLC.id("core/world_lyrics"))
                .withBindGroupLayout(BindGroupLayouts.PROJECTION)
                .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
                .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
                .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
                .withDepthStencilState(depth)
                .withPrimitiveTopology(PrimitiveTopology.QUADS)
                .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_LIGHTMAP_COLOR)
                .withCull(false)
                .build());
    }

    void submit(PoseStack pose, OrderedSubmitNodeCollector collector, String text, int highlight, boolean bold,
                int width, int gap, int color, int glowStrength, int glowRadius, boolean through) {
        var rows = rows(new Key(text, bold, width));
        float rowGap = gap * RASTER_SCALE;
        float total = (rows.size() - 1) * rowGap;
        for (var row : rows) total += row.lineHeight;
        float baseline = -total / 2;
        int glow = glowStrength | (glowRadius << 8);
        for (var row : rows) {
            int rowHighlight = row.highlight(highlight);
            float x = -row.width / 2f;
            float y = baseline + (row.lineHeight - row.height) / 2f;
            collector.submitCustomGeometry(pose, through ? row.through : row.world, (matrix, vertices) -> {
                vertex(vertices, matrix, x, y, 0, 0, glow, rowHighlight, color);
                vertex(vertices, matrix, x, y + row.height, 0, 1, glow, rowHighlight, color);
                vertex(vertices, matrix, x + row.width, y + row.height, 1, 1, glow, rowHighlight, color);
                vertex(vertices, matrix, x + row.width, y, 1, 0, glow, rowHighlight, color);
            });
            baseline += row.lineHeight + rowGap;
        }
    }

    private static void vertex(VertexConsumer vertices, PoseStack.Pose pose, float x, float y, float u, float v,
                               int glow, int highlight, int color) {
        vertices.addVertex(pose, x, y, 0).setUv(u, v).setUv2(glow, highlight).setColor(color);
    }

    private List<Row> rows(Key key) {
        var cached = cache.get(key);
        if (cached != null) return cached;
        if (manrope == null) manrope = loadFont();
        String label = key.text;
        int count = label.codePointCount(0, label.length());
        if (count > 420) label = label.substring(0, label.offsetByCodePoints(0, 419)) + "…";
        var attributed = new AttributedString(label);
        attributed.addAttribute(TextAttribute.FONT, manrope.deriveFont(key.bold ? Font.BOLD : Font.PLAIN, FONT_SIZE));
        var iterator = attributed.getIterator();
        var breaker = new LineBreakMeasurer(iterator, TEXT_CONTEXT);
        var result = new ArrayList<Row>();
        try {
            while (breaker.getPosition() < iterator.getEndIndex() && result.size() < 5) {
                int start = breaker.getPosition();
                TextLayout layout = breaker.nextLayout(key.wrapWidth * RASTER_SCALE);
                result.add(rasterize(layout, start, breaker.getPosition()));
            }
        } catch (RuntimeException failure) {
            release(result);
            throw failure;
        }
        cached = List.copyOf(result);
        cache.put(key, cached);
        if (cache.size() > CACHE_SIZE) release(cache.pollFirstEntry().getValue());
        return cached;
    }

    private Row rasterize(TextLayout layout, int start, int end) {
        var bounds = layout.getBounds();
        int left = (int) Math.floor(Math.min(0, bounds.getX()));
        int right = (int) Math.ceil(Math.max(layout.getAdvance(), bounds.getMaxX()));
        int top = (int) Math.floor(Math.min(-layout.getAscent(), bounds.getY()));
        int bottom = (int) Math.ceil(Math.max(layout.getDescent(), bounds.getMaxY()));
        int width = right - left + 2 * PADDING;
        int height = bottom - top + 2 * PADDING;
        int origin = PADDING - left;
        var mask = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        var graphics = mask.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            graphics.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
            graphics.setColor(Color.WHITE);
            layout.draw(graphics, origin, PADDING - top);
        } finally {
            graphics.dispose();
        }

        var id = OrbitDLC.id("world_lyrics/line_" + nextTexture++);
        var pixels = new NativeImage(width, height, false);
        try {
            int[] argb = mask.getRGB(0, 0, width, height, null, 0, width);
            WorldLyricsGlow.packMasks(argb, width, height);
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) pixels.setPixel(x, y, argb[y * width + x]);
            }
            Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(() -> "OrbitDLC lyrics", pixels));
        } catch (RuntimeException failure) {
            pixels.close();
            throw failure;
        }
        return new Row(id, renderType(id, WORLD), renderType(id, THROUGH), layout, start, end, width, height,
                origin, layout.getAscent() + layout.getDescent() + layout.getLeading());
    }

    private static RenderType renderType(Identifier id, RenderPipeline pipeline) {
        return RenderType.create(pipeline.getLocation().getPath(), RenderSetup.builder(pipeline)
                .withTexture("Sampler0", id, () -> RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR))
                .createRenderSetup());
    }

    private static Font loadFont() {
        try (var font = WorldLyricsGlyphs.class.getResourceAsStream("/assets/orbitdlc/font/manrope.ttf")) {
            if (font == null) throw new IOException("Missing bundled Manrope font");
            return Font.createFont(Font.TRUETYPE_FONT, font);
        } catch (IOException | FontFormatException failure) {
            throw new IllegalStateException("Could not load the OrbitDLC lyric font", failure);
        }
    }

    void close() {
        cache.values().forEach(WorldLyricsGlyphs::release);
        cache.clear();
    }

    private static void release(List<Row> rows) {
        var textures = Minecraft.getInstance().getTextureManager();
        for (var row : rows) textures.release(row.id);
    }
}
