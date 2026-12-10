#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>

layout(location = 0) in vec3 Position;
layout(location = 1) in vec2 UV0;
layout(location = 2) in vec4 Color;

layout(location = 0) out vec2 localPos;
layout(location = 1) out vec4 tint;
layout(location = 2) flat out vec2 halfSize;
layout(location = 3) out vec2 screenUv;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    localPos = UV0;
    tint = Color * ColorModulator;
    halfSize = abs(UV0);
    screenUv = gl_Position.xy * 0.5 + 0.5;
}
