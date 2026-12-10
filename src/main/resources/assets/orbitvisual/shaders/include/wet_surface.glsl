#include <orbitvisual:weather_uniforms.glsl>

bool isFluid(vec2 uv) {
    if (SnowStyle.w > 0.5) {
        uint mask = weatherCandidates(uv).y >> 4u;
        while (mask != 0u) {
            int id = popSprite(mask);
            if (inWeatherSprite(uv, FluidBounds[id])) return true;
        }
        return false;
    }
    for (int i = 0; i < 6; ++i) {
        vec4 b = FluidBounds[i];
        if (all(greaterThanEqual(uv, b.xy)) && all(lessThanEqual(uv, b.zw))) return true;
    }
    return false;
}

// Keep the low 12 bits of the camera's integral origin before interpolation.
// The noise lattices divide exactly into that period, including at the world border.
vec3 wetHash(ivec2 cell) {
    uvec2 p = uvec2(cell);
    uint n = (p.x * 1597334677u) ^ (p.y * 3812015801u);
    n ^= n >> 16;
    n *= 2246822519u;
    n ^= n >> 13;
    return vec3(n & 1023u, (n >> 10) & 1023u, (n >> 20) & 1023u) / 1023.0;
}

float wetNoise(vec2 p, ivec2 period) {
    ivec2 cell = ivec2(floor(p));
    ivec2 mask = period - 1;
    vec2 f = fract(p);
    vec2 w = f * f * (3.0 - 2.0 * f);
    float a = wetHash(cell & mask).x;
    float b = wetHash((cell + ivec2(1, 0)) & mask).x;
    float c = wetHash((cell + ivec2(0, 1)) & mask).x;
    float d = wetHash((cell + ivec2(1)) & mask).x;
    return mix(mix(a, b, w.x), mix(c, d, w.x), w.y);
}

// Each impact stays within its cell. An offset second field breaks up the
// spacing without a nine-cell neighbour search for every terrain fragment.
vec2 impact(vec2 p, float time, float footprint, int period) {
    ivec2 cell = ivec2(floor(p)) & ivec2(period - 1);
    vec3 seed = wetHash(cell + ivec2(73, 157));
    vec2 delta = fract(p) - mix(vec2(0.35), vec2(0.65), seed.xy);
    float r = length(delta);
    float phase = fract(time * 0.79 + seed.z);
    float front = r - mix(0.016, 0.30, phase);
    float width = 0.024 + min(0.042, footprint * 0.6);
    float q = front / width;
    float inner = (front + 0.045) / (width * 0.82);
    float slope = q * exp(-q * q) - 0.50 * inner * exp(-inner * inner);
    float life = smoothstep(0.02, 0.20, phase) * (1.0 - smoothstep(0.54, 0.98, phase));
    return delta / max(0.001, r) * slope * life * (0.62 + 0.38 * seed.y);
}

vec3 reflectedSky(vec3 ray, float roughness, vec3 base, float lod) {
    float above = smoothstep(-0.15, 0.20, ray.y);
    float height = smoothstep(0.0, 0.92, ray.y);
    vec3 horizon = FogColor.rgb;
    vec3 sky = mix(horizon, Sky.rgb, height);
    float cloud = 0.35;
    if (lod < 1.0 && height > 0.0) {
        vec2 projected = ray.xz * (2.9 / (0.46 + max(ray.y, 0.0)));
        cloud = mix(smoothstep(0.39, 0.76, wetNoise(projected + vec2(7.5, 16.2), ivec2(1024))), cloud, lod);
    }
    float softCloud = cloud * (1.0 - 0.76 * roughness);
    sky = mix(sky, mix(horizon, vec3(0.95, 0.97, 1.0), 0.17 * Sun.w),
              softCloud * 0.60 * height);
    vec3 ground = mix(base * 0.60, horizon * 0.39, 0.35);
    return mix(ground, sky, above * Sky.w);
}

struct SurfaceFrame {
    vec3 normal;
    vec3 view;
    vec2 plane;
    float footprint;
    float lod;
    float exposed;
    bool horizontal;
    bool xWall;
};

SurfaceFrame surfaceFrame(vec4 surface) {
    vec3 dx = dFdx(surface.xyz), dy = dFdy(surface.xyz);
    vec3 normal = cross(dx, dy);
    normal *= inversesqrt(max(dot(normal, normal), 1e-14));
    vec3 view = normalize(-surface.xyz);
    if (dot(normal, view) < 0.0) normal = -normal;
    float exposed = smoothstep(0.23, 0.91, surface.w) * Sky.w;
    vec3 world = surface.xyz + CameraTile.xyz;
    vec3 axis = abs(normal);
    bool horizontal = axis.y >= max(axis.x, axis.z);
    bool xWall = !horizontal && axis.x >= axis.z;
    vec2 plane = horizontal ? world.xz : (xWall ? world.zy : world.xy);
    float footprint = max(length(dFdx(plane)), length(dFdy(plane)));
    float lod = SnowStyle.w * smoothstep(36.0, 324.0, dot(surface.xyz, surface.xyz));
    return SurfaceFrame(normal, view, plane, footprint, lod, exposed, horizontal, xWall);
}

vec3 wetBlock(vec3 dryColor, vec3 albedo, SurfaceFrame frame) {
    vec3 normal = frame.normal, view = frame.view;
    vec2 plane = frame.plane;
    float footprint = frame.footprint, exposed = frame.exposed;
    float up = max(normal.y, 0.0);
    float wet = Film.x * mix(0.10, 1.0, exposed) * mix(0.48, 1.0, smoothstep(-0.92, 0.95, normal.y));
    float closeDetail = (1.0 - smoothstep(0.05, 0.27, footprint)) * (1.0 - frame.lod);
    float broad = wetNoise(plane * 0.25 + vec2(3.2, 1.8), ivec2(1024));
    float patches = wetNoise(plane + vec2(23.1, 9.7) + broad * 1.75, ivec2(4096));
    float fine = closeDetail > 0.0 ? wetNoise(plane * 4.0 + vec2(1.6, 8.3), ivec2(16384)) - 0.50 : 0.0;
    float height = 0.55 * broad + 0.35 * patches + 0.10 * (fine * closeDetail + 0.5);
    float threshold = mix(0.79, 0.31, pow(Water.x, 0.78));
    float pool = smoothstep(threshold - 0.015, threshold + 0.029 + min(0.07, 0.054 * footprint), height);
    pool *= smoothstep(0.0, 0.16, Water.x) * smoothstep(0.75, 0.98, up) * exposed;
    #if defined(WET_TERRAIN) && defined(ALPHA_CUTOUT)
    // Thin cutout plants/leaves hold droplets rather than continuous puddles.
    pool *= 0.13;
    #endif
    float luminance = dot(albedo, vec3(0.2126, 0.7152, 0.0722));
    float rough = clamp(Film.w * 0.83 + 0.11 + 0.18 * (patches - 0.5)
                      + 0.09 * (luminance - 0.5) - 0.19 * pool, 0.025, 1.0);
    float runoff = 0.0;
    if (!frame.horizontal && closeDetail > 0.0 && exposed > 0.0) {
        float streak = wetNoise(plane * vec2(8.0, 0.5) + vec2(12.4, Water.y * 0.052), ivec2(32768, 2048));
        runoff = smoothstep(0.58, 0.80, streak) * exposed * closeDetail;
    }
    float absorption = min(0.89, wet * Film.y * (0.54 + 0.25 * patches + 0.34 * pool + 0.17 * runoff));
    vec3 base = dryColor * (1.0 - absorption * vec3(0.96, 0.92, 0.86));
    if (Film.z <= 0.0) return base;

    vec2 slope = closeDetail * (1.0 - pool * 0.78) * vec2(fine, patches - 0.5) * 0.11;
    vec2 capillarySlope = vec2(0.0);
    if (pool > 0.003 && Water.z > 0.0 && closeDetail > 0.0) {
        vec2 waves = impact(plane, Water.y, footprint, 4096);
        float second = max(0.0, 1.0 - frame.lod * 2.0);
        if (second > 0.0) waves += impact(plane * 2.0 + vec2(0.37, 0.73), Water.y * 1.33 + 0.24, footprint * 2.0, 8192) * (0.48 * second);
        capillarySlope = waves * (0.34 + 0.19 * Water.w) * pool * closeDetail * Water.z;
        slope += capillarySlope;
    }
    vec3 tangents = frame.horizontal ? vec3(slope.x, 0, slope.y) :
                       (frame.xWall ? vec3(0, slope.y, slope.x) : vec3(slope.x, slope.y, 0));
    vec3 filmNormal = normalize(normal + tangents);
    float grazing = 1.0 - max(0.0, dot(view, filmNormal));
    grazing = clamp(grazing, 0.0, 1.0);
    float fresnel = 0.035 + 0.925 * grazing * grazing * grazing;
    vec3 reflected = reflect(-view, filmNormal);
    vec3 environment = reflectedSky(reflected, rough, base, frame.lod);
    float coating = 0.11 + 0.13 * patches + 0.65 * pool + 0.09 * runoff;
    float response = wet * Film.z;
    float reflection = mix(response, sqrt(response), 0.60) * coating
                     * (0.24 + 0.28 * pool + 0.91 * fresnel) * (1.0 - rough * 0.42);
    vec3 color = mix(base, environment, clamp(reflection, 0.0, 0.86));
    // Narrow capillary ridges concentrate skylight on one side of each ring.
    // Their direction remains visible even when the solar highlight is off screen.
    float ridge = dot(capillarySlope, Sun.xz * 0.70 + view.xz * 0.50);
    color += wet * Film.z * (1.0 - rough * 0.84) * (FogColor.rgb + Sky.rgb)
           * (0.39 * ridge + 0.022 * runoff * grazing);

    vec3 delta = reflected - Sun.xyz;
    float angularDistance2 = dot(delta, delta);
    float spread = 0.027 + 0.29 * rough * rough + min(footprint, 0.30) * 0.15;
    float core = exp(-angularDistance2 / (spread * spread));
    float bloom = exp(-angularDistance2 / (0.067 + rough * rough * 0.23));
    float sunlight = Sun.w * exposed * smoothstep(-0.05, 0.22, dot(filmNormal, Sun.xyz));
    float glint = (core * (0.90 - 0.39 * rough) + bloom * (0.08 + 0.15 * rough))
                * (0.30 + 0.63 * pool + 0.19 * runoff);
    color += mix(vec3(1.0, 0.925, 0.76), vec3(0.78, 0.86, 0.98), Water.w) * wet * Film.z * glint * sunlight;
    return color;
}
