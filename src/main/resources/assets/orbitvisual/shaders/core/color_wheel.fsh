#version 330
#extension GL_ARB_separate_shader_objects : require

layout(location = 0) in vec2 localPos;
layout(location = 1) in vec4 tint;
layout(location = 3) in vec2 screenUv;
layout(location = 0) out vec4 fragColor;

uniform sampler2D Sampler0;

void main() {
    float r = length(localPos);
    float hue = atan(localPos.y, localPos.x + 0.000001) / 6.28318530718;
    vec3 sector = clamp(abs(fract(hue + vec3(0.0, 0.6666667, 0.3333333)) * 6.0 - 3.0) - 1.0, 0.0, 1.0);
    float coverage = clamp((1.0 - r) / max(fwidth(r), 0.0001), 0.0, 1.0);
    float edge = smoothstep(0.59, 1.0, r);
    vec2 uvPerUnit = fwidth(screenUv) / max(fwidth(localPos), vec2(0.000001));
    vec2 normal = -localPos / max(r, 0.0001) * vec2(1.0, -1.0);
    vec2 refract = normal * edge * edge * uvPerUnit * 0.64;
    vec3 world;
    world.r = texture(Sampler0, screenUv + refract * 1.30).r;
    world.g = texture(Sampler0, screenUv + refract).g;
    world.b = texture(Sampler0, screenUv + refract * 0.73).b;

    vec3 wheel = mix(vec3(1.0), sector, min(r, 1.0));
    float facing = dot(-normal, normalize(vec2(-0.42, 0.91)));
    float crown = pow(max(facing, 0.0), 3.0);
    float rim = exp(-abs(r - 0.977) * 76.0);
    float lip = exp(-abs(r - 0.914) * 40.0);
    vec3 glass = mix(wheel, mix(world, world * wheel, 0.38), 0.12 + edge * 0.41);
    glass += mix(vec3(0.8, 0.92, 1.0), tint.rgb, 0.34)
        * (rim * (0.19 + 0.53 * crown) + lip * (0.06 + max(-facing, 0.0) * 0.17));
    glass = mix(glass, vec3(0.92, 0.97, 1.0), exp(-length((localPos - vec2(-0.29, -0.51)) * vec2(1.8, 4.7))) * 0.21);
    fragColor = vec4(glass, tint.a * coverage);
}
