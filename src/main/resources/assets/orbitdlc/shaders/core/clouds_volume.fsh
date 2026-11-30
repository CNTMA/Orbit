#version 330
#extension GL_ARB_separate_shader_objects : require
#include <orbitdlc:clouds.glsl>

layout(location = 0) in vec2 TexCoord;
layout(location = 0) out vec4 fragColor;

float hashCell(vec3 p) {
    p = fract(mod(p, 1024.0) * vec3(0.1031, 0.11369, 0.13787));
    p += dot(p, p.yzx + 19.19);
    return fract((p.x + p.y) * p.z);
}

float noise3(vec3 p) {
    vec3 cell = floor(p);
    vec3 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(
        mix(mix(hashCell(cell), hashCell(cell + vec3(1, 0, 0)), f.x),
            mix(hashCell(cell + vec3(0, 1, 0)), hashCell(cell + vec3(1, 1, 0)), f.x), f.y),
        mix(mix(hashCell(cell + vec3(0, 0, 1)), hashCell(cell + vec3(1, 0, 1)), f.x),
            mix(hashCell(cell + vec3(0, 1, 1)), hashCell(cell + vec3(1, 1, 1)), f.x), f.y), f.z);
}

float cloudDensity(vec3 p, float detail) {
    float h = (p.y - CameraAndBase.w) / Layer.x;
    if (h <= 0.0 || h >= 1.0) return 0.0;
    float group = 0.72 * noise3(vec3(p.xz * 0.01, 31.4)) + 0.28 * noise3(vec3(p.xz * 0.02, 71.6));
    float cover = clamp(Layer.y + SunAndRain.w * 0.19, 0.0, 1.0);
    float threshold = mix(0.81, 0.30, cover);
    if (group < threshold - 0.17) return 0.0;

    // Broad bases and rounded towers with progressively finer erosion at the edges.
    vec3 shape = vec3(p.x, h * 57.0 + 113.0, p.z);
    float billow = noise3(shape * 0.04);
    float crown = 0.39 + 0.54 * group;
    float profile = smoothstep(0.0, 0.21, h) * (1.0 - smoothstep(crown - 0.31, crown + 0.24, h));
    float body = group - threshold + (billow - 0.44) * 0.51 + (profile - 0.92) * 0.52;
    if (body <= -0.035) return 0.0;
    if (detail > 0.001) {
        float lobes = 0.18 * noise3(shape * 0.08 + 20.4) + 0.10 * noise3(shape * 0.16 + 9.7);
        lobes += 0.055 * noise3(shape * 0.32 + 38.3);
        body += (lobes - 0.178) * mix(1.0, 0.57, smoothstep(0.01, 0.28, body)) * detail;
    }
    return smoothstep(0.0, 0.32, body) * profile;
}

vec3 cloudLight(vec3 point, vec3 ray, float density, float distance) {
    vec3 sun = SunAndRain.xyz;
    float rain = SunAndRain.w;
    float day = smoothstep(-0.20, 0.24, sun.y);
    float twilight = 1.0 - smoothstep(0.02, 0.52, abs(sun.y));
    float sunlight = 0.0;
    if (day > 0.001) {
        vec3 lightRay = normalize(vec3(sun.x, max(0.16, sun.y), sun.z));
        float shadow = cloudDensity(point + lightRay * 6.0, 0.75) * 0.36
                     + cloudDensity(point + lightRay * 19.0, 0.28) * 0.65
                     + cloudDensity(point + lightRay * 42.0, 0.0) * 0.67;
        sunlight = exp(-2.55 * shadow) * day * (1.0 - 0.78 * rain);
    }
    float h = clamp((point.y - CameraAndBase.w) / Layer.x, 0.0, 1.0);
    vec3 ambient = mix(vec3(0.095, 0.115, 0.17), vec3(0.41, 0.49, 0.61), day);
    ambient *= (0.78 + h * 0.40) * (1.0 - 0.46 * rain - 0.15 * ScreenAndThunder.y);
    ambient += vec3(0.21, 0.115, 0.13) * twilight * day * (1.0 - rain);
    float forward = pow(max(dot(ray, sun), 0.0), 8.0);
    vec3 tint = mix(vec3(1.0, 0.97, 0.91), vec3(1.0, 0.53, 0.30), twilight);
    vec3 lit = ambient + tint * sunlight * (0.63 + forward * (0.24 + 0.22 * (1.0 - density)));
    vec3 haze = mix(vec3(0.12, 0.14, 0.22), vec3(0.68, 0.78, 0.89), day);
    haze = mix(haze, vec3(0.72, 0.49, 0.46), twilight * day * (1.0 - rain));
    return mix(lit, haze * (1.0 - 0.40 * rain), smoothstep(260.0, CLOUD_REACH, distance) * 0.73);
}

void main() {
    fragColor = vec4(0.0);
    vec3 ray = normalize(cloudUnproject(TexCoord, 1.0));
    vec2 interval = cloudInterval(ray);
    float end = min(interval.y, cloudTerrainDistance(TexCoord));
    if (end <= interval.x || isnan(end)) return;
    float range = end - interval.x;
    float previous = interval.x;
    float jitter = fract(52.9829189 * fract(dot(floor(gl_FragCoord.xy), vec2(0.06711056, 0.00583715))));
    float extinction = (0.032 + Layer.z * 0.115) * (1.0 + SunAndRain.w * 0.18);
    for (int i = 0; i < int(Layer.w); ++i) {
        float portion = float(i + 1) / Layer.w;
        float next = interval.x + range * portion * mix(0.62, 1.0, portion);
        float stepLength = next - previous;
        float distance = mix(previous, next, mix(0.43, jitter, smoothstep(6.0, 24.0, stepLength) * 0.58));
        previous = next;
        vec3 point = CameraAndBase.xyz + ray * distance;
        float density = cloudDensity(point, 1.0 - smoothstep(7.0, 28.0, stepLength) * 0.85);
        if (density > 0.001) {
            float visibility = 1.0 - smoothstep(530.0, CLOUD_REACH, distance);
            float alpha = (1.0 - exp(-density * extinction * stepLength)) * visibility * visibility;
            float contribution = alpha * (1.0 - fragColor.a);
            fragColor.rgb += cloudLight(point, ray, density, distance) * contribution;
            fragColor.a += contribution;
            if (fragColor.a >= 0.991) break;
        }
    }
}
