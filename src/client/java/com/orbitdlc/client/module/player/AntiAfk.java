package com.orbitdlc.client.module.player;

import com.google.gson.JsonObject;
import com.orbitdlc.client.module.Category;
import com.orbitdlc.client.module.Module;
import com.orbitdlc.client.ui.ClickGui;
import com.orbitdlc.client.ui.ModuleSettings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.component.SwingAnimation;

import java.util.List;
import java.util.Random;

/**
 * Keeps the player from being flagged as AFK: every N seconds (20 by default) it either jumps
 * or swings the main hand. The action is chosen in the settings.
 *
 * <p>The interval is jittered by a couple of seconds, so the activity does not land on the exact
 * same tick forever (that pattern is trivial for a server to recognise). When a jump is not
 * possible (in the air, in water, in a vehicle) it falls back to a swing.
 *
 * <p>In "Swing" mode the hand animation alone is local in 26.3 (the game no longer has a
 * standalone swing packet), so the module also turns the view by a fraction of a degree, snapped
 * to the mouse-sensitivity grid. Those rotations are real movement packets for the server and
 * look exactly like a tiny mouse twitch.
 */
public final class AntiAfk extends Module {
    public static final AntiAfk INSTANCE = new AntiAfk();

    private static final int MODE_JUMP = 0;
    private static final int MODE_SWING = 1;
    private static final List<String> MODES = List.of("Jump", "Swing");

    /** 0 = jump, 1 = swing. */
    private int mode = MODE_JUMP;
    /** Base interval between actions, in seconds. */
    private int intervalSeconds = 20;

    private final Random random = new Random();
    private int ticks = -1;

    private AntiAfk() {
        super("anti_afk", Category.PLAYER);
    }

    @Override
    public String description() {
        return "Performs a jump or a hand swing every 20 seconds so servers do not kick you for being AFK.";
    }

    /** Called from the client tick loop. */
    public void tick(Minecraft mc) {
        if (!isEnabled()) {
            ticks = -1;
            return;
        }
        LocalPlayer player = mc.player;
        if (player == null || player.isDeadOrDying() || player.isSpectator()) {
            ticks = -1;
            return;
        }
        if (ticks < 0) {
            ticks = nextDelay();
            return;
        }
        if (--ticks > 0) {
            return;
        }
        perform(mc, player);
        ticks = nextDelay();
    }

    private void perform(Minecraft mc, LocalPlayer player) {
        if (mode == MODE_JUMP && canJump(player)) {
            player.jumpFromGround();
            return;
        }
        player.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
        if (mode == MODE_SWING) {
            nudgeView(mc, player);
        }
    }

    private static boolean canJump(LocalPlayer player) {
        return player.onGround() && !player.isPassenger() && !player.isInWater()
                && !player.isInLava() && !player.onClimbable() && !player.isFallFlying();
    }

    /**
     * Turns the view by 0.5-2 degrees, snapped to the same grid the mouse produces, so the server
     * receives a normal rotation update instead of nothing at all.
     */
    private void nudgeView(Minecraft mc, LocalPlayer player) {
        double sensitivity = mc.options.sensitivity().get();
        float f = (float) (sensitivity * 0.6 + 0.2);
        float gcd = Math.max(f * f * f * 1.2F * 0.15F, 0.0001F);
        float wanted = 0.5F + random.nextFloat() * 1.5F;
        int steps = Math.max(1, Math.round(wanted / gcd));
        float delta = steps * gcd * (random.nextBoolean() ? 1F : -1F);
        player.setYRot(Mth.wrapDegrees(player.getYRot() + delta));
    }

    /** Base interval plus a small random offset, so the pattern is not perfectly periodic. */
    private int nextDelay() {
        int base = Math.max(1, intervalSeconds) * 20;
        return base + random.nextInt(61) - 30;
    }

    @Override
    protected void onEnable() {
        ticks = -1;
    }

    @Override
    protected void onDisable() {
        ticks = -1;
    }

    @Override
    public JsonObject saveSettings() {
        JsonObject settings = new JsonObject();
        settings.addProperty("mode", mode);
        settings.addProperty("intervalSeconds", intervalSeconds);
        return settings;
    }

    @Override
    public void loadSettings(JsonObject settings) {
        mode = settings.has("mode") ? Math.clamp(settings.get("mode").getAsInt(), MODE_JUMP, MODE_SWING) : MODE_JUMP;
        intervalSeconds = settings.has("intervalSeconds")
                ? Math.clamp(settings.get("intervalSeconds").getAsInt(), 5, 60)
                : 20;
    }

    public ModuleSettings settings(ClickGui parent) {
        return new ModuleSettings("Anti AFK", parent) {
            @Override
            protected void init() {
                int row = choicesAt(MODES, index -> mode == index, index -> mode = index, 0);
                slider("Interval", " s", Math.max(row + 4, 22), 5, 60,
                        () -> intervalSeconds, value -> intervalSeconds = value);
            }
        };
    }
}
