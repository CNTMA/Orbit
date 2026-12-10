#version 330
#extension GL_ARB_separate_shader_objects : require
#include <minecraft:projection.glsl>
layout(std140) uniform KillFx { mat4 View; vec4 Origin; vec4 Effect; };
layout(location = 0) in vec3 Position;
layout(location = 1) in vec2 UV0;
layout(location = 2) in vec4 Color;
layout(location = 0) out vec2 uv;
layout(location = 1) out vec3 local;
layout(location = 2) out float light;
void main() {
    gl_Position = ProjMat * View * vec4(Position, 1.0);
    uv = UV0;
    local = (Position - Origin.xyz) / max(0.1, Origin.w);
    light = Color.r;
}
