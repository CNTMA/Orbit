package com.orbitdlc.client.module.misc;

import com.orbitdlc.client.module.Category;
import com.orbitdlc.client.module.Module;
import com.orbitdlc.client.ui.OrbitTheme;

public final class Theme extends Module {
    public static final Theme INSTANCE = new Theme();

    private Theme() {
        super("theme", Category.VISUALS);
    }

    @Override
    public String description() {
        return "Use the active theme color for visual effects and HUD accents.";
    }

    public static int color(int fallback) {
        return INSTANCE.isEnabled() ? OrbitTheme.accent() : fallback;
    }
}
