package com.orbitdlc.client.module.movement;

import com.google.gson.JsonObject;
import com.orbitdlc.client.module.Category;
import com.orbitdlc.client.module.Module;
import com.orbitdlc.client.ui.ClickGui;
import com.orbitdlc.client.ui.ModuleSettings;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.world.phys.Vec3;

/**
 * Reduces the knockback you take from hits. The two sliders are how much of the push you still get
 * (0% = none, 100% = vanilla). Note: servers with GrimAC simulate the knockback themselves, so any
 * value below 100% is visible to it as a movement mismatch.
 */
public final class NoPush extends Module {
    public static final NoPush INSTANCE = new NoPush();

    private int horizontal = 0;
    private int vertical = 0;
    private Vec3 before;

    private NoPush() {
        super("no_push", Category.MOVEMENT);
    }

    @Override
    public String description() {
        return "Reduces the knockback you take from hits.";
    }

    /** Start of the motion packet handler: remember the speed we had before the push. */
    public void begin(ClientboundSetEntityMotionPacket packet) {
        before = null;
        Minecraft mc = Minecraft.getInstance();
        // The handler also runs once on the network thread: only react on the game thread.
        if (!isEnabled() || !mc.isSameThread() || mc.player == null || packet.id() != mc.player.getId()) {
            return;
        }
        before = mc.player.getDeltaMovement();
    }

    /** End of the handler: keep only the chosen part of the push. */
    public void end() {
        Minecraft mc = Minecraft.getInstance();
        if (before == null || mc.player == null) {
            return;
        }
        Vec3 pushed = mc.player.getDeltaMovement();
        double h = horizontal / 100.0;
        double v = vertical / 100.0;
        mc.player.setDeltaMovement(before.x + (pushed.x - before.x) * h,
                before.y + (pushed.y - before.y) * v,
                before.z + (pushed.z - before.z) * h);
        before = null;
    }

    @Override
    public JsonObject saveSettings() {
        JsonObject settings = super.saveSettings();
        settings.addProperty("horizontal", horizontal);
        settings.addProperty("vertical", vertical);
        return settings;
    }

    @Override
    public void loadSettings(JsonObject settings) {
        horizontal = settings.has("horizontal") ? Math.clamp(settings.get("horizontal").getAsInt(), 0, 100) : 0;
        vertical = settings.has("vertical") ? Math.clamp(settings.get("vertical").getAsInt(), 0, 100) : 0;
    }

    public ModuleSettings settings(ClickGui parent) {
        return new ModuleSettings("NoPush", parent) {
            @Override
            protected void init() {
                slider("Horizontal", "%", 0, 0, 100, () -> horizontal, value -> horizontal = value);
                slider("Vertical", "%", 24, 0, 100, () -> vertical, value -> vertical = value);
            }
        };
    }
}
