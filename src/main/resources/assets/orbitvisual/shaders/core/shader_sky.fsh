#version 330
#extension GL_ARB_separate_shader_objects : require

layout(std140) uniform SkyFx {
    mat4 ViewToWorld;
    vec4 Transition;   // Previous preset, current preset, interpolation, opacity.
    vec4 Appearance;   // Brightness, saturation, cloud cover, integrated wind phase.
    vec4 SkyTime;      // Animation seconds, stellar density, detail, azimuth.
    vec4 Environment;  // Celestial bodies, rain, thunder, solar day fraction.
    vec4 Horizon;      // Shared with the world's distance fog, before color grading.
};

layout(location = 0) in vec3 skyDirection;
layout(location = 0) out vec4 fragColor;

const mat2 OCTAVE = mat2(1.63, 1.21, -1.21, 1.63);

float hash(vec2 p) {
    vec3 a = fract(p.xyx * vec3(0.1031, 0.1030, 0.0973));
    a += dot(a, a.yzx + 33.33);
    return fract((a.x + a.y) * a.z);
}

vec3 hash3(vec2 p) {
    vec3 a = fract(p.xyx * vec3(0.1031, 0.1030, 0.0973));
    a += dot(a, a.yxz + 33.33);
    return fract((a.xxy + a.yzz) * a.zyx);
}

float noise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    vec2 s = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1, 0)), s.x),
               mix(hash(i + vec2(0, 1)), hash(i + 1.0), s.x), s.y);
}

float cloudNoise(vec2 p) {
    float v = noise(p) * 0.53;
    p = OCTAVE * p + vec2(14.1, 8.3);
    v += noise(p) * 0.27;
    p = OCTAVE * p + vec2(6.8, 39.6);
    v += noise(p) * 0.14;
    return v + mix(0.5, noise(OCTAVE * p + 2.8), SkyTime.z) * 0.06;
}

// Intersection with a curved cloud deck. Unlike projecting to a flat plane,
// the distance and derivatives remain finite at the horizon and at the zenith.
vec2 deckPosition(vec3 d) {
    float altitude = max(d.y, 0.0);
    return 2.0 * d.xz / (sqrt(altitude * altitude + 0.055) + altitude);
}

float angularDisk(vec3 d, vec3 light, float radius) {
    float distanceToLight = length(d - light);
    float feather = max(0.0007, fwidth(distanceToLight));
    return 1.0 - smoothstep(radius - feather, radius + feather, distanceToLight);
}

vec3 solarLight(vec3 d, vec3 sun, vec3 glow, vec3 disk, float radius) {
    float dist = length(d - sun);
    return Environment.x * (glow * (0.62 * exp(-dist * 5.3) + 0.58 * exp(-dist * 29.0))
                          + disk * angularDisk(d, sun, radius));
}

float wisps(vec2 p, float time) {
    vec2 bent = vec2(p.x + 0.46 * sin(p.y * 1.4 + p.x * 0.38), p.y);
    bent.y += 0.45 * noise(p * 0.77) + time * 0.012;
    return smoothstep(0.46, 0.75, cloudNoise(bent * vec2(0.90, 5.6)));
}

// One continuous field shared by every layer. The vertical envelope supplies
// a nearly flat condensation base and a rounded top. High frequencies erode
// the edge instead of tracing each sampling plane with an artificial rim.
float cloudMass(vec2 p, float level, out vec2 textureDetail) {
    vec2 wobble = 0.26 * vec2(sin(p.y * 1.8 + level * 1.6), cos(p.x * 2.4 - level));
    vec2 q = p + wobble;
    float broad = noise(q) * 0.53 + noise(OCTAVE * q + vec2(14.1, 8.3)) * 0.25;
    vec2 fine = q * 4.3 + vec2(level * 1.42, -level * 0.93);
    float ripple = noise(OCTAVE * fine + 14.6);
    float grain = mix(0.5, noise(fine * 5.61 + 7.3), SkyTime.z);
    textureDetail = vec2(ripple, grain) - 0.5;
    float tufts = noise(fine) * 0.12 + ripple * 0.07 + grain * 0.030;
    return broad + tufts;
}

// Weighted union of adjacent puffs. The nearest rounded lobes also give an
// analytic lighting normal, preventing the flat-lit underside of sheet noise.
vec2 cloudPuffs(vec2 p, float level, vec3 sun) {
    vec2 cell = floor(p);
    vec2 f = fract(p);
    float surface = -3.0;
    float lighting = 0.0;
    for (int j = 0; j <= 1; ++j) {
        for (int i = 0; i <= 1; ++i) {
            vec2 o = vec2(i, j);
            vec3 rnd = hash3(cell + o);
            vec2 dxz = f - o - ((rnd.xy - 0.5) * 0.42);
            vec3 delta = vec3(dxz.x, (level - (0.23 + 0.47 * rnd.z)) * 0.93, dxz.y);
            float dist = length(delta);
            float sphere = (0.52 + 0.15 * rnd.x) - dist;
            float sunDot = dot(delta, sun) / max(dist, 0.0001);
            float weight = clamp(0.5 + 0.5 * (sphere - surface) / 0.12, 0.0, 1.0);
            surface = mix(surface, sphere, weight) + 0.12 * weight * (1.0 - weight);
            lighting = mix(lighting, sunDot, weight);
        }
    }
    return vec2(surface, lighting);
}

vec3 cumulus(vec3 sky, vec3 d, vec3 sun, float time, float scale, float coverage,
             vec3 base, vec3 tops, vec3 haze, float opacity) {
    if (coverage <= 0.001 || d.y <= 0.0) return sky;
    vec2 ground = deckPosition(d) * scale;
    vec2 wind = vec2(time * 0.013, time * 0.006);
    float aerial = exp(-d.y * 6.7) * 0.83;
    float threshold = mix(0.73, 0.27, coverage);
    vec2 lightStep = normalize(sun.xz) * 0.24;
    float forward = pow(max(dot(d, sun), 0.0), 11.0) * Environment.x;
    // Distant stacks converge into a single layer. Integrating a tall slab
    // nearly edge-on would resolve each sample individually as a stripe.
    float volume = smoothstep(0.10, 0.27, d.y);
    vec3 distant = sky;
    if (volume < 1.0) {
        vec2 farP = ground * 0.89 + wind + vec2(5.42, 2.13);
        vec2 detail;
        float mass = cloudMass(farP, 0.35, detail);
        float thickness = mass - threshold + 0.010;
        float mask = smoothstep(-0.05, 0.112, thickness) * opacity;
        float lighting = 0.27 + 0.57 * exp(-max(thickness, 0.0) * 6.5);
        vec3 farCloud = mix(mix(base, tops, lighting), haze, aerial);
        distant = mix(sky, farCloud, mask);
        if (volume <= 0.0) return distant;
    }
    vec3 scatter = vec3(0);
    float transmittance = 1.0;
    float spread = 0.29 * smoothstep(0.12, 0.76, d.y);
    for (int i = 0; i < 7; ++i) {
        float level = (float(i) + 0.5) / 7.0;
        vec2 p = ground * (0.89 + level * spread) + wind + vec2(5.42, 2.13);
        vec2 detail;
        float mass = cloudMass(p, level, detail);
        float cap = mix(-0.034, 0.17, level * level);
        vec2 lobes = cloudPuffs(p * 2.7 + 7.5 + detail * 0.38, level, sun);
        float distanceInside = mass - threshold - cap + lobes.x * 0.23;
        float density = smoothstep(-0.043, 0.133, distanceInside);
        if (density > 0.002) {
            // Difference in the sunward field approximates the depth of the
            // lit skin without a second full march for every viewing sample.
            float shadowMass = noise(p + lightStep) - noise(p);
            float lightDepth = max(0.0, distanceInside + 0.54 * shadowMass);
            float sunLight = exp(-lightDepth * 10.2);
            float slope = smoothstep(-0.45, 0.82, lobes.y);
            float lit = clamp(0.11 + sunLight * 0.54 + level * 0.18 + slope * 0.28
                            + dot(detail, vec2(0.17, 0.10)), 0.0, 1.0);
            vec3 cloud = mix(base, tops, lit);
            cloud += tops * forward * sunLight * sunLight * 0.18;
            float extinction = 1.0 - exp(-density * opacity * 1.02);
            scatter += transmittance * extinction * mix(cloud, haze, aerial);
            transmittance *= 1.0 - extinction;
            if (transmittance < 0.015) break;
        }
    }
    return mix(distant, scatter + transmittance * sky, volume);
}

// A cube-face chart keeps stellar positions fixed in the world. Face edges
// lie between cells and every star is inset from its own cell boundaries.
vec2 starChart(vec3 d) {
    vec3 a = abs(d);
    if (a.x >= a.y && a.x >= a.z) return d.yz / a.x + vec2(d.x < 0.0 ? 6.0 : 0.0, 0.0);
    if (a.y >= a.z) return d.xz / a.y + vec2(d.y < 0.0 ? 12.0 : 18.0, 0.0);
    return d.xy / a.z + vec2(d.z < 0.0 ? 24.0 : 30.0, 0.0);
}

vec3 starLayer(vec2 chart, float scale, float density, float radius, float time) {
    vec2 p = chart * scale;
    vec3 rnd = hash3(floor(p));
    vec2 center = (rnd.xy - 0.5) * 0.62 + 0.5;
    vec2 delta = fract(p) - center;
    // Measure derivatives in world direction before choosing a chart. A seam
    // crossing then cannot inflate a star's footprint across an entire face.
    float pixel = clamp(length(fwidth(normalize(skyDirection))) * scale, 0.007, 0.75);
    float starRadius = radius * mix(0.65, 1.30, rnd.x * rnd.y);
    float effective = starRadius * starRadius + 0.18 * pixel * pixel;
    float profile = exp(-dot(delta, delta) / effective) * starRadius * starRadius / effective;
    float selectStar = smoothstep(1.0 - density, 1.0 - density + 0.03, rnd.z);
    vec3 color = mix(vec3(0.59, 0.76, 1.0), vec3(1.0, 0.88, 0.72), rnd.y);
    return color * profile * selectStar * (0.93 + 0.07 * sin(time * 0.58 + rnd.x * 78.0));
}

vec3 stars(vec3 d, float time) {
    if (SkyTime.y <= 0.001) return vec3(0);
    vec2 chart = starChart(d);
    float amount = SkyTime.y;
    vec3 field = starLayer(chart, 62.0, amount * 0.14, 0.052, time) * 1.18
               + starLayer(chart + vec2(4, 9), 138.0, amount * 0.27, 0.071, time) * 0.83;
    field += starLayer(chart + vec2(3, 5), 263.0, amount * SkyTime.z * 0.34, 0.093, time) * 0.49;
    return field * smoothstep(-0.02, 0.14, d.y);
}

vec3 moonlight(vec3 d, vec3 moon, float radius, vec3 color) {
    if (Environment.x < 0.5) return vec3(0);
    float dist = length(d - moon);
    vec3 glow = color * (0.14 * exp(-dist * 10.0) + 0.24 * exp(-dist * 47.0));
    if (dist > radius * 1.14) return glow;
    vec3 right = normalize(cross(moon, vec3(0, 1, 0)));
    vec2 uv = vec2(dot(d, right), dot(d, cross(right, moon))) / radius;
    float z = sqrt(max(1.0 - dot(uv, uv), 0.0));
    float light = smoothstep(-0.12, 0.34, dot(vec3(uv, z), vec3(-0.78, 0.13, 0.61)));
    float maria = mix(0.73, 1.02, cloudNoise(uv * 4.2 + 17.0));
    return glow + color * maria * mix(0.07, 0.94, light) * angularDisk(d, moon, radius);
}

// Difference of nearest and second nearest wavefronts, warped before
// evaluation: highlights gather into branching, continuously moving caustics.
float causticDistance(vec2 p, float t) {
    vec2 cell = floor(p);
    vec2 f = fract(p);
    vec2 nearest = vec2(8.0);
    for (int y = -1; y <= 1; ++y) {
        for (int x = -1; x <= 1; ++x) {
            vec2 o = vec2(x, y);
            vec3 rnd = hash3(cell + o);
            vec2 site = 0.5 + 0.33 * sin(6.28318 * rnd.xy + t * (0.54 + 0.36 * rnd.z));
            vec2 delta = o + site - f;
            float v = dot(delta, delta);
            nearest.y = min(nearest.y, max(nearest.x, v));
            nearest.x = min(nearest.x, v);
        }
    }
    return nearest.y - nearest.x;
}

vec3 causticsSky(vec3 d, float time) {
    float h = max(0.0, d.y);
    vec2 p = d.xz / (1.0 + h) * 7.7;
    p += 0.30 * vec2(sin(p.y * 2.6 + time * 0.24) + cos(p.x * 2.0 - time * 0.32),
                     cos(p.x * 2.4 + time * 0.20) + sin(p.y * 2.2 + time * 0.30));
    p += 0.10 * SkyTime.z * sin(p.yx * 7.0 - time * 0.38);
    float edge = causticDistance(p, time * 0.43);
    float soft = exp(-edge * 9.0);
    float fine = exp(-edge * mix(31.0, 60.0, SkyTime.z));
    float pools = cloudNoise(p * 0.42 + time * 0.010);
    vec3 deep = mix(vec3(0.015, 0.12, 0.23), vec3(0.024, 0.50, 0.56), pools);
    vec3 sky = mix(vec3(0.34, 0.78, 0.80), deep, smoothstep(-0.09, 0.55, h));
    float veil = 1.0 - Appearance.z * smoothstep(0.41, 0.75, pools) * 0.42;
    vec3 sun = normalize(vec3(0.40, 0.71, 0.84));
    float shaft = pow(max(dot(d, sun), 0.0), 3.0);
    sky += (soft * vec3(0.035, 0.18, 0.19) + fine * vec3(0.40, 0.67, 0.51))
         * veil * smoothstep(-0.05, 0.20, d.y) * (0.68 + 0.57 * shaft);
    return sky + solarLight(d, sun, vec3(0.17, 0.37, 0.31), vec3(0.70, 0.81, 0.64), 0.025) * veil;
}

vec3 sunsetSky(vec3 d, float time) {
    float h = max(d.y, 0.0);
    vec3 sun = normalize(vec3(0.34, 0.115, 0.93));
    float forward = clamp(0.5 + 0.5 * dot(d, sun), 0.0, 1.0);
    vec3 horizon = mix(vec3(0.77, 0.47, 0.54), vec3(1.0, 0.65, 0.36), pow(forward, 2.6));
    vec3 sky = mix(horizon, vec3(0.69, 0.42, 0.56), smoothstep(0.0, 0.34, h));
    sky = mix(sky, vec3(0.19, 0.21, 0.46), smoothstep(0.12, 0.90, h));
    sky += vec3(0.25, 0.12, 0.040) * exp(-abs(d.y - 0.09) * 10.0) * forward;
    sky += solarLight(d, sun, vec3(0.45, 0.27, 0.12), vec3(1.0, 0.91, 0.66), 0.035);
    float cirrus = wisps(deckPosition(d) * 0.86 + 6.3, time);
    sky = mix(sky, vec3(0.97, 0.65, 0.58), cirrus * Appearance.z * 0.36 * smoothstep(0.0, 0.14, h));
    vec3 hot = mix(vec3(0.84, 0.59, 0.66), vec3(1.0, 0.78, 0.53), forward);
    return cumulus(sky, d, sun, time * 0.72, 1.03, Appearance.z,
        vec3(0.27, 0.22, 0.37), hot, horizon, 0.87);
}

vec3 nightSky(vec3 d, float time) {
    float h = max(d.y, 0.0);
    vec3 sky = mix(vec3(0.113, 0.166, 0.26), vec3(0.010, 0.018, 0.059), smoothstep(0.0, 0.79, h));
    float latitude = dot(d, normalize(vec3(-0.32, 0.66, 0.59)));
    vec2 dustUv = vec2(dot(d, normalize(vec3(0.86, 0.20, 0.47))), latitude);
    float dust = cloudNoise(dustUv * vec2(9.0, 15.0) + vec2(11.9 + time * 0.0048, 17.0));
    float arm = exp(-abs(latitude + 0.06 * (dust - 0.5)) * 8.6);
    float rift = smoothstep(0.35, 0.72, dust);
    sky += vec3(0.25, 0.25, 0.34) * arm * rift * mix(0.19, 1.28, Appearance.z)
         * smoothstep(0.0, 0.16, h);
    sky += stars(d, SkyTime.x) * (0.79 + arm * 0.27);
    return sky + moonlight(d, normalize(vec3(0.38, 0.46, 0.81)), 0.038, vec3(0.79, 0.86, 1.0));
}

vec3 winterSky(vec3 d, float time) {
    float h = max(d.y, 0.0);
    vec3 sun = normalize(vec3(0.31, 0.29, 0.91));
    vec3 sky = mix(vec3(0.91, 0.87, 0.84), vec3(0.72, 0.82, 0.90), smoothstep(0.0, 0.22, h));
    sky = mix(sky, vec3(0.34, 0.55, 0.75), smoothstep(0.11, 0.94, h));
    float radius = length(d - sun);
    float haloOffset = (radius - 0.379) / 0.014;
    float innerOffset = (radius - 0.365) / 0.007;
    float halo = exp(-haloOffset * haloOffset);
    float inner = exp(-innerOffset * innerOffset);
    sky += Environment.x * (halo * vec3(0.137, 0.142, 0.153) + inner * vec3(0.069, 0.018, 0.009));
    sky += solarLight(d, sun, vec3(0.39, 0.35, 0.29), vec3(0.95, 0.94, 0.87), 0.023);
    vec2 p = deckPosition(d) * 1.13;
    float veil = wisps(p + vec2(1.9, 10.2), time * 0.68);
    float fibers = wisps(p.yx * vec2(0.76, 1.3) + 4.1, time * 0.89);
    float cloud = (0.83 * veil + 0.17 * fibers) * Appearance.z * smoothstep(-0.025, 0.16, d.y);
    return mix(sky, vec3(0.90, 0.94, 0.97), cloud);
}

vec3 summerSky(vec3 d, float time) {
    float h = max(0.0, d.y);
    vec3 sun = normalize(vec3(0.43, 0.76, 0.87));
    float forward = pow(max(dot(d, sun), 0.0), 4.0);
    vec3 horizon = mix(vec3(0.70, 0.83, 0.92), vec3(0.92, 0.90, 0.77), forward);
    vec3 sky = mix(horizon, vec3(0.24, 0.60, 0.91), smoothstep(-0.035, 0.34, h));
    sky = mix(sky, vec3(0.075, 0.30, 0.67), smoothstep(0.10, 0.97, h));
    sky += solarLight(d, sun, vec3(0.45, 0.40, 0.26), vec3(0.99, 0.96, 0.83), 0.024);
    float high = wisps(deckPosition(d) * 0.73 + vec2(9.0, 4.3), time * 0.70);
    sky = mix(sky, vec3(0.81, 0.88, 0.93), high * Appearance.z * 0.23 * smoothstep(0.0, 0.15, h));
    return cumulus(sky, d, sun, time, 1.52, Appearance.z,
        vec3(0.36, 0.47, 0.62), vec3(1.0, 0.99, 0.92), horizon, 0.97);
}

vec3 auroraCurtain(vec2 azimuth, float elevation, float time, float phase) {
    float u = dot(azimuth, vec2(0.82, 0.57));
    float v = dot(azimuth, vec2(-0.57, 0.82));
    float drift = time * 0.048 + phase;
    float fold = sin(4.0 * u + 2.5 * v + drift + 1.4 * sin(2.0 * v - drift * 0.65));
    float lower = 0.21 + 0.145 * u + 0.11 * fold + 0.086 * sin(3.0 * v + phase);
    float height = elevation - lower;
    float arc = exp(-abs(height) * 53.0);
    float taper = smoothstep(-0.014, 0.045, height) * exp(-max(height, 0.0) * 6.5);
    float along = 12.0 * u + 4.9 * v + 1.25 * fold + height * (1.8 + v);
    float rays = mix(noise(vec2(along * 2.1, drift)), noise(vec2(along * 9.0, phase)), 0.39 * SkyTime.z);
    float bundle = (0.30 + 0.70 * noise(vec2(u * 3.5 + phase, v * 3.5 - drift * 0.3)));
    vec3 green = mix(vec3(0.095, 0.95, 0.48), vec3(0.10, 0.75, 0.78), phase * 0.31);
    vec3 high = mix(green, vec3(0.59, 0.29, 0.81), smoothstep(0.07, 0.32, height));
    return (green * arc * 0.66 + high * taper * (0.32 + rays * 1.53)) * bundle;
}

vec3 auroraSky(vec3 d, float time) {
    float h = max(0.0, d.y);
    vec3 sky = mix(vec3(0.055, 0.15, 0.19), vec3(0.012, 0.028, 0.075), smoothstep(0.0, 0.78, h));
    sky += stars(d, SkyTime.x) * 0.91;
    sky += moonlight(d, normalize(vec3(-0.67, 0.49, 0.48)), 0.021, vec3(0.56, 0.70, 0.83));
    vec2 azimuth = d.xz / max(length(d.xz), 0.001);
    vec3 ribbons = auroraCurtain(azimuth, d.y, time, 0.0)
                 + auroraCurtain(azimuth.yx, d.y - 0.14, time * 0.74, 2.63) * 0.58;
    sky += ribbons * smoothstep(-0.01, 0.12, d.y) * (1.0 - smoothstep(0.77, 0.94, h));
    float veil = wisps(deckPosition(d) * 0.65, time) * Appearance.z * 0.26;
    return mix(sky, vec3(0.085, 0.135, 0.18), veil * (1.0 - smoothstep(0.26, 0.65, h)));
}

vec3 nebulaSky(vec3 d, float time) {
    float h = max(d.y, 0.0);
    vec3 core = normalize(vec3(0.22, 0.47, 0.79));
    vec3 normal = normalize(vec3(-0.346, 0.844, -0.369));
    float lat = dot(d, normal);
    float lon = dot(d, normalize(cross(normal, core)));
    vec2 uv = vec2(lon, lat);
    float drift = time * 0.007;
    float broad = cloudNoise(uv * vec2(3.3, 5.0) + vec2(7.5 + drift, 14.2));
    float knots = cloudNoise(uv * vec2(12.0, 19.0) + broad * 1.7 + 4.6);
    float band = lat + (broad - 0.5) * 0.32;
    float distanceCore = length(d - core);
    float coreLight = exp(-distanceCore * distanceCore * 3.9);
    float arc = exp(-band * band * 11.0) * (0.41 + 0.59 * coreLight);
    float rift = exp(-abs(band + 0.035 + (knots - 0.5) * 0.12) * 25.0);
    float folds = smoothstep(0.23, 0.83, broad * 0.49 + knots * 0.51);
    vec3 sky = mix(vec3(0.10, 0.067, 0.155), vec3(0.024, 0.015, 0.075), smoothstep(0.0, 0.62, h));
    vec3 gas = mix(vec3(0.15, 0.24, 0.64), vec3(0.79, 0.24, 0.55), smoothstep(0.34, 0.70, broad));
    gas = mix(gas, vec3(0.91, 0.58, 0.37), coreLight * smoothstep(0.49, 0.81, knots) * Environment.x);
    sky += gas * arc * folds * (1.0 - rift * 0.85) * mix(0.12, 1.7, Appearance.z);
    sky += stars(d, SkyTime.x) * (0.88 + 0.48 * arc * (1.0 - rift));
    float center = length(d - core);
    sky += Environment.x * vec3(0.98, 0.78, 0.66) * (0.54 * exp(-center * 37.0) + angularDisk(d, core, 0.0045));
    return sky;
}

vec3 stormSky(vec3 d, float time) {
    float h = max(d.y, 0.0);
    vec3 sun = normalize(vec3(-0.28, 0.13, 0.95));
    float distanceSun = length(d - sun);
    vec3 horizon = mix(vec3(0.42, 0.51, 0.57), vec3(0.77, 0.71, 0.53), exp(-distanceSun * 3.6));
    vec3 sky = mix(horizon, vec3(0.18, 0.23, 0.33), smoothstep(0.02, 0.72, h));
    sky += solarLight(d, sun, vec3(0.20, 0.17, 0.12), vec3(0.48, 0.46, 0.39), 0.022);
    vec2 p = deckPosition(d);
    float sheets = wisps(p * 0.61 + vec2(8.1, 3.1), time * 1.6);
    float rain = Appearance.z * (0.46 + 0.28 * Environment.y + 0.17 * Environment.z);
    sky = mix(sky, vec3(0.19, 0.25, 0.31), sheets * rain * (1.0 - smoothstep(0.06, 0.42, h)));
    float cover = smoothstep(0.0, 0.75, Appearance.z) * mix(0.63, 0.94, Appearance.z);
    vec3 cloud = cumulus(sky, d, sun, time * 1.7, 0.84, cover,
        vec3(0.066, 0.086, 0.13), vec3(0.54, 0.61, 0.67), horizon, 0.98);
    float ridges = cloudNoise(p * vec2(0.56, 1.55) - vec2(time * 0.019, 6.4));
    float shelf = smoothstep(0.43, 0.67, ridges) * smoothstep(0.03, 0.40, h);
    return mix(cloud, cloud * vec3(0.40, 0.46, 0.57), shelf * Appearance.z);
}

// Twist the direction on the unit sphere so each fold continues across the zenith.
vec3 silkTwist(vec3 d, vec3 axis, float angle) {
    float c = cos(angle);
    return d * c + cross(axis, d) * sin(angle) + axis * dot(axis, d) * (1.0 - c);
}

vec3 silkSky(vec3 d, float time) {
    float t = time * 0.075;
    vec3 pole = normalize(vec3(-0.15, 0.72, 0.69));
    float curl = exp(-2.8 * (1.0 - dot(d, pole)));
    vec3 p = silkTwist(d, pole, 3.65 * curl + 0.16 * sin(t));
    vec3 axis = normalize(vec3(0.83, 0.31, -0.46));
    p = silkTwist(p, axis, 1.15 * sin(dot(p, pole) * 3.8 + 0.31 * sin(t * 0.71)));
    p = silkTwist(p, pole, 0.34 * sin(4.5 * p.x + 2.8 * p.z - 0.23 * sin(t * 0.83)));
    float field = dot(p, normalize(vec3(0.80, 0.16, 0.56))) + 0.13 * sin(p.z * 6.2 + p.y * 1.8 + 0.35 * sin(t));
    float fold = field * 13.0 + 1.25 * sin(field * 5.2);
    float phase = fract(fold * 0.159155);
    float ridge = abs(phase - 0.5);
    float aa = max(fwidth(fold) * 0.159155, 0.002);
    float shoulder = exp(-ridge * ridge * 32.0);
    float crest = 1.0 - smoothstep(0.034 - aa, 0.072 + aa, abs(phase - 0.44));
    float seam = exp(-abs(phase - 0.56) * 43.0);
    float thread = (exp(-abs(phase - 0.62) * 70.0) + 0.70 * exp(-abs(phase - 0.35) * 82.0)) * SkyTime.z;
    float sheen = 0.30 + 0.70 * smoothstep(-0.75, 0.85, dot(p, normalize(vec3(-0.38, 0.47, 0.79))));
    vec3 ink = mix(vec3(0.092, 0.10, 0.145), vec3(0.145, 0.153, 0.213), 0.5 + 0.5 * sin(field * 7.2));
    vec3 silk = ink + sheen * (shoulder * vec3(0.105, 0.13, 0.21)
        + crest * vec3(0.28, 0.32, 0.50) + thread * vec3(0.21, 0.24, 0.38));
    silk *= 1.0 - seam * 0.42;
    vec3 sky = mix(ink, silk, smoothstep(0.0, 0.82, Appearance.z));
    sky += 0.10 * Environment.x * vec3(0.40, 0.48, 0.80) * pow(max(dot(d, pole), 0.0), 12.0);
    return sky + stars(d, SkyTime.x) * (0.32 - 0.15 * shoulder);
}

vec3 design(int preset, vec3 d, float time) {
    if (preset == 0) return causticsSky(d, time);
    if (preset == 1) return sunsetSky(d, time);
    if (preset == 2) return nightSky(d, time);
    if (preset == 3) return winterSky(d, time);
    if (preset == 4) return summerSky(d, time);
    if (preset == 5) return auroraSky(d, time);
    if (preset == 6) return nebulaSky(d, time);
    if (preset == 7) return stormSky(d, time);
    return silkSky(d, time);
}

vec3 lowerAtmosphere(vec3 d, float time) {
    float depth = 1.0 - exp(6.6 * d.y);
    vec2 p = d.xz * (3.4 - 4.7 * d.y) + vec2(d.y * 1.5, d.y * 4.1);
    vec2 wind = time * vec2(0.008, -0.003);
    float mass = cloudNoise(p + wind);
    float strata = noise(vec2(p.x + p.y * 0.3, p.y * 0.36 - d.y * 15.0) + wind * 0.7);
    float cloud = smoothstep(0.32, 0.75, mass * 0.68 + strata * 0.32) * Appearance.z;
    vec3 air = Horizon.rgb * mix(vec3(0.66, 0.71, 0.77), vec3(1.025, 1.02, 1.0), cloud);
    return mix(Horizon.rgb, air, depth);
}

void main() {
    vec3 d = normalize(skyDirection);
    float s = sin(SkyTime.w);
    float c = cos(SkyTime.w);
    d.xz = mat2(c, s, -s, c) * d.xz;
    float time = Appearance.w;
    int current = int(Transition.y + 0.5);
    vec3 color;
    if (d.y < 0.0) {
        color = lowerAtmosphere(d, time);
    } else {
        color = design(current, d, time);
        if (Transition.z < 0.999 && Transition.x != Transition.y) {
            vec3 previous = design(int(Transition.x + 0.5), d, time);
            color = mix(previous, color, Transition.z);
        }
        color = mix(Horizon.rgb, color, smoothstep(0.0, 0.075, d.y));
    }
    float luma = dot(color, vec3(0.2126, 0.7152, 0.0722));
    color = mix(vec3(luma), color, Appearance.y) * Appearance.x;
    fragColor = vec4(clamp(color, 0.0, 1.0), Transition.w);
}
