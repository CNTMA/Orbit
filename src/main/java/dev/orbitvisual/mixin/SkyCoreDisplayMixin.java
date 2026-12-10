package dev.orbitvisual.mixin;

import org.lwjgl.sdl.SDLVideo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import sky.core.Optimization;

@Mixin(value = Optimization.class, remap = false)
abstract class SkyCoreDisplayMixin {
    /**
     * @author OrbitVisual
     * @reason Minecraft 26.3 exposes the primary monitor through SDL instead of GLFW.
     */
    @Overwrite(remap = false)
    public static int detectMonitorHz() {
        try {
            int display = SDLVideo.SDL_GetPrimaryDisplay();
            var mode = display == 0 ? null : SDLVideo.SDL_GetCurrentDisplayMode(display);
            if (mode != null) {
                int hz = mode.refresh_rate_numerator() > 0 && mode.refresh_rate_denominator() > 0
                        ? (int) Math.round((double) mode.refresh_rate_numerator() / mode.refresh_rate_denominator())
                        : Math.round(mode.refresh_rate());
                if (hz > 0) return hz;
            }
        } catch (RuntimeException | LinkageError unavailable) {
            // The original uses 60 Hz when a video mode cannot be read.
        }
        return 60;
    }
}
