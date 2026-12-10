#version 330
#extension GL_ARB_separate_shader_objects : require
#include <minecraft:projection.glsl>

layout(location = 0) in vec3 Position;
layout(location = 1) in vec2 UV0;
layout(location = 2) in vec4 Color;
layout(location = 0) out vec2 p;
layout(location = 1) flat out vec4 effect;

void main() {
    gl_Position = ProjMat * vec4(Position, 1.0);
    if (Color.a > .5) gl_Position.z = gl_Position.w * .99999;
    float layer = floor(UV0.x * .25 + .5);
    p = vec2(UV0.x - 4.0 * layer, UV0.y);
    effect = vec4(Color.r, Color.g, floor(Color.b * 255.0 + .5), layer);
}
