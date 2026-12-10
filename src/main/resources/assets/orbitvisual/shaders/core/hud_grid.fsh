#version 330
#extension GL_ARB_separate_shader_objects : require

layout(location = 0) in vec2 localPos;
layout(location = 1) in vec4 tint;
layout(location = 0) out vec4 fragColor;

void main() {
    vec2 aa = max(fwidth(localPos), vec2(0.0001));
    vec2 distanceToCrossing = abs(fract(localPos + 0.5) - 0.5) / aa;
    float dots = 1.0 - smoothstep(0.45, 1.5, length(distanceToCrossing));
    vec2 majorDistance = abs(fract(localPos * 0.25 + 0.5) - 0.5) * 4.0 / aa;
    float majors = 1.0 - smoothstep(0.1, 0.85, min(majorDistance.x, majorDistance.y));
    fragColor = vec4(tint.rgb, tint.a * max(dots * 0.32, majors * 0.12));
}
