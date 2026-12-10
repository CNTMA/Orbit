#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:projection.glsl>

layout(std140) uniform SkyFx {
    mat4 ViewToWorld;
    vec4 Transition;
    vec4 Appearance;
    vec4 SkyTime;
    vec4 Environment;
    vec4 Horizon;
};

layout(location = 0) out vec3 skyDirection;

void main() {
    vec2 uv = vec2((gl_VertexIndex << 1) & 2, gl_VertexIndex & 2);
    vec2 ndc = uv * 2.0 - 1.0;
    gl_Position = vec4(ndc, 0.0, 1.0);
    // Minecraft uses reversed depth. Subtract two unprojected positions to remove
    // positional view bobbing while keeping the sky aligned with the terrain.
    mat4 clipToView = inverse(ProjMat);
    vec4 nearPoint = clipToView * vec4(ndc, 0.8, 1.0);
    vec4 farPoint = clipToView * vec4(ndc, 0.2, 1.0);
    skyDirection = mat3(ViewToWorld) * (farPoint.xyz / farPoint.w - nearPoint.xyz / nearPoint.w);
}
