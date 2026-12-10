#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D Sampler0;
layout(location = 0) in vec2 localPos;
layout(location = 1) in vec4 tint;
layout(location = 0) out vec4 fragColor;

void main() {
    vec2 halfSize = vec2(0.5, 2.0 / 3.0);
    float radius = 20.0 / 300.0;
    vec2 edge = abs((2.0 * localPos - 1.0) * halfSize) - halfSize + radius;
    float sd = length(max(edge, 0.0)) + min(max(edge.x, edge.y), 0.0) - radius;
    float coverage = clamp(0.5 - sd / max(fwidth(sd), 0.0001), 0.0, 1.0);
    vec4 art = texture(Sampler0, localPos);
    art.rgb *= 1.0 - 0.36 * smoothstep(0.48, 0.97, localPos.y);
    fragColor = vec4(art.rgb, art.a * coverage) * tint;
}
