layout(std140) uniform JumpSurface {
    vec4 JumpOriginRadius[4];
    vec4 JumpOpacity;
    vec4 JumpShape; // Width and vertical reach in blocks, glow, wave count.
    vec4 JumpTint;  // RGB, number of crests.
};

vec3 jumpWave(vec3 surface, vec3 point) {
    float width = JumpShape.x;
    float relief = JumpShape.y;
    float glow = JumpShape.z;
    int echoes = int(JumpTint.w);
    float spacing = max(0.30, width * 1.48);
    float aa = clamp(0.55 * max(length(dFdx(point)), length(dFdy(point))), 0.005, 0.20);
    vec4 light = vec4(0.0); // Crest, coloured shoulder, scattered light, inner slope.

    for (int i = 0; i < int(JumpShape.w); ++i) {
        vec3 delta = point - JumpOriginRadius[i].xyz;
        float radius = JumpOriginRadius[i].w;
        float height = abs(delta.y);
        float extent = radius + width * 1.55 + aa;
        if (height >= relief || max(abs(delta.x), abs(delta.z)) > extent) continue;

        // The extra distance on inclines sends the crest up a wall and delays its arrival on a ledge.
        float front = length(delta) + 0.64 * height - radius;
        if (front > width * 1.55 + aa || front < -spacing * float(echoes - 1) - width * 1.55 - aa) continue;
        float opacity = JumpOpacity[i] * (1.0 - smoothstep(relief * 0.64, relief, height));
        float gain = opacity;
        for (int j = 0; j < echoes; ++j) {
            float offset = float(j) * spacing;
            if (radius < offset) break;
            float d = front + offset;
            float band = abs(d);
            float ridge = 1.0 - smoothstep(max(0.0, width * 0.065 - aa), width * 0.23 + aa, band);
            float shoulder = 1.0 - smoothstep(width * 0.08, width * 0.57 + aa, abs(d + width * 0.09));
            float scatter = 1.0 - smoothstep(width * 0.21, width * 1.47 + aa, band);
            float slope = 1.0 - smoothstep(0.0, width * 0.36 + aa, abs(d + width * 0.57));
            light = max(light, gain * vec4(ridge, shoulder, scatter * scatter, slope));
            gain *= 0.46;
        }
    }

    float grain = dot(surface, vec3(0.2126, 0.7152, 0.0722));
    vec3 tint = JumpTint.rgb;
    vec3 base = surface * (1.0 - light.w * 0.27);
    base = mix(base, tint * (0.50 + 0.50 * grain), light.y * 0.74);
    vec3 glint = mix(tint, vec3(1.0), 0.32 + 0.35 * glow);
    base = mix(base, glint * (0.90 + 0.10 * grain), light.x * 0.90);
    return base + glow * light.z * (1.0 - base) * (tint * 0.30 + vec3(0.018));
}
