#version 330
#extension GL_ARB_separate_shader_objects : require

layout(location = 0) in vec2 TexCoord;
layout(location = 0) out vec4 fragColor;
layout(std140) uniform Atmosphere {
    mat4 InverseViewProjection;
    vec4 SunAndWeather;
    vec4 MoonAndGlow;
    vec4 StarsAndHorizon;
};

float hash(vec2 p) {
    vec3 q = fract(vec3(p.xyx) * 0.1031);
    q += dot(q, q.yzx + 33.33);
    return fract((q.x + q.y) * q.z);
}

vec3 starField(vec3 direction, float angle) {
    float c = cos(angle);
    float s = sin(angle);
    vec3 d = vec3(c * direction.x - s * direction.y, s * direction.x + c * direction.y, direction.z);
    vec3 a = abs(d);
    vec2 face;
    float seed;
    if (a.x >= max(a.y, a.z)) {
        face = d.zy / a.x;
        seed = d.x < 0.0 ? 1.0 : 2.0;
    } else if (a.y >= a.z) {
        face = d.xz / a.y;
        seed = d.y < 0.0 ? 3.0 : 4.0;
    } else {
        face = d.xy / a.z;
        seed = d.z < 0.0 ? 5.0 : 6.0;
    }
    vec2 grid = face * 62.0;
    vec2 id = floor(grid) + seed * vec2(37.0, 89.0);
    float random = hash(id);
    vec2 center = 0.21 + 0.58 * vec2(hash(id + 21.0), hash(id + 57.0));
    float distance = length(fract(grid) - center);
    float size = mix(0.025, 0.105, pow(random, 12.0));
    float light = (1.0 - smoothstep(size * 0.4, size + 0.045, distance)) * pow(random, 4.0);
    vec3 tint = mix(vec3(0.57, 0.73, 1.0), vec3(1.0, 0.89, 0.72), hash(id + 9.0));
    return tint * light;
}

void main() {
    vec4 nearPoint = InverseViewProjection * vec4(TexCoord * 2.0 - 1.0, 1.0, 1.0);
    vec3 ray = normalize(nearPoint.xyz / nearPoint.w);
    vec3 sun = vec3(SunAndWeather.xy, 0.0);
    vec3 moon = vec3(MoonAndGlow.xy, 0.0);
    float clear = clamp(SunAndWeather.z, 0.0, 1.0);
    float haze = SunAndWeather.w;
    float y = max(ray.y, 0.0);
    float sunDot = clamp(dot(ray, sun), -1.0, 1.0);
    float day = smoothstep(-0.16, 0.20, sun.y);
    float dusk = (1.0 - smoothstep(0.025, 0.48, abs(sun.y))) * smoothstep(-0.25, -0.065, sun.y);

    // Longer paths at low elevation scatter more blue light out of the direct solar beam.
    float mass = 1.0 / (y + 0.14 * pow(y + 0.14, -0.44));
    float aerial = 1.0 - exp(-max(0.0, mass - 0.85) * (0.32 + haze * 0.49));
    float zenith = pow(y, 0.58);
    vec3 blue = mix(vec3(0.23, 0.51, 0.83), vec3(0.088, 0.31, 0.66), zenith);
    vec3 daylight = mix(blue, vec3(0.75, 0.87, 0.97), aerial * (0.78 + haze * 0.17));
    vec3 night = mix(vec3(0.028, 0.048, 0.089), vec3(0.007, 0.013, 0.033), zenith);
    vec3 color = mix(night, daylight, day);

    float towardSun = 0.5 + 0.5 * sunDot;
    float nearHorizon = exp(-y * (4.2 + 3.0 * (1.0 - haze)));
    vec3 twilight = mix(vec3(0.40, 0.26, 0.47), vec3(0.99, 0.39, 0.11), pow(towardSun, 2.2));
    color = mix(color, twilight, dusk * nearHorizon * (0.49 + 0.44 * towardSun));
    float earthShadow = (1.0 - smoothstep(0.0, 0.14, y)) * pow(1.0 - towardSun, 3.0);
    color = mix(color, vec3(0.18, 0.25, 0.41), dusk * earthShadow * 0.57);
    color += vec3(0.20, 0.093, 0.052) * dusk * exp(-abs(y - 0.17) * 6.0) * pow(towardSun, 1.5);

    float sunUp = smoothstep(-0.12, 0.018, sun.y);
    float sunDistance = length(ray - sun);
    float aerosol = exp(-sunDistance * (8.0 - haze * 4.0));
    float aureole = exp(-sunDistance * 38.0);
    vec3 sunTint = mix(vec3(1.0, 0.40, 0.11), vec3(1.0, 0.94, 0.79), smoothstep(0.025, 0.40, sun.y));
    color += sunTint * sunUp * clear * MoonAndGlow.w * (0.20 * aerosol + 0.57 * aureole);
    float disc = 1.0 - smoothstep(0.0115, 0.013, sunDistance);
    color = mix(color, sunTint * 0.33 + 0.67, disc * clear * smoothstep(-0.016, 0.025, sun.y));

    float stars = StarsAndHorizon.y * smoothstep(0.015, 0.38, y)
                  * (1.0 - smoothstep(-0.22, -0.055, sun.y)) * clear * clear;
    color += starField(ray, StarsAndHorizon.x) * stars;
    float moonDistance = length(ray - moon);
    float moonUp = smoothstep(-0.016, 0.055, moon.y);
    color += vec3(0.09, 0.115, 0.165) * exp(-moonDistance * 37.0) * moonUp * clear * (1.0 - day * 0.9);
    if (moonDistance < 0.017 && moonUp > 0.0) {
        vec2 lunar = vec2(dot(ray, vec3(-moon.y, moon.x, 0.0)), ray.z) / 0.016;
        float r = length(lunar);
        vec3 normal = vec3(lunar, sqrt(max(0.0, 1.0 - r * r)));
        float phase = MoonAndGlow.z * 6.2831853;
        float illuminated = smoothstep(-0.035, 0.045, dot(normal, vec3(sin(phase), 0.0, cos(phase))));
        float maria = 0.79 + 0.10 * sin(lunar.x * 12.0 + lunar.y * 16.0 + sin(lunar.y * 9.0))
                     + 0.06 * sin(lunar.x * 23.0 - lunar.y * 9.0);
        vec3 lunarColor = mix(color * 0.70, vec3(0.91, 0.94, 1.0) * maria, illuminated);
        color = mix(color, lunarColor, (1.0 - smoothstep(0.92, 1.02, r)) * moonUp * clear * (1.0 - day * 0.45));
    }

    vec3 overcast = mix(vec3(0.029, 0.038, 0.056), vec3(0.34, 0.39, 0.45), day);
    overcast += 0.12 * exp(-y * 4.2) * day;
    color = mix(overcast, color, clear);
    if (StarsAndHorizon.w > 0.5) color *= mix(0.19, 1.0, smoothstep(-0.12, 0.018, ray.y));
    color += (hash(gl_FragCoord.xy) - 0.5) * (1.0 / 255.0);
    fragColor = vec4(clamp(color, 0.0, 1.0), 1.0);
}
