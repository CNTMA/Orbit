#version 330
#extension GL_ARB_separate_shader_objects : require
#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>

layout(location = 0) in vec3 Position;
layout(location = 1) in vec4 Color;
layout(location = 2) in vec2 UV0;
layout(location = 3) in ivec2 UV2;

layout(location = 0) out vec2 localPos;
layout(location = 1) flat out vec2 halfSize;
layout(location = 2) flat out vec4 tint;
layout(location = 3) flat out ivec2 shape;
layout(location = 4) noperspective out vec2 sceneUv;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    sceneUv = gl_Position.xy / gl_Position.w * 0.5 + 0.5;
    localPos = UV0;
    halfSize = abs(UV0);
    tint = Color * ColorModulator;
    shape = UV2;
}
