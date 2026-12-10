package com.orbitdlc.client.module.movement;

import com.google.gson.JsonObject;
import com.orbitdlc.client.module.Category;
import com.orbitdlc.client.module.Module;
import com.orbitdlc.client.ui.ClickGui;
import com.orbitdlc.client.ui.ModuleSettings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Player;

import java.util.Random;

/**
 * Small "legit" speed boost. Instead of pushing the player with extra velocity (which shows up as
 * a per-tick distance spike on every movement check) it scales the player's own movement speed
 * value, exactly like a Speed potion does. Vanilla movement code stays untouched, so the player
 * keeps the ordinary acceleration/friction curve, just a bit faster.
 *
 * <p>Anti-detection measures:
 * <ul>
 *   <li>boost is capped at 1.5x of the current (vanilla, sprint included) speed;</li>
 *   <li>the multiplier ramps up/down instead of snapping, so there is no sudden acceleration;</li>
 *   <li>in "legit" mode the boost pulses (a few rested ticks after every boost window) so the
 *       average speed stays close to vanilla;</li>
 *   <li>only plain forward ground movement is boosted: no water, no ladders, no elytra, no
 *       vehicles, no knockback while blocking/eating, no menus, no wall pushing.</li>
 * </ul>
 */
public final class Speed extends Module {
    public static final Speed INSTANCE = new Speed();

    private static final int MIN_PERCENT = 100;
    private static final int MAX_PERCENT = 150;

    /** Target speed in percent of the vanilla value (130 = 1.3x, 150 = 1.5x). */
    private int percent = 135;
    /** Pulse the boost and ramp it instead of a constant multiplier. */
    private boolean legit = true;
    /** Only boost while the player is actually sprinting. */
    private boolean sprintOnly = true;

    private final Random random = new Random();
    private float current = 1.0F;
    private boolean pulseActive;
    private int pulseTicks;

    private Speed() {
        super("speed", Category.MOVEMENT);
    }

    @Override
    public String description() {
        return "Slightly increases ground movement speed (1.3-1.5x) with a vanilla-like movement curve.";
    }

    /**
     * Called from {@code Player#getSpeed()} for every living entity. Only the local player is
     * affected and only while the module is enabled and its conditions are met.
     */
    public float applySpeed(Player player, float original) {
        if (!isEnabled() || !(player instanceof LocalPlayer local)) {
            return original;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player != local) {
            return original;
        }
        return original * current;
    }

    /** Per-tick state machine for the pulse/ramp. Registered on the client tick bus. */
    public void tick(Minecraft mc) {
        LocalPlayer player = mc.player;
        float target = 1.0F;

        if (isEnabled() && player != null && canBoost(mc, player)) {
            target = percent / 100.0F;
            if (legit) {
                // Small jitter, so the multiplier is never the exact same number every window.
                target += (random.nextFloat() - 0.5F) * 0.02F;
                if (--pulseTicks <= 0) {
                    pulseActive = !pulseActive;
                    // ~0.6-1.0s of boost, then a short rest window.
                    pulseTicks = pulseActive ? 12 + random.nextInt(9) : 3 + random.nextInt(4);
                }
                if (!pulseActive) {
                    target = 1.0F;
                }
            }
        } else {
            pulseActive = false;
            pulseTicks = 0;
        }

        // Ramp instead of an instant jump, so acceleration stays smooth for movement checks.
        float step = legit ? 0.025F : 0.1F;
        current = approach(current, target, step);
    }

    private boolean canBoost(Minecraft mc, LocalPlayer player) {
        if (mc.gui.screen() != null) {
            return false;
        }
        if (player.isSpectator() || player.getAbilities().flying || player.isPassenger() || player.isFallFlying()) {
            return false;
        }
        if (!player.onGround() || player.isInWater() || player.isInLava() || player.onClimbable()) {
            return false;
        }
        if (player.isUsingItem() || player.isShiftKeyDown() || player.horizontalCollision) {
            return false;
        }
        if (sprintOnly && !player.isSprinting()) {
            return false;
        }
        if (player.input == null || !player.input.hasForwardImpulse()) {
            return false;
        }
        // Sprinting already needs food; boosting on an empty stomach looks unnatural.
        return player.getFoodData().getFoodLevel() > 6;
    }

    private static float approach(float value, float target, float step) {
        if (value < target) {
            return Math.min(target, value + step);
        }
        return Math.max(target, value - step);
    }

    @Override
    protected void onEnable() {
        current = 1.0F;
        pulseActive = false;
        pulseTicks = 0;
    }

    @Override
    protected void onDisable() {
        current = 1.0F;
        pulseActive = false;
        pulseTicks = 0;
    }

    @Override
    public JsonObject saveSettings() {
        JsonObject settings = new JsonObject();
        settings.addProperty("percent", percent);
        settings.addProperty("legit", legit);
        settings.addProperty("sprintOnly", sprintOnly);
        return settings;
    }

    @Override
    public void loadSettings(JsonObject settings) {
        percent = settings.has("percent")
                ? Math.clamp(settings.get("percent").getAsInt(), MIN_PERCENT, MAX_PERCENT)
                : 135;
        legit = !settings.has("legit") || settings.get("legit").getAsBoolean();
        sprintOnly = !settings.has("sprintOnly") || settings.get("sprintOnly").getAsBoolean();
    }

    public ModuleSettings settings(ClickGui parent) {
        return new ModuleSettings("Speed", parent) {
            @Override
            protected void init() {
                slider("Speed", "%", 0, MIN_PERCENT, MAX_PERCENT, () -> percent, value -> percent = value);
                toggleAt("Legit", 24, () -> legit, () -> legit = !legit);
                toggleAt("Only sprinting", 48, () -> sprintOnly, () -> sprintOnly = !sprintOnly);
            }
        };
    }
}
