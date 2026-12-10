#version 330
#extension GL_ARB_separate_shader_objects : require

layout(location = 0) in vec2 localPos;
layout(location = 1) in vec4 tint;
layout(location = 0) out vec4 fragColor;

void main() {
    float r = length(localPos);
    float glow = (exp(-r * r * 4.5) - 0.011) * (1.0 - smoothstep(0.7, 1.0, r));
    fragColor = vec4(tint.rgb, tint.a * max(0.0, glow));
}
