package dev.orbitvisual.module;

import dev.orbitvisual.OrbitVisual;
import net.minecraft.client.multiplayer.ClientLevel;

public final class AmbienceView {
    private record View(AmbienceModule ambience, AmbienceModule.Weather weather) {}

    private static final ThreadLocal<View> CURRENT = new ThreadLocal<>();

    private AmbienceView() {}

    public static AmbienceModule active() {
        View view = CURRENT.get();
        return view == null ? null : view.ambience;
    }

    public static AmbienceModule.Weather weather() {
        View view = CURRENT.get();
        return view == null ? AmbienceModule.Weather.WORLD : view.weather;
    }

    public static void render(ClientLevel level, Runnable action) {
        AmbienceModule module = OrbitVisual.ambience();
        if (module != null && !module.enabled()) module = null;
        RainModule rain = OrbitVisual.rain();
        var weather = module == null ? AmbienceModule.Weather.WORLD : module.weather();
        if (rain != null && rain.enabled() && rain.forceRain() && weather != AmbienceModule.Weather.THUNDER) {
            weather = AmbienceModule.Weather.RAIN;
        }
        if (CURRENT.get() != null || level == null || (module == null || !module.overrideTime()) && weather == AmbienceModule.Weather.WORLD) {
            action.run();
            return;
        }

        // Discard cached attribute samples on both sides of the visual override.
        var attributes = level.environmentAttributes();
        attributes.invalidateTickCache();
        CURRENT.set(new View(module, weather));
        try {
            action.run();
        } finally {
            CURRENT.remove();
            attributes.invalidateTickCache();
        }
    }
}
