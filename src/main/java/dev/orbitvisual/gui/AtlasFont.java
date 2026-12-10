package dev.orbitvisual.gui;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.renderpearl.api.textures.FilterMode;
import dev.orbitvisual.OrbitVisual;
import net.minecraft.resources.Identifier;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

final class AtlasFont {
    static final AtlasFont REGULAR = new AtlasFont("sf_regular");
    static final AtlasFont MEDIUM = new AtlasFont("sf_medium");
    static final AtlasFont ICONS = new AtlasFont("icons");

    private final Identifier texture;
    private final Map<Integer, Glyph> glyphs = new HashMap<>();

    AtlasFont(String name) {
        texture = OrbitVisual.id("atlases/" + name + ".png");
        String metadata = "/assets/orbitvisual/atlases/" + name + ".json";
        try (var stream = Objects.requireNonNull(AtlasFont.class.getResourceAsStream(metadata), metadata);
             var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            JsonObject data = JsonParser.parseReader(reader).getAsJsonObject();
            JsonObject atlas = data.getAsJsonObject("atlas");
            float width = number(atlas, "width");
            float height = number(atlas, "height");
            for (var item : data.getAsJsonArray("glyphs")) {
                JsonObject glyph = item.getAsJsonObject();
                JsonObject plane = glyph.getAsJsonObject("planeBounds");
                JsonObject uv = glyph.getAsJsonObject("atlasBounds");
                float advance = number(glyph, "advance");
                Glyph value = new Glyph(advance, null, null);
                if (plane != null && uv != null) {
                    value = new Glyph(advance,
                            new Box(number(plane, "left"), number(plane, "bottom"), number(plane, "right"), number(plane, "top")),
                            new Box(number(uv, "left") / width, 1 - number(uv, "bottom") / height,
                                    number(uv, "right") / width, 1 - number(uv, "top") / height));
                }
                glyphs.put(glyph.get("unicode").getAsInt(), value);
            }
        } catch (IOException e) {
            throw new IllegalStateException("Could not load " + metadata, e);
        }
    }

    private static float number(JsonObject json, String key) {
        return json.get(key).getAsFloat();
    }

    private Glyph glyph(int codePoint) {
        return glyphs.getOrDefault(codePoint, glyphs.get((int) '?'));
    }

    float width(String text, float size) {
        float width = 0;
        for (int i = 0; i < text.length();) {
            int codePoint = text.codePointAt(i);
            width += glyph(codePoint).advance * size;
            i += Character.charCount(codePoint);
        }
        return width;
    }

    String fit(String text, float size, float width) {
        if (width(text, size) <= width) return text;
        int end = text.length();
        while (end > 0 && width(text.substring(0, end) + "…", size) > width) {
            end = text.offsetByCodePoints(end, -1);
        }
        return text.substring(0, end) + "…";
    }

    void centered(OrbitGraphics g, String text, float x, float centerY, float size, int color) {
        draw(g, text, x - width(text, size) / 2, centerY, size, color);
    }

    void draw(OrbitGraphics g, String text, float x, float centerY, float size, int color) {
        if (text.isEmpty()) return;
        float baseline = centerY + 0.35f * size;
        g.element(OrbitGraphics.FONT, OrbitGraphics.texture(texture, FilterMode.LINEAR), x - size / 4,
                centerY - size, width(text, size) + size / 2, size * 2, vertices -> {
                    float pen = x;
                    for (int i = 0; i < text.length();) {
                        int codePoint = text.codePointAt(i);
                        Glyph glyph = glyph(codePoint);
                        if (glyph.plane != null) {
                            Box p = glyph.plane;
                            Box uv = glyph.uv;
                            g.quad(vertices, pen + p.left * size, baseline - p.top * size,
                                    (p.right - p.left) * size, (p.top - p.bottom) * size,
                                    uv.left, uv.top, uv.right, uv.bottom, color);
                        }
                        pen += glyph.advance * size;
                        i += Character.charCount(codePoint);
                    }
                });
    }

    private record Box(float left, float bottom, float right, float top) {}
    private record Glyph(float advance, Box plane, Box uv) {}
}
