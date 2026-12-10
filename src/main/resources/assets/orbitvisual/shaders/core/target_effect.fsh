#version 330
#extension GL_ARB_separate_shader_objects : require

layout(location = 0) in vec2 localPos;
layout(location = 1) in vec4 tint;
layout(location = 0) out vec4 fragColor;

void main() {
    float shape = floor((localPos.x + 1.5) * 0.25);
    vec2 p = vec2(localPos.x - 4.0 * shape, localPos.y);
    vec3 rgb = tint.rgb;
    float alpha = tint.a;
    float r2 = dot(p, p);
    if (shape == 1.0 || shape == 5.0) {
        bool soul = p.y > 1.5;
        float v = soul ? p.y - 2.0 : p.y;
        float life = shape == 5.0 ? 1.0 : v;
        float d = shape == 5.0 ? length(vec2(p.x, v)) : abs(p.x);
        float d2 = d * d;
        float halo = 0.66 * exp(-3.75 * d2) + 0.34 * exp(-1.85 * d2);
        float envelope = halo * (1.0 - smoothstep(0.70, 1.0, d));
        float heat = soul ? 0.08 + 0.80 * smoothstep(0.65, 1.0, life)
                          : 0.14 + 0.84 * smoothstep(0.15, 0.61, life);
        vec3 hot = mix(rgb, vec3(1.0), soul ? 0.76 : 0.94);
        float core = exp(-7.3 * d2) * heat;
        rgb = mix(pow(rgb, vec3(1.16)), hot, core);
        alpha *= envelope * smoothstep(0.0, soul ? 0.71 : 0.54, life);
    } else if (shape == 2.0) {
        alpha *= max(0.0, exp(-3.8 * r2) - 0.023);
    } else if (shape == 3.0) {
        // Opaque sphere within an explicitly feathered aura.
        vec2 q = p / 0.66;
        float z = sqrt(max(0.0, 1.0 - dot(q, q)));
        float sphere = (1.0 - smoothstep(0.625, 0.665, sqrt(r2)));
        float diffuse = max(dot(vec3(q, z), vec3(-0.49, 0.58, 0.65)), 0.0);
        float reflection = exp(-22.0 * dot(q - vec2(-0.35,0.42), q - vec2(-0.35,0.42)));
        vec3 surface = rgb * (0.38 + 0.76 * diffuse);
        surface = mix(surface, vec3(1.0), 0.76 * reflection + 0.14 * pow(1.0 - z, 3.0));
        rgb = mix(rgb, surface, sphere);
        alpha *= max(sphere, 0.72 * (1.0 - smoothstep(0.57, 1.0, sqrt(r2))));
    }
    fragColor = vec4(rgb, clamp(alpha, 0.0, 1.0));
}
