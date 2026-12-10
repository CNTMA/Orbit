#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D Sampler0;

layout(std140) uniform AmbienceFog {
    mat4 InverseViewProjection;
    vec4 CameraAndWind;
    vec4 FogColor;
    vec4 FogParams;
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

float hashCell(vec2 cell) {
    vec3 p = fract(mod(cell, 256.0).xyx * 0.1031);
    p += dot(p, p.yzx + 33.33);
    return fract((p.x + p.y) * p.z);
}

float valueNoise(vec2 position) {
    vec2 cell = floor(position);
    vec2 f = fract(position);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hashCell(cell), hashCell(cell + vec2(1.0, 0.0)), f.x),
               mix(hashCell(cell + vec2(0.0, 1.0)), hashCell(cell + vec2(1.0)), f.x), f.y);
}

void main() {
    float depth = texture(Sampler0, texCoord).r;
    float clipDepth = depth;
#ifndef RENDERPEARL_DEPTH_IS_ZERO_TO_ONE
    clipDepth = depth * 2.0 - 1.0;
#endif
    vec4 viewHit = InverseViewProjection * vec4(texCoord * 2.0 - 1.0, clipDepth, 1.0);
    float distance = depth <= 0.000001 ? FogParams.z : min(length(viewHit.xyz) / max(abs(viewHit.w), 0.000001), FogParams.z);
    vec3 ray = normalize(viewHit.xyz);

    int steps = int(FogParams.w);
    if (steps == 4) {
        // Even maximum extinction over 176 blocks is below half an 8-bit color step at this height.
        if (CameraAndWind.y + min(0.0, ray.y * distance) > FogParams.y * 9.5) {
            fragColor = vec4(0.0);
            return;
        }
        // Noise cells are 16 blocks across. Two samples cover the short rays to nearby surfaces.
        if (distance < 12.0) steps = 2;
    }
    float stepLength = distance / float(steps);
    vec3 stride = ray * stepLength;
    vec3 first = CameraAndWind.xyz + stride * 0.5;
    vec2 tilt = vec2(0.35, -0.22);
    vec2 noisePoint = (first.xz + first.y * tilt + vec2(CameraAndWind.w, -CameraAndWind.w)) * 0.0625;
    vec2 noiseStride = (stride.xz + stride.y * tilt) * 0.0625;
    float opticalDepth = 0.0;
    for (int i = 0; i < steps; i++) {
        float noise = valueNoise(noisePoint + noiseStride * float(i));
        float heightProfile = exp(-max(first.y + stride.y * float(i), 0.0) / FogParams.y);
        opticalDepth += heightProfile * mix(0.25, 1.4, noise);
    }

    float opacity = 1.0 - exp(-opticalDepth * stepLength * FogParams.x * 0.04);
    fragColor = vec4(FogColor.rgb, min(opacity, 0.95));
}
