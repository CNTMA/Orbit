package dev.orbitvisual.lyrics;

import dev.orbitvisual.OrbitVisual;
import dev.orbitvisual.module.ThemeModule;
import dev.orbitvisual.module.WorldLyricsModule;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.level.ClipContext;
import org.joml.Vector3f;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

public final class WorldLyricsRenderer {
    private record Marker(Vec3 position, FormattedCharSequence text, int width, float scale) {}
    private record Word(Marker marker, double rise, float scale, int color) {}
    private static final RenderStateDataKey<List<Word>> WORDS = RenderStateDataKey.create(() -> "Orbit world lyrics");
    private static final Style FONT = Style.EMPTY.withFont(new FontDescription.Resource(OrbitVisual.id("world_lyrics")));
    private final WorldLyricsModule module;
    private final HashMap<Integer, Marker> markers = new HashMap<>();
    private ClientLevel level;
    private List<Lyrics.Cue> previous;
    private long lastTime, lastFrame;
    private double lastRate;
    private int firstAfterSeek;

    private WorldLyricsRenderer(WorldLyricsModule module) { this.module = module; }
    public static void initialize(WorldLyricsModule module) {
        var renderer = new WorldLyricsRenderer(module);
        LevelExtractionEvents.END_EXTRACTION.register(renderer::extract);
        LevelRenderEvents.COLLECT_SUBMITS.register(WorldLyricsRenderer::submit);
    }

    private void extract(LevelExtractionContext context) {
        var state = context.levelState();
        var sample = module.playback();
        long now = System.nanoTime();
        if (!module.enabled() || sample == null || !sample.fresh(now) || sample.lyrics() == null) {
            markers.clear();
            previous = null;
            level = null;
            state.setData(WORDS, null);
            return;
        }
        var cues = module.lines() ? sample.lyrics().lines() : sample.lyrics().words();
        long ms = sample.positionAt(now) + module.value(8);
        int last = Lyrics.indexAt(cues, ms);
        if (previous != cues || level != context.level()) {
            markers.clear();
            firstAfterSeek = 0;
        } else if (Math.abs(ms - (lastTime + (now - lastFrame) / 1_000_000.0 * lastRate)) > 350) {
            markers.clear();
            firstAfterSeek = Math.max(0, last);
        }
        previous = cues;
        level = context.level();
        lastTime = ms;
        lastFrame = now;
        lastRate = sample.playing() ? sample.rate() : 0;
        int count = module.lines() ? 1 : module.value(6);
        int first = Math.max(firstAfterSeek, last - count + 1);
        markers.keySet().removeIf(i -> i < first || i > last);
        var words = new ArrayList<Word>(count);
        int fade = module.value(5);
        var camera = state.cameraRenderState;
        for (int i = first; i <= last; i++) {
            var cue = cues.get(i);
            long age = ms - cue.start();
            long end = cue.end();
            if (i < last) end = Math.min(end, cues.get(i + 1).start());
            float tail = Math.clamp((ms - end) / (float)fade, 0, 1);
            if (tail >= 1) continue;
            float appear = sample.playing() ? Math.clamp(age / 95f, 0, 1) : 1;
            float alpha = appear * (1 - tail) * (1 - tail) * module.value(4) / 100f;
            int opacity = Math.round(255 * alpha);
            if (opacity < 5) continue;
            Marker marker = markers.computeIfAbsent(i, index -> anchor(cue.text(), camera));
            float scale = marker.scale() * (.92f + .08f * appear);
            double rise = Math.min(age / 1000.0, 2) * module.value(7) * .0032;
            int rgb = module.themeColor() ? ThemeModule.active().accent : 0xffffff;
            words.add(new Word(marker, rise, scale, opacity << 24 | rgb));
        }
        state.setData(WORDS, words.isEmpty() ? null : List.copyOf(words));
    }

    private Marker anchor(String text, CameraRenderState camera) {
        var string = Component.literal(text).withStyle(FONT).getVisualOrderText();
        int width = Minecraft.getInstance().font.width(string);
        var random = ThreadLocalRandom.current();
        float distance = module.value(0), spread = module.value(2) / 100f;
        // Convert normalized viewport coordinates into view-space slopes using the actual FOV and aspect ratio.
        float halfWidth = 1 / Math.abs(camera.projectionMatrix.m00());
        float halfHeight = 1 / Math.abs(camera.projectionMatrix.m11());
        float center = Math.min(.76f, (float)Math.tan(Math.toRadians(module.value(1))) / halfHeight);
        double bestScore = -1;
        Marker best = null;
        for (int attempt = 0; attempt < 6; attempt++) {
            float depth = distance * random.nextFloat(.45f, 1f);
            float size = Math.min(.0032f * distance * module.value(3) / 100f,
                    1.45f * depth * halfWidth / Math.max(1, width));
            float marginX = Math.max(0, .92f - width * size / (2 * depth * halfWidth));
            float x = (random.nextFloat() * 2 - 1) * spread * marginX;
            float bottom = center - spread * (center + .82f), top = center + spread * (.82f - center);
            float y = bottom + random.nextFloat() * (top - bottom);
            var offset = new Vector3f(x * halfWidth, y * halfHeight, -1).mul(depth).rotate(camera.orientation);
            var ray = new Vec3(offset.x, offset.y, offset.z);
            var pos = camera.pos.add(ray);
            var hit = level.clip(new ClipContext(camera.pos, pos, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE,
                    Minecraft.getInstance().getCameraEntity()));
            double fraction = 1;
            if (hit.getType() == HitResult.Type.BLOCK) {
                fraction = Math.clamp((camera.pos.distanceTo(hit.getLocation()) - .25) / ray.length(), .01, 1);
                pos = camera.pos.add(ray.scale(fraction));
            }
            // Prefer a clear ray and some angular separation from words already on screen.
            double separation = 1;
            var direction = ray.normalize();
            for (var marker : markers.values()) {
                var existing = marker.position().subtract(camera.pos).normalize();
                separation = Math.min(separation, existing.distanceTo(direction));
            }
            double score = fraction + separation;
            if (score > bestScore) {
                best = new Marker(pos, string, width, size * (float)fraction);
                bestScore = score;
            }
            if (fraction == 1 && separation > .23) break;
        }
        return best;
    }

    private static void submit(LevelRenderContext context) {
        var words = context.levelState().getData(WORDS);
        if (words == null) return;
        var camera = context.levelState().cameraRenderState;
        var pose = context.poseStack();
        for (var word : words) {
            var marker = word.marker();
            pose.pushPose();
            pose.translate(marker.position().subtract(camera.pos).add(0, word.rise(), 0));
            pose.rotate(camera.orientation);
            pose.scale(word.scale(), -word.scale(), word.scale());
            context.submitNodeCollector().submitText(pose, -marker.width() / 2f, -4.5f, marker.text(), false,
                    Font.DisplayMode.NORMAL, 0xf000f0, word.color(), 0, 0);
            pose.popPose();
        }
    }
}
