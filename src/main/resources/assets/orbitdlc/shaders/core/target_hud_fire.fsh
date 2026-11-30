#version 330
#extension GL_ARB_separate_shader_objects : require

layout(location = 0) in vec2 TexCoord;
layout(location = 0) out vec4 OutColor;
uniform sampler2D Scene;
uniform sampler2D Depth;
layout(std140) uniform TargetFire {
    mat4 Inverse;
    vec4 Settings;
    vec4 Tint;
    vec4 Bounds;
    vec4 Target;
    vec4 Details;
    vec4 Samples[42];
};

vec3 unproject(float depth) {
    vec4 p = Inverse * vec4(TexCoord * 2.0 - 1.0, mix(depth * 2.0 - 1.0, depth, Settings.w), 1.0);
    return p.xyz / p.w;
}

float hash(vec3 p) {
    p = fract(p * 0.3183099 + vec3(0.17, 0.31, 0.47));
    p *= 17.0;
    return fract(p.x * p.y * p.z * (p.x + p.y + p.z));
}

float noise3(vec3 p) {
    vec3 cell = floor(p);
    vec3 u = fract(p);
    u = u * u * (3.0 - 2.0 * u);
    return mix(mix(mix(hash(cell), hash(cell + vec3(1, 0, 0)), u.x),
                   mix(hash(cell + vec3(0, 1, 0)), hash(cell + vec3(1, 1, 0)), u.x), u.y),
               mix(mix(hash(cell + vec3(0, 0, 1)), hash(cell + vec3(1, 0, 1)), u.x),
                   mix(hash(cell + vec3(0, 1, 1)), hash(cell + vec3(1, 1, 1)), u.x), u.y), u.z);
}

float turbulence(vec3 p) {
    return noise3(p) * 0.64 + noise3(p * 2.17 + 3.7) * 0.36;
}

float segmentDistance(vec3 ray, vec3 a, vec3 b, out float depth, out float along) {
    vec3 segment = b - a;
    vec3 lateral = segment - ray * dot(segment, ray);
    vec3 projected = a - ray * dot(a, ray);
    along = clamp(-dot(projected, lateral) / max(dot(lateral, lateral), 0.000001), 0.0, 1.0);
    vec3 closest = mix(a, b, along);
    depth = dot(closest, ray);
    return length(closest - ray * depth);
}

void main() {
    if (any(lessThan(TexCoord, Bounds.xy)) || any(greaterThan(TexCoord, Bounds.zw))) discard;
    vec3 ray = normalize(unproject(0.5));
    ivec2 pixel = ivec2(gl_FragCoord.xy);
    float depth = texelFetch(Depth, pixel, 0).r;
    float sceneDepth = depth > 0.000001 ? length(unproject(depth)) + 0.012 : 128.0;
    float time = Settings.y;
    float glow = 0.0;
    float heat = 0.0;
    float smoke = 0.0;
    float sparks = 0.0;

    for (int orb = 0; orb < int(Settings.x); orb++) {
        int index = orb * 7;
        vec4 sphere = Samples[index];
        float t = dot(ray, sphere.xyz);
        vec3 offset = ray * t - sphere.xyz;
        float distance = length(offset);
        float radius = sphere.w;
        if (t > 0.03 && t - radius * 3.0 < sceneDepth && distance < radius * 3.1) {
            float front = t - sqrt(max(radius * radius - distance * distance, 0.0));
            float visible = smoothstep(-0.04, 0.045, sceneDepth - front);
            float range = distance / radius;
            float pulse = 0.92 + 0.08 * sin(time * 12.0 + float(orb) * 4.19);
            glow += exp(-range * range * 0.65) * 0.78 * pulse * visible;
            if (range < 1.0 && front > 0.025) {
                vec3 normal = (ray * front - sphere.xyz) / radius;
                float cracks = turbulence(normal * 3.7 + vec3(time * 0.6, -time * 2.65, float(orb) * 2.3));
                float seam = clamp(1.0 - abs(2.0 * cracks - 1.0), 0.0, 1.0);
                float veins = seam * seam * seam * seam;
                float limb = sqrt(max(1.0 - range * range, 0.0));
                heat += (0.4 + 0.65 * veins + 0.35 * limb) * visible * pulse;
            }
            if (range < 2.4) {
                vec3 plume = offset / radius;
                plume.y *= 0.62;
                float folds = turbulence(plume * 2.75 + vec3(float(orb), -time * 5.1, time * 0.4));
                float fire = (1.0 - smoothstep(0.55, 1.5, length(plume) + folds * 0.65)) * folds;
                glow += fire * visible * 0.85 * smoothstep(-0.6, 0.25, offset.y / radius);
            }
        }

        // The samples follow the orb in world space. Older sections expand and cool into smoke.
        for (int j = 1; j < 7; j++) {
            vec4 a = Samples[index + j - 1];
            vec4 b = Samples[index + j];
            float z, u;
            float d = segmentDistance(ray, a.xyz, b.xyz, z, u);
            float age = (float(j - 1) + u) / 6.0;
            float fresh = clamp(1.0 - age, 0.0, 1.0);
            float width = mix(a.w, b.w, u);
            if (z < 0.04 || z - width >= sceneDepth || d >= width * 1.95) continue;
            float visible = smoothstep(-width * 0.7, 0.04, sceneDepth - z);
            float normalized = d / width;
            glow += exp(-normalized * normalized * 4.5) * pow(fresh, 2.2) * visible * 0.32;
            heat += exp(-normalized * normalized * 15.0) * pow(fresh, 4.0) * visible * 0.24;
            if (Details.x > 0.0 && normalized < 1.0) {
                vec3 p = ray * min(z, sceneDepth) - b.xyz;
                float curl = turbulence(p / width * 3.0 + vec3(float(orb * 7 + j), -time * 0.55, time * 0.18));
                float body = (1.0 - smoothstep(0.28, 1.0, normalized + 0.26 * (0.5 - curl)));
                smoke += body * smoothstep(0.18, 0.78, curl) * sin(age * 3.14159) * visible * 0.24;
            }
            if (Details.y > 0.0) {
                float seed = float(orb * 7 + j) * 2.399963;
                float flight = fract(time * (0.75 + fract(seed) * 0.55) + seed);
                vec3 ember = b.xyz + vec3(cos(seed + flight) * flight, flight * 0.85, sin(seed) * flight) * 0.24;
                float ez = dot(ray, ember);
                if (ez > 0.02 && ez < sceneDepth) {
                    vec3 relative = ember - ray * ez;
                    sparks += exp(-dot(relative, relative) * (2900.0 + flight * 2400.0)) * (1.0 - flight);
                }
            }
        }
    }

    if (Details.z > 0.0) {
        vec3 low = Target.xyz + vec3(0, Target.w * 0.18, 0);
        vec3 high = Target.xyz + vec3(0, Target.w * 0.91, 0);
        float t, u;
        float d = segmentDistance(ray, low, high, t, u);
        if (t > 0.05 && t - 0.34 < sceneDepth) {
            glow += exp(-d * d * 10.0) * smoothstep(-0.32, 0.05, sceneDepth - t) * 0.26;
        }
    }

    float strength = Settings.z;
    float haze = min(smoke * Details.x * Tint.a, 0.72);
    if ((glow + heat + sparks) * strength + haze < 0.0012) discard;
    vec4 scene = texelFetch(Scene, pixel, 0);
    vec3 fire = Tint.rgb;
    vec3 warmWhite = mix(fire, vec3(1.0, 0.98, 0.91), 0.78);
    vec3 smokeColor = mix(vec3(0.09, 0.087, 0.10), fire * 0.42, clamp(glow + 0.15, 0.0, 0.74));
    vec3 base = mix(scene.rgb, smokeColor, haze);
    vec3 emission = fire * glow * 0.74 + warmWhite * heat * 0.82 + warmWhite * sparks * 1.1;
    vec3 composite = base + emission * strength;
    if (any(isnan(composite)) || any(isinf(composite))) discard;
    OutColor = vec4(composite, scene.a);
}
