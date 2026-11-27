package com.orbitdlc.client.module.movement;

import com.google.gson.JsonObject;
import com.orbitdlc.client.module.Category;
import com.orbitdlc.client.module.Module;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import com.orbitdlc.client.ui.ClickGui;
import com.orbitdlc.client.ui.ModuleSettings;




/**
 * Flight by setting the player's motion every tick. WASD moves horizontally in the direction
 * you look (yaw), Space goes up and Shift goes down. "Anti kick" makes the player sink a tiny
 * bit every 40 ticks: vanilla servers kick players who hover for more than 80 ticks.
 */
public final class Fly extends Module {
    public static final Fly INSTANCE = new Fly();

    /** Speed in percent: 100 = 1 block per tick. */
    private int speed = 50;
    private boolean antiKick = true;
    private int ticks;

    private Fly() {
        super("fly", Category.MOVEMENT);
    }

    @Override
    public String description() {
        return "Fly with WASD, Space (up) and Shift (down).";
    }

    /** Call from the same tick loop as Freecam.tick(). */
    public void tick(Minecraft mc) {
        if (!isEnabled()) {
            return;
        }
        LocalPlayer player = mc.player;
        if (player == null) {
            return;
        }
        // Do not fight with other movement: freecam, elytra, vehicles, real creative flight.
        if (Freecam.INSTANCE.isActive() || AirStuck.INSTANCE.isEnabled() || player.isFallFlying() || player.isPassenger()
                || player.getAbilities().flying) {
            return;
        }

        double forward = (mc.options.keyUp.isDown() ? 1 : 0) - (mc.options.keyDown.isDown() ? 1 : 0);
        double strafe = (mc.options.keyRight.isDown() ? 1 : 0) - (mc.options.keyLeft.isDown() ? 1 : 0);
        double vertical = (mc.options.keyJump.isDown() ? 1 : 0) - (mc.options.keyShift.isDown() ? 1 : 0);

        double yaw = Math.toRadians(player.getYRot());
        double dx = -Math.sin(yaw) * forward - Math.cos(yaw) * strafe;
        double dz = Math.cos(yaw) * forward - Math.sin(yaw) * strafe;
        double length = Math.sqrt(dx * dx + dz * dz);
        if (length > 1.0) {
            dx /= length;
            dz /= length;
        }

        double blocks = speed / 100.0;
        double dy = vertical * blocks;

        // Anti kick: one small drop (more than 0.03125) resets the server's "floating" counter.
        if (antiKick && ++ticks >= 40) {
            ticks = 0;
            dy = -0.04;
        }

        player.setDeltaMovement(dx * blocks, dy, dz * blocks);
    }

    @Override
    protected void onEnable() {
        ticks = 0;
    }

    @Override
    public JsonObject saveSettings() {
        JsonObject settings = new JsonObject();
        settings.addProperty("speed", speed);
        settings.addProperty("antiKick", antiKick);
        return settings;
    }

    @Override
    public void loadSettings(JsonObject settings) {
        speed = settings.has("speed") ? Math.clamp(settings.get("speed").getAsInt(), 10, 200) : 50;
        antiKick = !settings.has("antiKick") || settings.get("antiKick").getAsBoolean();
    }

    public ModuleSettings settings(ClickGui parent) {
        return new ModuleSettings("Fly", parent) {
            @Override
            protected void init() {
                slider("Speed", "%", 0, 10, 200, () -> speed, value -> speed = value);
                toggleAt("Anti kick", 24, () -> antiKick, () -> antiKick = !antiKick);
            }
        };
    }
}
