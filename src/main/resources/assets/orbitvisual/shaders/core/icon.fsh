#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D Sampler0;
layout(location = 0) in vec2 localPos;
layout(location = 1) in vec4 tint;
layout(location = 0) out vec4 fragColor;

void main() {
    fragColor = vec4(tint.rgb, tint.a * texture(Sampler0, localPos).a);
}
