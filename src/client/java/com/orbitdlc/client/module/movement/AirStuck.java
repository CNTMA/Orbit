package com.orbitdlc.client.module.movement;

import com.google.gson.JsonObject;
import com.orbitdlc.client.module.Category;
import com.orbitdlc.client.module.Module;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import com.orbitdlc.client.module.util.InputLock;
import com.orbitdlc.client.ui.ClickGui;
import com.orbitdlc.client.ui.ModuleSettings;




/**
 * Freezes the player where they are, also in the air: no falling, no walking, no jumping.
 * You can still look around. Vanilla servers kick players who hover for more than 80 ticks
 * (4 seconds), so there is a time limit; 0 means no limit.
 */
public final class AirStuck extends Module {
    public static final AirStuck INSTANCE = new AirStuck();

    /** Time limit in seconds, 0 = unlimited. */
    private int limitSeconds = 3;

    private LocalPlayer owner;
    private int ticks;

    private AirStuck() {
        super("airstuck", Category.MOVEMENT);
    }

    @Override
    public String description() {
        return "Freezes you in place, also in the air.";
    }

    /** Call from the same tick loop as Freecam.tick(). */
    public void tick(Minecraft mc) {
        if (!isEnabled()) {
            return;
        }
        LocalPlayer player = mc.player;
        if (player == null || !player.isAlive() || (owner != null && owner != player)) {
            setEnabled(false);
            return;
        }
        if (owner == null) {
            start(player); // enabled before the world was loaded
        }
        if (limitSeconds > 0 && ++ticks >= limitSeconds * 20) {
            setEnabled(false);
            return;
        }
        // Gravity and leftover speed must not move the player.
        player.setDeltaMovement(0.0, 0.0, 0.0);
    }

    private void start(LocalPlayer player) {
        InputLock.acquire(player);
        owner = player;
        ticks = 0;
    }

    @Override
    protected void onEnable() {
        ticks = 0;
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null) {
            start(player);
        }
    }

    @Override
    protected void onDisable() {
        LocalPlayer player = Minecraft.getInstance().player;
        if (owner != null && player == owner) {
            InputLock.release(owner);
        }
        owner = null;
    }

    @Override
    public JsonObject saveSettings() {
        JsonObject settings = new JsonObject();
        settings.addProperty("limitSeconds", limitSeconds);
        return settings;
    }

    @Override
    public void loadSettings(JsonObject settings) {
        limitSeconds = settings.has("limitSeconds") ? Math.clamp(settings.get("limitSeconds").getAsInt(), 0, 10) : 3;
    }

    public ModuleSettings settings(ClickGui parent) {
        return new ModuleSettings("Air Stuck", parent) {
            @Override
            protected void init() {
                slider("Time limit (0 = off)", " s", 0, 0, 10, () -> limitSeconds, value -> limitSeconds = value);
            }
        };
    }
}
