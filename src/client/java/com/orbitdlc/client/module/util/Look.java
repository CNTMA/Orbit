package com.orbitdlc.client.module.util;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec2;

/**
 * "Free look" state for silent rotations (port of Delta's {@code Look}).
 *
 * <p>While {@link #isActive() active} the camera keeps the angles the player moves with the mouse
 * ({@link #yaw()}/{@link #pitch()}), while the body rotation is driven by the aura. The mouse no
 * longer turns the body - {@code EntityTurnMixin} redirects it here - and the camera renders the
 * free look angles - {@code EntityViewMixin} returns them instead of the body angles.
 *
 * <p>That is what makes the aim silent: the server only sees the smooth body rotation, the player
 * keeps a normal, unchanged camera.
 */
public final class Look {
    private static float yaw;
    private static float pitch;
    private static boolean active;

    private Look() {}

    public static boolean isActive() {
        return active;
    }

    /**
     * Turns silent rotation on or off. On enable the current camera angles are captured; on
     * disable the body is snapped back to the free look angles, so the camera does not jump.
     */
    public static void setActive(boolean state) {
        if (active == state) {
            return;
        }
        var player = Minecraft.getInstance().player;
        if (player != null) {
            if (state) {
                yaw = player.getYRot();
                pitch = player.getXRot();
            } else {
                player.setYRot(yaw);
                player.setXRot(pitch);
            }
        }
        active = state;
    }

    /** Mouse movement while silent rotation is active. Same 0.15 scaling as {@code Entity.turn}. */
    public static void addMouse(float deltaYaw, float deltaPitch) {
        yaw = Mth.wrapDegrees(yaw + deltaYaw);
        pitch = Mth.clamp(pitch + deltaPitch, -89.0F, 89.0F);
    }

    public static float yaw() {
        return yaw;
    }

    public static float pitch() {
        return pitch;
    }

    public static void set(float y, float p) {
        yaw = Mth.wrapDegrees(y);
        pitch = Mth.clamp(p, -89.0F, 89.0F);
    }

    /**
     * Rotates the WASD vector so movement stays camera-relative while the body is turned towards
     * the target. The body applies its own yaw to the input, so the camera direction is converted
     * into the body frame: {@code input' = R(lookYaw - bodyYaw) * input}.
     */
    public static Vec2 rotateInput(Vec2 input) {
        var player = Minecraft.getInstance().player;
        if (player == null || input == null || (input.x == 0.0F && input.y == 0.0F)) {
            return input;
        }
        float phi = Mth.wrapDegrees(yaw - player.getYRot());
        if (Math.abs(phi) < 1.0E-3F) {
            return input;
        }
        float rad = phi * Mth.DEG_TO_RAD;
        float cos = Mth.cos(rad);
        float sin = Mth.sin(rad);
        return new Vec2(input.x * cos - input.y * sin, input.x * sin + input.y * cos);
    }
}
