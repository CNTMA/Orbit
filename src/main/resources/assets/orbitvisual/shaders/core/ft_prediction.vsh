#version 330
#extension GL_ARB_separate_shader_objects : require
#include <minecraft:projection.glsl>
#include <orbitvisual:ft_prediction.glsl>

layout(location = 0) out vec2 localXZ;
const vec2 corners[6] = vec2[6](vec2(-1,-1), vec2(-1,1), vec2(1,1), vec2(-1,-1), vec2(1,1), vec2(1,-1));

void main() {
    localXZ = corners[gl_VertexIndex] * (CenterRadius.w + 0.32);
    vec3 offset = vec3(localXZ.x, 0.0, localXZ.y);
    if (MotionGlow.w == 1.0) offset = vec3(0.0, localXZ.y, localXZ.x);
    if (MotionGlow.w == 2.0) offset = vec3(localXZ.x, localXZ.y, 0.0);
    vec3 position = CenterRadius.xyz + offset;
    gl_Position = ProjMat * View * vec4(position, 1.0);
}
