#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D Sampler0;
layout(location = 0) in vec2 localPos;
layout(location = 1) in vec4 tint;
layout(location = 0) out vec4 fragColor;

void main() {
    float mask = texture(Sampler0, vec2(localPos.x, -localPos.y) * 0.5 + 0.5).a;
    fragColor = vec4(mix(tint.rgb, vec3(1.0), 0.42 * mask * mask), mask * tint.a);
}
