#version 330
#extension GL_ARB_separate_shader_objects : require
layout(location = 0) in vec2 TexCoord;
layout(location = 0) out vec4 fragColor;
uniform sampler2D DepthSampler;
layout(std140) uniform Frost {
    mat4 InverseViewProjection;
    vec4 CameraAndDepth;
    vec4 Coating;
    vec4 Style;
};

vec3 point(vec2 uv, float depth) {
    vec4 p = InverseViewProjection * vec4(uv * 2.0 - 1.0, mix(depth * 2.0 - 1.0, depth, CameraAndDepth.w), 1.0);
    return p.xyz / p.w;
}

float hash(vec2 cell) {
    vec3 p = fract(cell.xyx * vec3(.1031, .1030, .0973));
    p += dot(p, p.yzx + 33.33);
    return fract((p.x + p.y) * p.z);
}

float noise(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1, 0)), f.x),
               mix(hash(i + vec2(0, 1)), hash(i + vec2(1)), f.x), f.y);
}

vec3 gradient(vec2 uv, vec2 step, vec3 position) {
    float d0 = texture(DepthSampler, uv - step).r;
    float d1 = texture(DepthSampler, uv + step).r;
    vec3 a = d0 > 0.000001 ? position - point(uv - step, d0) : vec3(1e5);
    vec3 b = d1 > 0.000001 ? point(uv + step, d1) - position : vec3(1e5);
    return dot(a, a) < dot(b, b) ? a : b;
}

void main() {
    float depth = texture(DepthSampler, TexCoord).r;
    if (depth <= .000001) discard;
    vec3 view = point(TexCoord, depth);
    float distance = length(view);
    if (distance >= Style.x || distance < .015) discard;

    vec2 texel = 1.0 / vec2(textureSize(DepthSampler, 0));
    vec3 dx = gradient(TexCoord, vec2(texel.x, 0), view);
    vec3 dy = gradient(TexCoord, vec2(0, texel.y), view);
    vec3 n = cross(dx, dy);
    float magnitude = length(n);
    if (magnitude < 1e-9 || max(length(dx), length(dy)) > max(.23, distance * .065)) discard;
    n /= magnitude;
    if (dot(n, -view) < 0.0) n = -n;

    vec3 world = CameraAndDepth.xyz + view;
    vec3 normal = abs(n);
    vec2 uv = normal.y >= max(normal.x, normal.z) ? world.xz
            : normal.x > normal.z ? world.zy : world.xy;
    float top = smoothstep(-.12, .86, n.y);
    float side = (1.0 - top) * Coating.y * mix(.22, .88, smoothstep(-.94, -.12, n.y));
    float layers = noise(uv * 1.9) * .58 + noise(uv * 5.7 + 13.0) * .29 + noise(uv * 15.0) * .13;
    float edge = 1.0 - smoothstep(.007, .20, abs(fract(world.y + .5) - .5));
    float threshold = .72 - .58 * Coating.x;
    float deposit = smoothstep(threshold - .13, threshold + .20, layers + edge * side * .16);
    float reach = (1.0 - smoothstep(Style.x * .64, Style.x, distance));
    float mask = min(1.0, top + side) * deposit * Coating.x * reach;

    vec2 grid = uv * 26.0;
    vec2 cell = floor(grid);
    vec2 seed = vec2(hash(cell + 41.0), hash(cell + 83.0));
    vec2 p = fract(grid) - mix(vec2(.23), vec2(.77), seed);
    float sharpness = (1.0 - smoothstep(6.0, 37.0, distance));
    float diamond = 1.0 - smoothstep(.06, .34, abs(p.x) + abs(p.y) * 1.3);
    float fleck = diamond * Coating.z * sharpness;
    vec3 halfVector = normalize(vec3(.42, .79, -.44) - normalize(view));
    float flash = pow(max(.0, dot(n, halfVector)), 6.0) * step(.86, seed.x)
            * fleck * Coating.w * mix(.32, 1.0, Style.z);

    vec3 frostDay = mix(vec3(.99, .97, .93), vec3(.75, .91, 1.0), Style.y);
    vec3 frostNight = mix(vec3(.36, .43, .54), vec3(.27, .40, .61), Style.y);
    vec3 color = mix(frostNight, frostDay, Style.z) * mix(.75, 1.0, layers);
    color += vec3(.18, .24, .29) * (fleck * .28 + flash);
    float opacity = mask * (.64 + .24 * top + .15 * fleck) + flash * reach * deposit * .36;
    if (opacity < .002) discard;
    fragColor = vec4(color, clamp(opacity, 0.0, .94));
}