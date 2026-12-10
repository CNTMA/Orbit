#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
layout(std140) uniform HandsFx {
    vec4 Flow;       // Animation time, elapsed seconds, camera displacement in UV.
    vec4 Shape;      // Flame height, speed, turbulence, trail duration.
    vec4 Light;      // Outline, glow, fill opacity, flame enabled.
    vec4 BodyColor;  // Selected RGB and camera trail enabled.
    vec4 CameraTravel; // Instant radial shift, accumulated UV lag, accumulated radial lag.
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

float cellHash(vec2 cell) {
    vec3 hash = fract(cell.xyx * vec3(0.1031, 0.1030, 0.0973));
    hash += dot(hash, hash.yzx + 33.33);
    return fract((hash.x + hash.y) * hash.z);
}

float noise(vec2 p) {
    vec2 cell = floor(p);
    vec2 f = fract(p);
    vec2 w = f * f * (3.0 - 2.0 * f);
    return mix(mix(cellHash(cell), cellHash(cell + vec2(1.0, 0.0)), w.x),
               mix(cellHash(cell + vec2(0.0, 1.0)), cellHash(cell + 1.0), w.x), w.y);
}

vec4 history(vec2 uv) {
    if (any(lessThan(uv, vec2(0.0))) || any(greaterThan(uv, vec2(1.0)))) return vec4(0.0);
    return texture(Sampler1, uv);
}

void main() {
    vec2 fullSize = vec2(textureSize(Sampler0, 0));
    vec2 isotropic = vec2(fullSize.y / fullSize.x, 1.0);
    vec2 p = texCoord / isotropic;
    float dt = clamp(Flow.y, 0.0, 0.10);
    float t = Flow.x;
    float height = clamp(Shape.x, 0.0, 1.0);
    float turbulence = clamp(Shape.z, 0.0, 1.0);

    // Narrow streams rise at different speeds; the lower-frequency current bends
    // their tips. Backtracing samples the previous image of the actual hands.
    float eddy = noise(p * vec2(8.0, 12.0) - vec2(t * 0.26, t * 1.25));
    float stream = noise(p * vec2(24.0, 7.0) + vec2(eddy * 2.1, -t * 0.88));
    float curling = sin(p.y * 22.0 + p.x * 9.0 - t * 1.61 + 5.8 * eddy);
    float jets = mix(0.49, smoothstep(0.20, 0.77, stream), sqrt(turbulence));
    vec2 velocity = vec2((curling * 0.75 + eddy - 0.5) * turbulence * 0.46,
                         (0.18 + 0.92 * jets) * height);
    float flowRate = 0.63 + Shape.y * 0.37;
    vec2 cameraShift = Flow.zw + (texCoord - vec2(0.5)) * CameraTravel.x;
    vec2 risingUv = texCoord - isotropic * velocity * dt * flowRate;
    // The bright roots stay close to the moving mesh. The longer-lived, cooler
    // exhaust absorbs the remaining camera motion in its own history channel.
    vec2 lastUv = risingUv - cameraShift * 0.31;
    vec3 oldHeat = history(lastUv).rgb;
    float dt60 = sqrt(dt * 60.0);
    vec2 diffusion = isotropic * (0.003 + 0.012 * Light.y) * dt60;
    vec2 otherDiagonal = vec2(diffusion.x, -diffusion.y);
    vec3 nearby = (history(lastUv + diffusion) + history(lastUv - diffusion)
                 + history(lastUv + otherDiagonal) + history(lastUv - otherDiagonal)).rgb * 0.25;

    float mask = texture(Sampler0, texCoord).a;
    // Seed a soft field around the silhouette on the very first frame. The wide
    // diffusion pass then transports that light around the hot moving plume.
    vec2 seedRadius = isotropic * (0.008 + 0.006 * Light.x);
    float neighbors = 0.25 * (texture(Sampler0, texCoord + vec2(seedRadius.x, 0.0)).a
                            + texture(Sampler0, texCoord - vec2(seedRadius.x, 0.0)).a
                            + texture(Sampler0, texCoord + vec2(0.0, seedRadius.y)).a
                            + texture(Sampler0, texCoord - vec2(0.0, seedRadius.y)).a);
    float edgeFuel = min(1.0, abs(mask - neighbors) * 3.5);
    // A backward curved streamline intersects the upper silhouette at different
    // heights along each tongue. It supplies smooth, rooted fire even through a
    // fast turn, without ever depositing a complete copy of the held object.
    float reach = height * (0.048 + 0.24 * jets);
    float upstream = 0.0;
    for (int i = 0; i < 7; i++) {
        float s = (float(i) + 0.5) / 7.0;
        vec2 path = vec2((curling * 0.54 + eddy - 0.5) * turbulence * s * s,
                          s) * reach;
        vec2 spread = isotropic * (0.0015 + s * s * 0.017) * vec2(1.0, 0.32);
        vec2 root = texCoord - isotropic * path - cameraShift * (s * 0.48);
        float softMask = 0.5 * (texture(Sampler0, root + spread).a + texture(Sampler0, root - spread).a);
        upstream += softMask * (1.35 - s * 0.70);
    }
    float plume = pow(clamp(upstream / 7.0, 0.0, 1.0), 1.37) * (1.0 - mask);
    float cooling = mix(5.1, 3.0, height) * mix(1.37, 0.69, jets);
    float quantizationLoss = max(0.51 / 255.0, dt * 0.13);
    float fuel = max(edgeFuel, plume * 0.98);
    float residual = mix(oldHeat.r, nearby.r, 0.14) * exp(-dt * cooling * flowRate) - quantizationLoss;
    // After a fast swing, the old edge cools to blue while the current edge burns white.
    float flame = max(fuel, min(residual, 0.28 + 0.72 * sqrt(fuel)));
    flame *= Light.w * smoothstep(0.0, 0.08, height);

    float tail = clamp(Shape.w, 0.0, 1.0);
    vec2 drag = cameraShift * (0.52 + 0.42 * tail);
    vec2 lastWakeUv = texCoord - drag - isotropic * velocity * dt * 0.45;
    vec2 spread = isotropic * (0.002 + 0.006 * tail) * dt60;
    vec2 crossSpread = vec2(spread.x, -spread.y);
    vec2 lag = CameraTravel.yz + (texCoord - vec2(0.5)) * CameraTravel.w;
    vec2 viewLag = lag / isotropic;
    float lagLength = length(viewLag);
    float moving = smoothstep(0.0007, 0.019, lagLength) * BodyColor.a;
    float wake = 0.0;
    if (moving > 0.001 && mask < 0.999) {
        // Integrate the swept area of this hand. Continuous injection over the
        // camera's recent path also handles turns completed between two renders.
        // Broad samples near the end dissolve the outline of the old silhouette.
        vec2 perpendicular = vec2(-viewLag.y, viewLag.x) / max(0.00001, lagLength);
        float width = min(lagLength * 0.36, 0.045);
        for (int i = 0; i < 9; i++) {
            float s = (float(i) + 0.5) / 9.0;
            float curl = curling * turbulence * width * s * s;
            vec2 sampleUv = texCoord - lag * s + isotropic * perpendicular * curl;
            vec2 offset = isotropic * perpendicular * width * (0.05 + s * s);
            float swept = 0.5 * (texture(Sampler0, sampleUv - offset).a + texture(Sampler0, sampleUv + offset).a);
            wake += swept * (1.7 - 1.4 * s);
        }
        wake = moving * (1.0 - mask) * sqrt(clamp(wake / 9.0, 0.0, 1.0));
    }
    if (BodyColor.a > 0.5 && tail > 0.001) {
        float oldWake = 0.25 * (history(lastWakeUv + spread).b + history(lastWakeUv - spread).b
                             + history(lastWakeUv + crossSpread).b + history(lastWakeUv - crossSpread).b);
        float lifetime = mix(0.079, 0.12 + 0.28 * tail, moving);
        wake = max(wake, oldWake * exp(-dt / lifetime) - quantizationLoss);
    }

    vec2 glowUv = mix(texCoord, lastUv, max(Light.w * 0.73, BodyColor.a * 0.30));
    float centerGlow = history(glowUv).g;
    float blurred = mix(centerGlow, nearby.g, 0.63);
    float halo = max(max(edgeFuel, neighbors * (1.0 - mask) * 0.65), max(flame, wake));
    halo = max(halo, min(0.42 + halo * 0.58, blurred * exp(-dt * 2.9) - quantizationLoss));
    fragColor = vec4(flame, halo, wake, 1.0);
}
