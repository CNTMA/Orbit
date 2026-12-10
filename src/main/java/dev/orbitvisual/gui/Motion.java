package dev.orbitvisual.gui;

import net.minecraft.util.Mth;

final class Motion {
    private Motion() {}

    static float approach(float value, float target, float seconds, float rate) {
        float result = Mth.lerp((float) (1 - Math.exp(-seconds * rate)), value, target);
        return Math.abs(result - target) < 0.001f ? target : result;
    }

    static float ease(float fraction) {
        float t = Mth.clamp(fraction, 0, 1);
        return t * t * (3 - 2 * t);
    }

    static float out(float fraction) {
        float remaining = 1 - Mth.clamp(fraction, 0, 1);
        return 1 - remaining * remaining * remaining;
    }
}
