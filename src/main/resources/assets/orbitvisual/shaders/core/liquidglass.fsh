#version 330
#extension GL_ARB_separate_shader_objects : require

// LiquidGlass from the supplied design resources, adapted to RenderPearl's GUI pipeline.
uniform sampler2D Sampler0;

layout(location = 0) in vec2 localPos;
layout(location = 1) in vec4 tint;
layout(location = 2) flat in vec2 halfSize;
layout(location = 3) in vec2 screenUv;
layout(location = 0) out vec4 fragColor;

#ifdef HUD_GLASS
const float Radius = 11.0;
#elif defined(SMALL_GLASS)
const float Radius = 8.0;
#else
const float Radius = 13.0;
#endif
const float CornerSmoothness = 2.0;
const float BaseAlpha = 0.97;
const float Saturation = 1.1;

float roundedBoxSDF(vec2 p, vec2 b, float radius, float smoothness) {
    float r = min(radius, min(b.x, b.y) * smoothness * 0.5);
    vec2 q = abs(p) - b + r;
    vec2 positive = max(q, 0.0);
    float len = pow(pow(positive.x, smoothness) + pow(positive.y, smoothness), 1.0 / smoothness);
    return min(max(q.x, q.y), 0.0) + len - r;
}

void main() {
    vec2 extent = max(halfSize - 0.75, vec2(0.01));
    float shortAxis = min(extent.x, extent.y);
#ifdef HUD_GLASS
    // Scale the bevel with the shorter side, from compact bars to the large HUD editor.
    float radius = min(Radius, shortAxis * 0.68);
#else
    float radius = Radius;
#endif
    float sdCover = roundedBoxSDF(localPos, extent, radius, CornerSmoothness);
    float sdfPixel = max(fwidth(sdCover), 0.0001);
    vec2 uvPerUnit = fwidth(screenUv) / max(fwidth(localPos), vec2(0.000001));
    float alpha = clamp(0.5 - sdCover / sdfPixel, 0.0, 1.0);
    if (alpha < 0.001) discard;

    float depth = max(-sdCover, 0.0);
    float thickness = min(24.0, shortAxis * 0.84);
    float shoulder = 1.0 - smoothstep(0.0, thickness, depth);
    vec2 gradient = vec2(
        roundedBoxSDF(localPos + vec2(0.75, 0.0), extent, radius, CornerSmoothness) -
        roundedBoxSDF(localPos - vec2(0.75, 0.0), extent, radius, CornerSmoothness),
        roundedBoxSDF(localPos + vec2(0.0, 0.75), extent, radius, CornerSmoothness) -
        roundedBoxSDF(localPos - vec2(0.0, 0.75), extent, radius, CornerSmoothness));
    vec2 normal = gradient / max(length(gradient), 0.001);
#ifdef HUD_GLASS
    // The shallow curvature in the centre keeps scene details moving with even a narrow strip.
    vec2 lens = (localPos / extent) * min(2.4, shortAxis * 0.15);
    lens += normal * shoulder * min(10.0 + 1.15 * thickness, shortAxis * 1.55);
    vec2 refractDir = -lens * vec2(1.0, -1.0) * uvPerUnit;
#else
    vec2 refractDir = -normal * vec2(1.0, -1.0) * uvPerUnit * shoulder * (10.0 + 1.15 * thickness);
#endif

    vec3 col;
    col.r = texture(Sampler0, screenUv + refractDir * 1.28).r;
    col.g = texture(Sampler0, screenUv + refractDir).g;
    col.b = texture(Sampler0, screenUv + refractDir * 0.74).b;

    float luma = dot(col, vec3(0.2126, 0.7152, 0.0722));
    col = mix(vec3(luma), col, Saturation * 1.15);
    vec2 panel = localPos + halfSize;
    float facing = dot(normal, normalize(vec2(-0.56, -0.83)));
    float keyLight = max(facing, 0.0);
    float bounce = max(-facing, 0.0);
    float crown = pow(keyLight, 3.0);
    float rim = exp(-depth * 1.32);
    float innerLip = exp(-abs(depth - 2.6) * 0.82);
    float gloss = exp(-panel.y / min(18.0, halfSize.y)) * (0.32 + 0.68 * (1.0 - panel.x / (2.0 * halfSize.x)));
#ifdef HUD_GLASS
    vec3 glassTint = mix(vec3(0.038, 0.067, 0.093), tint.rgb * 0.17, 0.28);
    vec3 reflection = mix(vec3(0.85, 0.95, 1.0), tint.rgb, 0.26);
    // Preserve the bright side wall of the lens while keeping white lettering legible against sky or snow.
    float transmission = mix(0.62, 0.43, smoothstep(0.32, 0.95, luma));
    col = mix(glassTint, col * vec3(0.86, 0.92, 0.98), mix(transmission, 0.85, shoulder));
    // The highlight spans at least one framebuffer pixel even when the widget is scaled down in HUD Studio.
    float pixel = max(sdfPixel, 0.25);
    float edgeRim = exp(-depth / max(0.9, pixel));
    float lipWidth = min(2.8, 0.28 * shortAxis);
    float lip = exp(-abs(depth - lipWidth) / max(0.92, pixel));
    col += reflection * (edgeRim * (0.20 + 0.54 * crown) + 0.18 * lip * bounce + 0.12 * gloss);
#elif defined(SMALL_GLASS)
    vec3 surface = tint.rgb * 0.37 + vec3(0.016);
    vec3 highlight = mix(vec3(0.70, 0.78, 0.88), tint.rgb, 0.45);
    col = mix(surface, col * 0.52 + surface * 0.51, 0.43 + shoulder * 0.38);
    col += highlight * (0.29 * rim * (0.22 + 0.78 * crown) + 0.085 * innerLip * bounce + 0.042 * gloss);
#elif defined(SIDE_PANEL)
    vec3 surface = tint.rgb * 0.34 + vec3(0.014);
    col = mix(surface, col * 0.54 + surface * 0.47, 0.54 + shoulder * 0.35);
    if (panel.y < 38.0) col *= 0.76;
    col += mix(vec3(0.70, 0.81, 0.92), tint.rgb, 0.35)
        * (0.32 * rim * (0.2 + 0.8 * crown) + 0.093 * innerLip * bounce + 0.068 * gloss);
#else
    col = col * 0.34 + tint.rgb * 0.33;
    col += mix(vec3(0.58, 0.74, 0.9), tint.rgb, 0.32)
        * (0.21 * rim * (0.23 + crown * 0.77) + 0.07 * innerLip * bounce + 0.035 * gloss);
    if (panel.x < 190.0 || panel.y < 62.0) col *= 0.68;
    if (abs(panel.x - 190.0) < 0.6 || abs(panel.y - 62.0) < 0.6 && panel.x < 190.0
            || abs(panel.y - 525.0) < 0.6 && panel.x < 190.0) col *= 0.77;
#endif
    fragColor = vec4(col, alpha * BaseAlpha * tint.a);
}
