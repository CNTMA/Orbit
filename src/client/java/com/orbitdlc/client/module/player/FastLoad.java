package com.orbitdlc.client.module.player;

import com.orbitdlc.client.module.Category;
import com.orbitdlc.client.module.Module;
import net.minecraft.client.Minecraft;
import com.orbitdlc.client.ui.ClickGui;
import com.orbitdlc.client.ui.ModuleSettings;


public final class FastLoad extends Module {
    public static final FastLoad INSTANCE = new FastLoad();

    // Флаг для Mixin'а
    public static boolean skipLoadingOverlay = false;

    private FastLoad() {
        super("fast_load", Category.UTILITIES);
    }

    @Override
    public String description() {
        return "Ускоряет загрузку мира, пропуская экран загрузки.";
    }

    @Override
    protected void onEnable() {
        skipLoadingOverlay = true;
    }

    @Override
    protected void onDisable() {
        skipLoadingOverlay = false;
    }

    public void tick(Minecraft mc) {
        if (!isEnabled() || mc.player == null) return;
    }

    public ModuleSettings settings(ClickGui parent) {
        return new ModuleSettings("Fast Load", parent) {
            @Override
            protected void init() {
                // Настроек нет, но метод нужен для работы правого клика в ClickGui
            }
        };
    }
}