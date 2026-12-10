#version 330
#extension GL_ARB_separate_shader_objects : require

layout(location = 0) in vec2 localPos;
layout(location = 1) in vec4 tint;
layout(location = 2) flat in vec2 halfSize;
layout(location = 0) out vec4 fragColor;

void main() {
    vec2 extent = halfSize;
    float r = min(1.0, min(extent.x, extent.y));
    vec2 q = abs(localPos) - extent + r;
    float sd = length(max(q, vec2(0.0))) + min(max(q.x, q.y), 0.0) - r;
    float coverage = clamp(0.5 - sd / max(fwidth(sd), 0.0001), 0.0, 1.0);
    fragColor = vec4(tint.rgb, tint.a * coverage);
}
