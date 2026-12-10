#version 330
#extension GL_ARB_separate_shader_objects : require

layout(location = 0) in vec2 localPos;
layout(location = 1) in vec4 tint;
layout(location = 0) out vec4 fragColor;

void main() {
    if (localPos.x > 1.5) {
        vec2 p = vec2(localPos.x - 3.0, localPos.y);
        float distance = length(p);
        float edge = min(0.24, max(fwidth(distance), 0.035));
        float ring = 1.0 - smoothstep(edge, edge + 0.12, abs(distance - 0.74));
        float breakup = 0.77 + 0.23 * sin(13.0 * atan(p.y, p.x));
        fragColor = vec4(tint.rgb, tint.a * ring * breakup);
    } else {
        float head = smoothstep(0.32, 0.96, localPos.y);
        float core = exp(-localPos.x * localPos.x * mix(9.0, 4.0, head));
        float taper = smoothstep(0.0, 0.22, localPos.y) * (1.0 - smoothstep(0.94, 1.0, localPos.y));
        vec3 highlight = tint.rgb + (1.0 - tint.rgb) * head * 0.17;
        fragColor = vec4(highlight, tint.a * core * taper * mix(0.45, 1.0, head));
    }
}
