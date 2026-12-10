#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D Sampler0;
layout(location = 0) in vec2 localPos;
layout(location = 1) in vec4 tint;
layout(location = 0) out vec4 fragColor;

void main() {
    vec2 face = clamp(localPos, 0.0, 0.99999) * 8.0;
    vec4 skin = texture(Sampler0, (face + vec2(8.0, 8.0)) / 64.0);
    vec4 hat = texture(Sampler0, (face + vec2(40.0, 8.0)) / 64.0);
#ifdef ROUNDED_SQUARE
    vec2 q = abs(localPos - 0.5) - vec2(0.37);
    float sd = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - 0.13;
#else
    float sd = length(localPos - 0.5) - 0.48;
#endif
    float alpha = clamp(0.5 - sd / max(fwidth(sd), 0.0001), 0.0, 1.0);
    fragColor = vec4(mix(skin.rgb, hat.rgb, hat.a), alpha) * tint;
}
