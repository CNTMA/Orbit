#version 330
#extension GL_ARB_separate_shader_objects : require

layout(location = 0) in vec2 ParticleUV;
layout(location = 1) flat in vec4 Appearance;
layout(location = 0) out vec4 fragColor;

void main() {
    vec2 uv = ParticleUV;
    float alpha;
    vec3 color;
    float light = Appearance.y;
    float random = Appearance.w;
    if (Appearance.z < 0.5) {
        float core = exp(-uv.x * uv.x * 5.8);
        float taper = smoothstep(-1.0, -0.52, uv.y) * (1.0 - smoothstep(0.15, 1.0, uv.y));
        alpha = core * taper * mix(0.37, 0.73, random);
        color = mix(vec3(0.40, 0.49, 0.62), vec3(0.77, 0.86, 0.97), light);
    } else {
        float radius = length(uv);
        float angle = atan(uv.y, uv.x) + random * 19.75;
        float outline = 0.70 + 0.13 * cos(angle * 3.0 + 0.6) + 0.16 * cos(angle * 5.0);
        float silhouette = 1.0 - smoothstep(outline * 0.35, outline, radius);
        alpha = max(silhouette, 0.51 * exp(-radius * radius * 6.0)) * mix(0.52, 0.94, random);
        color = mix(vec3(0.57, 0.68, 0.85), vec3(0.94, 0.97, 1.0), light);
    }
    float opacity = alpha * Appearance.x;
    if (opacity < 0.005) discard;
    fragColor = vec4(color, opacity);
}
