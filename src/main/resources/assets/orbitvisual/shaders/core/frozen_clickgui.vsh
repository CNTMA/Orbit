#version 330
#extension GL_ARB_separate_shader_objects : require
#include <minecraft:projection.glsl>

layout(std140) uniform OrbitFrozenPanel {
    mat4 View;
    vec4 Corners[4];
    vec4 UVBounds;
};

layout(location = 0) out vec2 texCoord;
layout(location = 1) out float opacity;

void main() {
    int i = gl_VertexIndex;
    gl_Position = ProjMat * View * vec4(Corners[i].xyz, 1.0);
    texCoord = vec2(i >= 2 ? UVBounds.z : UVBounds.x, (i & 1) != 0 ? UVBounds.w : UVBounds.y);
    opacity = Corners[i].w;
}
