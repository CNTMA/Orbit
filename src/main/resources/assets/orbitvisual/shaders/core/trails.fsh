#version 330
#extension GL_ARB_separate_shader_objects : require

layout(location = 0) in vec2 localPos;
layout(location = 1) in vec4 tint;
layout(location = 0) out vec4 fragColor;

void main() {
    vec3 rgb = tint.rgb;
    float alpha;
    if (localPos.x < 2.0) {
        float u = localPos.x;
        float width = abs(u);
        float glow = exp(-3.8 * width * width);
        float satin = 1.0 - smoothstep(0.35, 0.63, width);
        float thread = exp(-28.0 * abs(u + 0.12 + 0.12 * sin(localPos.y * 3.14159)));
        float rim = exp(-32.0 * abs(u - 0.43));
        rgb = mix(rgb * (0.77 + 0.23 * glow), vec3(1.0), 0.28 * satin + 0.58 * thread + 0.5 * rim);
        alpha = (0.42 * glow + 0.55 * satin + 0.23 * rim) * (1.0 - smoothstep(0.72, 1.0, width));
    } else {
        bool five = localPos.x > 6.0;
        vec2 p = vec2(localPos.x - (five ? 8.0 : 4.0), localPos.y);
        float r = length(p);
        float sector = 3.141593 / (five ? 5.0 : 4.0);
        float angle = abs(mod(atan(p.x, p.y) + sector, sector * 2.0) - sector);
        float inner = five ? 0.31 : 0.15;
        float edge = 0.8 * inner * sin(sector) / (inner * sin(sector - angle) + 0.8 * sin(angle));
        float aa = clamp(fwidth(r - edge), 0.012, 0.16);
        float star = 1.0 - smoothstep(-aa, aa, r - edge);
        float halo = exp(-4.7 * r * r) * (1.0 - smoothstep(0.78, 1.0, r));
        rgb = mix(rgb, vec3(1.0), star * (0.50 + 0.46 * exp(-6.0 * r * r)));
        alpha = max(star, 0.42 * halo);
    }
    fragColor = vec4(rgb, tint.a * clamp(alpha, 0.0, 1.0));
}
