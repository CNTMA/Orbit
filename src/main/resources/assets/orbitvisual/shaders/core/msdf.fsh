#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D Sampler0;
layout(location = 0) in vec2 localPos;
layout(location = 1) in vec4 tint;
layout(location = 0) out vec4 fragColor;

void main() {
    vec3 rgb = texture(Sampler0, localPos).rgb;
    float median = max(min(rgb.r, rgb.g), min(max(rgb.r, rgb.g), rgb.b));
    vec2 unitRange = vec2(11.0) / vec2(textureSize(Sampler0, 0));
    vec2 screenTexSize = vec2(1.0) / max(fwidth(localPos), vec2(0.000001));
    float range = max(0.5 * dot(unitRange, screenTexSize), 1.0);
    float opacity = clamp((median - 0.5) * range + 0.5, 0.0, 1.0);
    fragColor = vec4(tint.rgb, tint.a * opacity);
}
