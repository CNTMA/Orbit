package com.orbitdlc.client.module.util;

import net.minecraft.world.phys.Vec2;

public final class MoveUtil {
    private static int priority = Integer.MAX_VALUE;
    private static float targetYaw;
    private static boolean following = false;
    private static boolean stopRequested = false;

    private MoveUtil() {}

    public static void setFollowing(boolean b) {
        following = b;
    }

    public static void request(float yaw, int prio) {
        if (prio >= priority) return;
        priority = prio;
        targetYaw = yaw;
    }

    /**
     * Zeroes the movement input for the current tick. Used by Aura's "adaptive hit": the same
     * thing Delta does in its InputEvent - the player stops pushing the movement keys on the hit
     * tick instead of sliding past the target.
     */
    public static void requestStop() {
        stopRequested = true;
    }

    /**
     * Возвращает готовый вектор движения (x = стрейф, y = вперёд/назад).
     * Если коррекция не нужна, возвращает null.
     */
    public static Vec2 getCorrectedMovement() {
        if (stopRequested) {
            stopRequested = false;
            return new Vec2(0.0f, 0.0f);
        }
        if (following) {
            // Всегда идём вперёд. RotationManager повернёт тело к цели.
            // Никаких cos(-1) — никакого бега назад.
            return new Vec2(0.0f, 1.0f);
        }
        return null;
    }
}
