package dev.orbitvisual.gui;

import dev.orbitvisual.OrbitVisual;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;

/** The pointer follows the transform of the last extracted frame, including between frames. */
public final class ScreenMotion {
    public record Frame(float x, float y, float scale) {
        public double localX(double displayX) { return (displayX - x) / scale; }
        public double localY(double displayY) { return (displayY - y) / scale; }
    }

    public static final Frame STILL = new Frame(0, 0, 1);
    private static Screen current;
    private static long firstFrame;
    private static Frame presented = STILL;
    private static boolean extracting;

    private ScreenMotion() {}

    public static void changed(Screen screen) {
        current = screen;
        firstFrame = 0;
        presented = STILL;
    }

    public static Frame begin(Screen screen) {
        if (screen != current) changed(screen);
        var module = OrbitVisual.animations();
        if (module == null || !module.enabled() || !module.screens() || module.strength() <= 0 ||
                screen instanceof ClickGui || screen instanceof HudStudioScreen ||
                screen instanceof TitleScreen && !Minecraft.getInstance().isDemo()) {
            firstFrame = -1;
            return presented = STILL;
        }
        if (firstFrame < 0) return STILL;
        long now = System.nanoTime();
        if (firstFrame == 0) firstFrame = now;
        float progress = (now - firstFrame) / (module.durationMs() * 1_000_000f);
        if (progress >= 1) {
            firstFrame = -1;
            return presented = STILL;
        }
        float tail = 1 - progress;
        float strength = module.strength();
        float ease = tail * tail * tail * strength;
        float scale = 1;
        float offset = 0;
        switch (module.style()) {
            case GLIDE -> offset = Math.min(20f, screen.height * .075f) * ease;
            case ZOOM -> scale = 1 - .13f * ease;
            case SPRING -> {
                float spring = tail * tail * (float)Math.cos(progress * Math.PI * 2.45) * strength;
                scale = 1 - .09f * spring;
                offset = 10 * spring;
            }
        }
        extracting = true;
        return presented = new Frame(screen.width * (1 - scale) / 2, screen.height * (1 - scale) / 2 + offset, scale);
    }

    public static boolean extracting() { return extracting; }
    public static void end() { extracting = false; }

    public static Frame displayed() {
        return presented;
    }
}
