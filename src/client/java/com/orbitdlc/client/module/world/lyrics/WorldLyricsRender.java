package com.orbitdlc.client.module.world.lyrics;

import com.mojang.math.Axis;
import com.orbitdlc.client.module.world.lyrics.WorldLyrics.Option;
import com.orbitdlc.client.module.world.lyrics.WorldLyrics.Setting;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3fc;

import java.util.HashMap;
import java.util.Map;
import java.util.SplittableRandom;

final class WorldLyricsRender {
    private static final int TEXT_ORDER = 20;
    private final WorldLyrics module;
    private final WorldLyricsGlyphs glyphs = new WorldLyricsGlyphs();
    private final Map<Integer, Flight> flights = new HashMap<>();
    private LrcLyrics current;
    private long lastPosition;
    private long lastFrame;

    record View(Vec3 origin, Vec3 forward, Vec3 right, Vec3 up) {}
    record Flight(Vec3 origin, Vec3 travel, Vec3 up, float roll, float pivot, float scale, double phase) {
        Vec3 position(double progress, double age) {
            return origin.add(travel.scale(progress)).add(up.scale(Math.sin(age * 1.7 + phase) * 0.09));
        }

        float angle(double progress) { return roll + pivot * (float) progress; }
    }

    WorldLyricsRender(WorldLyrics module) { this.module = module; }

    void clear() {
        flights.clear();
        current = null;
        lastPosition = lastFrame = 0;
    }

    void close() {
        clear();
        glyphs.close();
    }

    void submit(LevelRenderContext context) {
        var client = Minecraft.getInstance();
        if (!module.isEnabled() || client.player == null || client.level == null || client.gui.hud.isHidden()) return;
        long now = System.nanoTime();
        var frame = module.frame(now);
        if (frame == null) return;
        long position = frame.position();
        if (frame.lyrics() != current || position < lastPosition - 170
                || (lastFrame != 0 && position - lastPosition > (now - lastFrame) / 1_000_000 + 1000)) {
            clear();
            current = frame.lyrics();
        }
        lastPosition = position;
        lastFrame = now;
        int active = current.indexAt(position);
        if (active < 0) return;

        var camera = client.gameRenderer.mainCamera();
        var view = new View(context.levelState().cameraRenderState.pos, fromVector(camera.forwardVector()),
                fromVector(camera.leftVector()).scale(-1), fromVector(camera.upVector()));
        int first = Math.max(0, active - 2);
        flights.keySet().removeIf(index -> index < first || index > active);
        for (int index = first; index <= active; index++) {
            drawLine(context, frame, view, index, active);
        }
        if (module.has(Option.TITLE)) {
            var positionTitle = view.origin.add(view.forward.scale(module.value(Setting.DISTANCE) / 100.0))
                    .add(view.up.scale(2.1));
            draw(context, frame.title(), frame.title().length(), positionTitle, 0, 0.51f, 0.68, 0);
        }
    }

    private void drawLine(LevelRenderContext context, WorldLyrics.Frame frame, View view, int index, int active) {
        var line = current.line(index);
        if (line.text().isBlank()) return;
        long age = frame.position() - line.time();
        long becomesPrevious = index < current.size() - 1 ? current.line(index + 1).time() : line.time() + 4600;
        long hold = module.value(Setting.HOLD);
        double exit = 1;
        if (index < active) {
            if (hold == 0 || frame.position() - becomesPrevious >= hold) return;
            exit = 1 - ease(Math.clamp((frame.position() - becomesPrevious) / (double) hold, 0, 1));
        }
        long fade = module.value(Setting.FADE);
        double enter = fade == 0 ? 1 : ease(Math.clamp(age / (double) fade, 0, 1));
        if (enter * exit < 0.01) return;
        long seed = Integer.toUnsignedLong(frame.title().hashCode());
        var flight = module.has(Option.FOLLOW) ? flight(index, seed, view)
                : flights.computeIfAbsent(index, key -> flight(key, seed, view));
        double progress = Math.clamp(age / (double) Math.max(1600, becomesPrevious - line.time() + hold), 0, 1);
        double pulse = frame.pulse() * module.value(Setting.PULSE) / 100.0;
        int highlight = module.has(Option.KARAOKE) ? line.sungCharacters(frame.position()) : line.text().length();
        float scale = (float) (flight.scale * (0.92 + enter * 0.08 + pulse) * (index == active ? 1 : 0.96));
        draw(context, line.text(), highlight, flight.position(progress, age / 1000.0), flight.angle(progress),
                scale, enter * exit, pulse);
    }

    Flight flight(int line, long seed, View view) {
        var random = new SplittableRandom(seed * 0x9E3779B97F4A7C15L ^ (line + 1L) * 0xC24A912FAB613F59L);
        int column = Math.floorMod((int) seed + line * 2, 3) - 1;
        int row = ((seed + line) & 1) == 0 ? -1 : 1;
        double distance = Math.max(2.1, module.value(Setting.DISTANCE) / 100.0
                + (random.nextDouble() - 0.5) * module.value(Setting.DEPTH) / 100.0);
        double spanX = Math.min(module.value(Setting.SPREAD) / 100.0, distance * 1.02);
        double spanY = Math.min(module.value(Setting.VERTICAL_SPREAD) / 100.0, distance * 0.68);
        double x = module.value(Setting.HORIZONTAL) / 100.0
                + (column * 0.34 + random.nextDouble(-0.08, 0.08)) * spanX;
        double y = module.value(Setting.HEIGHT) / 100.0
                + (row * 0.34 + random.nextDouble(-0.09, 0.09)) * spanY;
        double side = random.nextDouble(0.42, 1) * module.value(Setting.DRIFT) / 100.0;
        if (x > 0 || (x == 0 && random.nextBoolean())) side = -side;
        double rise = random.nextDouble(0.62, 1.12) * module.value(Setting.RISE) / 100.0;
        var origin = view.origin.add(view.forward.scale(distance)).add(view.right.scale(x)).add(view.up.scale(y));
        var travel = view.right.scale(side).add(view.up.scale(rise)).add(view.forward.scale(random.nextDouble(-0.05, 0.13) * distance));
        float tilt = module.value(Setting.TILT);
        return new Flight(origin, travel, view.up, (float) (random.nextDouble(-0.85, 0.85) * tilt),
                (float) (random.nextDouble(-0.4, 0.4) * tilt),
                (float) (distance / (module.value(Setting.DISTANCE) / 100.0) * random.nextDouble(0.86, 1.05)),
                random.nextDouble(0, Math.TAU));
    }

    private void draw(LevelRenderContext context, String text, int highlight, Vec3 position, float roll,
                      float multiplier, double alpha, double pulse) {
        int opacity = Math.clamp((int) Math.round(255 * alpha * module.value(Setting.OPACITY) / 100.0), 0, 255);
        if (opacity <= 2 || text.isBlank()) return;
        var camera = context.levelState().cameraRenderState;
        var relative = position.subtract(camera.pos);
        var pose = context.poseStack();
        float size = 0.0091f * multiplier * module.value(Setting.SIZE) / 100f;
        int color = (opacity << 24) | (module.color() & 0xFFFFFF);
        int glow = module.has(Option.GLOW) ? Math.min(255, (int) (module.value(Setting.GLOW_STRENGTH) * (1 + pulse))) : 0;
        pose.pushPose();
        try {
            pose.translate(relative.x, relative.y, relative.z);
            pose.rotate(camera.orientation);
            if (roll != 0) pose.rotateDegrees(Axis.ZP, roll);
            pose.scale(size, -size, size);
            glyphs.submit(pose, context.submitNodeCollector().order(TEXT_ORDER), text, highlight, module.has(Option.BOLD),
                    module.value(Setting.WIDTH), module.value(Setting.GAP), color, glow,
                    module.value(Setting.GLOW_RADIUS), module.has(Option.THROUGH_WALLS));
        } finally {
            pose.popPose();
        }
    }

    private static Vec3 fromVector(Vector3fc vector) { return new Vec3(vector.x(), vector.y(), vector.z()); }

    private static double ease(double t) { return t * t * (3 - 2 * t); }
}
