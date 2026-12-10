#version 330
#extension GL_ARB_separate_shader_objects : require
#include <orbitvisual:ft_prediction.glsl>

layout(location = 0) in vec2 localXZ;
layout(location = 0) out vec4 fragColor;

void main() {
    float r = CenterRadius.w;
    vec2 p = abs(localXZ);
    if (MotionGlow.z > 0.5) {
        float distanceXZ = length(localXZ);
        float band = abs(distanceXZ - r);
        float aa = max(fwidth(distanceXZ), 0.003);
        float rim = 1.0 - smoothstep(0.024, 0.047 + aa, band);
        float angle = atan(localXZ.y, localXZ.x + 0.00001);
        float glint = pow(0.5 + 0.5 * cos(3.0 * angle - 6.2831853 * MotionGlow.x), 5.0);
        float wave = abs(distanceXZ - r * MotionGlow.x);
        float ripple = exp(-7.0 * wave) * sin(3.1415927 * MotionGlow.x);
        float ticks = smoothstep(0.72, 0.95, cos(32.0 * angle)) * (1.0 - smoothstep(0.06, 0.16 + aa, abs(band - 0.20)));
        float center = 1.0 - smoothstep(0.045, 0.11 + aa, abs(distanceXZ - 0.19));
        float alpha = max(center, rim * (0.78 + 0.22 * glint)) + 0.26 * ticks
                    + 0.48 * exp(-12.0 * band) * MotionGlow.y + 0.22 * ripple;
        fragColor = vec4(mix(ColorOpacity.rgb, vec3(0.97,1.0,1.0), rim * (0.28 + 0.55 * glint)),
                         clamp(alpha, 0.0, 1.0) * ColorOpacity.a);
        return;
    }
    float shell = max(p.x, p.y);
    float edge = abs(shell - r);
    float aa = max(fwidth(shell), 0.002);
    float inside = 1.0 - smoothstep(r - aa, r + aa, shell);

    float rim = 1.0 - smoothstep(0.018, 0.026 + aa, edge);
    float corner = smoothstep(r - 0.55, r - 0.10, min(p.x, p.y));
    float brackets = corner * (1.0 - smoothstep(0.012, 0.024 + aa, abs(shell - (r - 0.115))));
    float halo = exp(-14.0 * edge) * MotionGlow.y;
    // Perimeter distance from the lower left, continuously clockwise through all four corners.
    float along = p.x > p.y ? (localXZ.x > 0.0 ? 3.0*r + localXZ.y : 7.0*r - localXZ.y)
                            : (localXZ.y > 0.0 ? 5.0*r - localXZ.x : r + localXZ.x);
    float trail = pow(fract(along / (4.0*r) - MotionGlow.x), 5.0);
    vec2 cells = abs(fract(localXZ) - 0.5);
    vec2 cellAA = max(fwidth(localXZ), vec2(0.002));
    vec2 grid = 1.0 - smoothstep(vec2(0.006), vec2(0.014) + cellAA, cells);
    float wave = pow(max(0.0, cos(6.2831853 * (shell / r - MotionGlow.x))), 14.0);

    float core = max(rim * (0.73 + 0.27 * trail), brackets);
    float alpha = max(core, halo * (0.40 + 0.42 * trail))
                + inside * (0.035 + 0.09 * max(grid.x, grid.y) + 0.10 * wave);
    vec3 color = mix(ColorOpacity.rgb, vec3(0.94, 1.0, 1.0), core * (0.28 + 0.62 * max(trail, corner)));
    fragColor = vec4(color, clamp(alpha, 0.0, 1.0) * ColorOpacity.a);
}
