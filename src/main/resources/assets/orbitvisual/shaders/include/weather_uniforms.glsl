#ifndef ORBITVISUAL_WEATHER_UNIFORMS
#define ORBITVISUAL_WEATHER_UNIFORMS
layout(std140) uniform WetSurface {
    vec4 Film;          // Wetness, darkening, reflectance, roughness.
    vec4 Water;         // Pool coverage, ripple time, ripples enabled, rain.
    vec4 Sun;           // World-space light direction, daylight brightness.
    vec4 Sky;           // Actual sky tint and sky visibility.
    vec4 FluidBounds[6];
    vec4 CameraTile;    // Camera position modulo 4096 blocks, including the fractional offset.
    vec4 SnowFilm;      // Coverage, crystal density, crystal size, sparkle.
    vec4 SnowStyle;     // Side coverage, enabled, shimmer seconds, maximum optimization.
    vec4 SnowTint;
    vec4 GlassBounds[36];
    uvec4 AtlasBins[32]; // x low/high bit masks, then y low/high masks.
};

uvec2 weatherCandidates(vec2 uv) {
    ivec2 bin = clamp(ivec2(uv * 32.0), ivec2(0), ivec2(31));
    return AtlasBins[bin.x].xy & AtlasBins[bin.y].zw;
}

bool inWeatherSprite(vec2 uv, vec4 bounds) {
    return all(greaterThanEqual(uv, bounds.xy)) && all(lessThanEqual(uv, bounds.zw));
}

int popSprite(inout uint mask) {
    uint first = mask & (~mask + 1u);
    mask ^= first;
    // An isolated bit is represented exactly by the exponent even in GLSL 330.
    return int(floatBitsToUint(float(first)) >> 23u) - 127;
}

int frostGlassSprite(vec2 uv) {
    if (SnowStyle.y < 0.5 || SnowFilm.x <= 0.0) return -1;
    if (SnowStyle.w > 0.5) {
        uvec2 mask = weatherCandidates(uv);
        while (mask.x != 0u) {
            int id = popSprite(mask.x);
            if (inWeatherSprite(uv, GlassBounds[id])) return id;
        }
        mask.y &= 7u;
        while (mask.y != 0u) {
            int id = 32 + popSprite(mask.y);
            if (inWeatherSprite(uv, GlassBounds[id])) return id;
        }
        return -1;
    }
    for (int i = 0; i < 36; ++i) {
        vec4 b = GlassBounds[i];
        if (all(greaterThanEqual(uv, b.xy)) && all(lessThanEqual(uv, b.zw))) return i;
    }
    return -1;
}
#endif
