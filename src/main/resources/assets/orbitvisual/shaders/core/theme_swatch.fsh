#version 330
#extension GL_ARB_separate_shader_objects : require

layout(location = 0) in vec2 localPos;
layout(location = 1) in vec4 tint;
layout(location = 3) in vec2 screenUv;
layout(location = 0) out vec4 fragColor;

uniform sampler2D Sampler0;

void main() {
    float r = length(localPos);
    float coverage = clamp(0.5 + (0.984 - r) / max(fwidth(r), 0.0001), 0.0, 1.0);
    vec2 normal = localPos / max(r, 0.0001);
    float shoulder = smoothstep(0.51, 1.0, r);
    vec2 uvPerUnit = fwidth(screenUv) / max(fwidth(localPos), vec2(0.000001));
    vec2 bend = -normal * vec2(1.0, -1.0) * uvPerUnit * shoulder * shoulder * 0.58;
    vec3 refracted = vec3(texture(Sampler0, screenUv + bend * 1.25).r,
                          texture(Sampler0, screenUv + bend).g,
                          texture(Sampler0, screenUv + bend * 0.75).b);
    float light = max(dot(normal, normalize(vec2(-0.45, -0.88))), 0.0);
    float rim = exp(-abs(r - 0.96) * 55.0);
    float lip = exp(-abs(r - 0.89) * 31.0);
    float specular = exp(-length((localPos - vec2(-0.26, -0.51)) * vec2(1.9, 3.9)));
    vec3 glass = mix(tint.rgb * (0.81 - 0.22 * localPos.y), refracted * 0.66 + tint.rgb * 0.27, 0.14 + shoulder * 0.32);
    glass += vec3(rim * (0.20 + 0.46 * light * light) + lip * (0.14 - 0.11 * light) + specular * 0.22);
    fragColor = vec4(glass, tint.a * coverage);
}
