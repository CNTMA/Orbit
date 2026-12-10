#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
layout(location = 0) in vec2 localPos;
layout(location = 1) flat in vec2 halfSize;
layout(location = 2) flat in vec4 tint;
layout(location = 3) flat in ivec2 shape;
layout(location = 4) noperspective in vec2 sceneUv;
layout(location = 0) out vec4 fragColor;

void main() {
    float r = min(float(shape.x) / 16.0, min(halfSize.x, halfSize.y));
    vec2 q = abs(localPos) - halfSize + r;
    float d = length(max(q, vec2(0.0))) + min(max(q.x, q.y), 0.0) - r;
    // The pixel-heart rows share edges. Only soften the silhouettes with rounded corners.
    float coverage = r == 0.0 ? 1.0 : clamp(0.5 - d / max(fwidth(d), 0.0001), 0.0, 1.0);
    if (coverage <= 0.0) discard;

    vec4 color = tint;
    if (shape.y == 1 || shape.y == 2) {
        vec2 face = 8.0 * clamp(0.5 * (localPos / halfSize + 1.0), 0.0, 0.99999);
        color = texture(Sampler0, (face + vec2(8.0)) / 64.0);
        if (shape.y == 2) {
            vec4 hat = texture(Sampler0, (face + vec2(40.0, 8.0)) / 64.0);
            color.rgb = mix(color.rgb, hat.rgb, hat.a);
            color.a = hat.a + color.a * (1.0 - hat.a);
        }
    } else if (r > 0.0) {
        float depth = -d;
        float bevel = 1.0 - smoothstep(0.0, r * 0.68, depth);
        vec2 gradient = vec2(dFdx(d), dFdy(d));
        float unitsPerPixel = max(length(gradient), 0.0001);
        vec2 normal = gradient / unitsPerPixel;
        vec2 normalUv = normal.x * dFdx(sceneUv) + normal.y * dFdy(sceneUv);
        float bend = min(24.0, 0.76 * r / unitsPerPixel) * bevel;
        vec2 offset = normalUv * bend;
        vec3 scene;
        scene.r = texture(Sampler1, sceneUv - offset * 1.17).r;
        scene.g = texture(Sampler1, sceneUv - offset).g;
        scene.b = texture(Sampler1, sceneUv - offset * 0.86).b;
        float luminance = dot(scene, vec3(0.2126, 0.7152, 0.0722));
        float transmission = mix(0.59, 0.34, smoothstep(0.22, 0.86, luminance));
        if (shape.y == 3) transmission *= 0.52;
        color.rgb = mix(tint.rgb * 0.68, scene, transmission + 0.19 * bevel);
        float pxDepth = depth / unitsPerPixel;
        float rim = exp(-pxDepth / max(0.85, 0.24 / unitsPerPixel));
        float highlight = max(dot(normal, vec2(-0.57, 0.82)), 0.0);
        float topGloss = exp(-(localPos.y + halfSize.y) / (r * 0.36));
        color.rgb += mix(vec3(0.82, 0.94, 1.0), tint.rgb, 0.20)
                   * (rim * (0.20 + 0.49 * highlight * highlight) + 0.10 * topGloss);
    }
    if (color.a <= 0.0) discard;
    fragColor = vec4(color.rgb, color.a * coverage);
}
