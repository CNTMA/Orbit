#version 330
#extension GL_ARB_separate_shader_objects : require
#include <minecraft:projection.glsl>

layout(std140) uniform SnowView { mat4 View; };
layout(location = 0) in vec3 Position;
layout(location = 1) in vec2 UV0;
layout(location = 2) in vec4 Color;
layout(location = 0) out vec2 localPos;
layout(location = 1) out vec4 flakeColor;

void main() {
    gl_Position = ProjMat * View * vec4(Position, 1.0);
    localPos = UV0;
    flakeColor = Color;
}
