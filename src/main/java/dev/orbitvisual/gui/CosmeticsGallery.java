package dev.orbitvisual.gui;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.mojang.renderpearl.api.textures.FilterMode;
import dev.orbitvisual.OrbitVisual;
import dev.orbitvisual.cosmetic.CosmeticModels;
import dev.orbitvisual.module.Cosmetics;
import dev.orbitvisual.module.Cosmetics.Piece;
import dev.orbitvisual.module.Cosmetics.Slot;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;

import static dev.orbitvisual.gui.AtlasFont.MEDIUM;
import static dev.orbitvisual.gui.ClickGui.inside;

final class CosmeticsGallery {
    private static final float LEFT = 212;
    private static final float TOP = 84;
    private static final float ROW_STEP = 221;
    private static final float WIDTH = 216;
    private static final float HEIGHT = 204;
    private static final float STEP = 226;
    private static final float NAV_TOP = 536, NAV_WIDTH = 32, NAV_STEP = 38;
    private static final List<Card> CARDS = layoutCards();
    private static final int PAGE_COUNT = 1 + CARDS.stream().mapToInt(Card::page).max().orElse(0);
    private final Cosmetics cosmetics;
    private final EnumMap<Piece, Preview> previews = new EnumMap<>(Piece.class);
    private final float[] hover = new float[Piece.values().length];
    private final float[] selected = new float[Piece.values().length];
    private float playhead;
    private int page;
    private float visiblePage;
    private float pageStart;
    private float pageProgress = 1;
    private float pageDuration = .32f;
    private double wheel;

    private record Card(Piece piece, int page, float left, float top) {}

    private static List<Card> layoutCards() {
        int[] rows = new int[Slot.values().length];
        var cards = new ArrayList<Card>();
        for (Piece piece : Piece.values()) {
            int column = piece.slot.ordinal();
            int row = rows[column]++;
            cards.add(new Card(piece, row / 2, LEFT + column * STEP, TOP + row % 2 * ROW_STEP));
        }
        return List.copyOf(cards);
    }

    CosmeticsGallery(Cosmetics cosmetics) {
        this.cosmetics = cosmetics;
        for (Piece piece : Piece.values()) selected[piece.ordinal()] = cosmetics.wears(piece) ? 1 : 0;
    }

    void draw(OrbitGraphics g, float mx, float my, float seconds) {
        playhead = (playhead + seconds * 24) % (2 * Preview.LAST_FRAME);
        int frame = Math.min((int) playhead, 2 * Preview.LAST_FRAME - (int) playhead);
        pageProgress = Math.min(1, pageProgress + seconds / pageDuration);
        visiblePage = pageProgress == 1 ? page : pageStart + (page - pageStart) * Motion.ease(pageProgress);
        for (Slot slot : Slot.values())
            MEDIUM.centered(g, slot.label, LEFT + STEP * slot.ordinal() + WIDTH / 2, TOP - 23, 16, 0xffe6eef3);
        for (Card card : CARDS) {
            float offset = offset(card);
            if (Math.abs(offset) >= WIDTH) {
                previews.remove(card.piece);
                continue;
            }
            OrbitGraphics lane = offset == 0 ? g
                    : g.clipped(card.left, card.top, WIDTH, HEIGHT, 1 - .35f * Math.abs(offset) / STEP);
            drawCard(lane, card, offset, frame, seconds, hits(card, offset, mx, my));
        }
        for (int i = 0; i < PAGE_COUNT; i++) {
            float x = buttonX(i);
            g.controlGlass(x, NAV_TOP, NAV_WIDTH, 30);
            if (inside(mx, my, x, NAV_TOP, NAV_WIDTH, 30))
                g.round(x + 1, NAV_TOP + 1, NAV_WIDTH - 2, 28, 7, g.accent(26));
        }
        float indicatorX = buttonX(visiblePage);
        g.roundGradient(indicatorX + 1, NAV_TOP + 1, NAV_WIDTH - 2, 28, 7, g.accent(116), g.accent(66));
        for (int i = 0; i < PAGE_COUNT; i++) {
            float x = buttonX(i);
            float emphasis = Math.max(0, 1 - Math.abs(visiblePage - i));
            MEDIUM.centered(g, Integer.toString(i + 1), x + NAV_WIDTH / 2, NAV_TOP + 15, 14,
                    ARGB.srgbLerp(emphasis, 0xffb4c3ce, g.accentLight(.78f)));
        }
    }

    private void drawCard(OrbitGraphics g, Card card, float offset, int frame, float seconds, boolean pointed) {
        Piece piece = card.piece;
        int i = piece.ordinal();
        float left = card.left + offset;
        float top = card.top;
        float cx = left + WIDTH / 2;
        hover[i] = Motion.approach(hover[i], pointed ? 1 : 0, seconds, 17);
        selected[i] = Motion.approach(selected[i], cosmetics.wears(piece) ? 1 : 0, seconds, 19);
        g.controlGlass(left, top, WIDTH, HEIGHT);
        g.round(left + 1, top + 1, WIDTH - 2, HEIGHT - 2, 8, g.accent(Math.round(12 * hover[i] + 18 * selected[i])));
        OrbitGraphics model = g.transform(cx, top + 81, 0, -2 * hover[i], 1 + hover[i] * 0.045f, 1);
        previews.computeIfAbsent(piece, Preview::new).draw(model, cx, top + 81, frame);
        g.round(left + 13, top + 154, WIDTH - 26, 1, 0.5f, g.accent(Math.round(40 + 46 * selected[i])));
        float fontSize = Math.min(15, 15 * (WIDTH - 65) / MEDIUM.width(piece.label, 15));
        MEDIUM.draw(g, piece.label, left + 14, top + 179, fontSize, ARGB.srgbLerp(selected[i], 0xffe6edf2, g.accentLight(0.35f)));
        g.toggle(left + WIDTH - 45, top + 171, selected[i]);
    }

    private float offset(Card card) { return (card.page - visiblePage) * STEP; }

    private static boolean hits(Card card, float offset, float x, float y) {
        return inside(x, y, card.left, card.top, WIDTH, HEIGHT)
                && inside(x, y, card.left + offset, card.top, WIDTH, HEIGHT);
    }

    boolean click(float x, float y) {
        for (int i = 0; i < PAGE_COUNT; i++) {
            if (inside(x, y, buttonX(i), NAV_TOP, NAV_WIDTH, 30)) {
                goTo(i);
                return true;
            }
        }
        for (Card card : CARDS) {
            if (hits(card, offset(card), x, y)) {
                cosmetics.toggle(card.piece);
                return true;
            }
        }
        return false;
    }

    private static float buttonX(float index) {
        float center = LEFT + STEP + WIDTH / 2;
        return center + (index - (PAGE_COUNT - 1) * .5f) * NAV_STEP - NAV_WIDTH / 2;
    }

    boolean scroll(float x, float y, double amount) {
        if (amount == 0 || !inside(x, y, LEFT, TOP - 42, STEP * 2 + WIDTH, NAV_TOP + 30 - TOP + 42)) return false;
        if (wheel * amount < 0) wheel = 0;
        wheel += amount;
        if (Math.abs(wheel) >= .9) step(wheel > 0 ? -1 : 1);
        return true;
    }

    void step(int direction) { goTo(Math.clamp(page + direction, 0, PAGE_COUNT - 1)); }

    private void goTo(int next) {
        wheel = 0;
        if (next == page) return;
        pageStart = visiblePage;
        pageDuration = .29f + .035f * Math.abs(next - pageStart);
        pageProgress = 0;
        page = next;
    }

    private record Face(float[] xyuv, float depth, int tint) {}

    /** Each card owns a model. Only its first posed frame determines the framing. */
    private static final class Preview {
        static final int LAST_FRAME = 48;
        private final Piece piece;
        private final ModelPart model;
        private final PoseStack camera = new PoseStack();
        private final Identifier texture;
        private final Face[][] frames = new Face[LAST_FRAME + 1][];
        private final float centerX, centerY, scale;

        Preview(Piece piece) {
            this.piece = piece;
            model = CosmeticModels.create(piece);
            camera.rotateDegrees(Axis.XP, piece.slot == Cosmetics.Slot.BACK ? 8 : 13);
            camera.rotateDegrees(Axis.YP, piece.slot == Cosmetics.Slot.BACK ? 164 : -24);
            texture = OrbitVisual.id("textures/entity/cosmetics/" + piece.key + ".png");
            frames[0] = buildFrame(0);
            float minX = Float.POSITIVE_INFINITY, maxX = Float.NEGATIVE_INFINITY;
            float minY = Float.POSITIVE_INFINITY, maxY = Float.NEGATIVE_INFINITY;
            for (Face face : frames[0]) {
                for (int i = 0; i < face.xyuv.length; i += 4) {
                    minX = Math.min(minX, face.xyuv[i]);
                    maxX = Math.max(maxX, face.xyuv[i]);
                    minY = Math.min(minY, face.xyuv[i + 1]);
                    maxY = Math.max(maxY, face.xyuv[i + 1]);
                }
            }
            centerX = (minX + maxX) / 2;
            centerY = (minY + maxY) / 2;
            scale = Math.min(170 / (maxX - minX), 117 / (maxY - minY));
        }

        private Face[] buildFrame(int frame) {
            float t = (1 - (float) Math.cos(Math.PI * frame / LAST_FRAME)) * 0.5f;
            model.getAllParts().forEach(ModelPart::resetPose);
            switch (piece.slot) {
                case BACK -> CosmeticModels.animate(piece, model, 1 + t * 31, 0.18f, 0.78f);
                case HEAD -> CosmeticModels.animate(piece, model, 4 + t * 40, 0.68f, 0);
                case COMPANION -> CosmeticModels.animate(piece, model, 1 + t * 39, 0.24f, 0.65f);
            }
            List<Face> faces = new ArrayList<>();
            Vector3f normal = new Vector3f();
            Vector3f point = new Vector3f();
            model.visit(camera, (pose, path, index, cube) -> {
                for (var polygon : cube.polygons) {
                    pose.transformNormal(polygon.normal(), normal);
                    if (normal.z >= -0.001f) continue;
                    var source = polygon.vertices();
                    float[] xyuv = new float[source.length * 4];
                    float depth = 0;
                    for (int i = 0; i < source.length; i++) {
                        var vertex = source[i];
                        pose.pose().transformPosition(vertex.worldX(), vertex.worldY(), vertex.worldZ(), point);
                        int offset = i * 4;
                        xyuv[offset] = point.x;
                        xyuv[offset + 1] = point.y;
                        xyuv[offset + 2] = vertex.u();
                        xyuv[offset + 3] = vertex.v();
                        depth += point.z;
                    }
                    float diffuse = Math.max(0, -0.35f * normal.x - 0.57f * normal.y - 0.69f * normal.z);
                    int light = Math.round(158 + 95 * diffuse);
                    float sortDepth = depth / source.length;
                    // The sides of a tilted head share one painter depth per face. Keep its
                    // eye overlays together and in front of the wide face underneath them.
                    if (path.endsWith("/eye_l") || path.endsWith("/eye_r")) sortDepth -= 0.095f;
                    faces.add(new Face(xyuv, sortDepth, ARGB.color(255, light, light, light)));
                }
            });
            faces.sort(Comparator.comparingDouble(Face::depth).reversed());
            return faces.toArray(Face[]::new);
        }

        void draw(OrbitGraphics g, float x, float y, int frame) {
            if (frames[frame] == null) frames[frame] = buildFrame(frame);
            Face[] faces = frames[frame];
            g.element(RenderPipelines.GUI_TEXTURED, OrbitGraphics.texture(texture, FilterMode.NEAREST),
                    x - 101, y - 72, 202, 144, consumer -> {
                        for (Face face : faces) {
                            float[] p = face.xyuv;
                            for (int i = 0; i < p.length; i += 4) {
                                g.vertex(consumer, x + (p[i] - centerX) * scale, y + (p[i + 1] - centerY) * scale,
                                        p[i + 2], p[i + 3], face.tint);
                            }
                        }
                    });
        }
    }
}
