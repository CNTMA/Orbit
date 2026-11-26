#version 330
#extension GL_ARB_separate_shader_objects : require

layout(location = 0) out vec4 fragColor;
uniform sampler2D SceneSampler;
uniform sampler2D DepthSampler;
uniform sampler2D SealSampler;

struct CircleData {
    vec4 originAndProgress;
    vec4 colorAndRadius;
    vec4 fxParams;
};

layout(std140) uniform WorldJumpCircleUniforms {
    mat4 InverseViewProjection;
    vec4 ScreenParams;
    CircleData Circles[16];
};

vec3 unproject(vec2 uv, float depth) {
    float z = mix(depth * 2.0 - 1.0, depth, ScreenParams.x);
    vec4 world = InverseViewProjection * vec4(uv * 2.0 - 1.0, z, 1.0);
    return world.xyz / world.w;
}

float gaussian(float value) { return exp(-value * value); }

float hashCell(vec3 cell) {
    cell = fract(cell * vec3(0.1031, 0.1073, 0.1137));
    cell += dot(cell, cell.yxz + 19.19);
    return fract((cell.x + cell.y) * cell.z);
}

vec3 drawSeal(CircleData circle, vec3 ray, float surfaceDepth) {
    float age = circle.originAndProgress.w;
    vec3 origin = circle.originAndProgress.xyz;
    if (abs(ray.y) <= 0.00001) return vec3(0.0);
    float plane = (origin.y + 0.025) / ray.y;
    if (plane <= 0.0 || plane > surfaceDepth + 0.04) return vec3(0.0);
    float size = circle.colorAndRadius.w * (0.30 + 0.70 * sin(age * 1.570796));
    float angle = age * 0.65;
    mat2 rotation = mat2(cos(angle), -sin(angle), sin(angle), cos(angle));
    vec2 uv = rotation * (ray.xz * plane - origin.xz) / (size * 2.0) + 0.5;
    if (any(lessThan(uv, vec2(0.0))) || any(greaterThan(uv, vec2(1.0)))) return vec3(0.0);
    float ink = textureLod(SealSampler, uv, 0.0).a;
    vec2 stepUv = 2.5 / vec2(textureSize(SealSampler, 0));
    float halo = textureLod(SealSampler, uv + vec2(stepUv.x, 0), 0.0).a
               + textureLod(SealSampler, uv - vec2(stepUv.x, 0), 0.0).a
               + textureLod(SealSampler, uv + vec2(0, stepUv.y), 0.0).a
               + textureLod(SealSampler, uv - vec2(0, stepUv.y), 0.0).a;
    float life = smoothstep(0.0, 0.08, age) * (1.0 - smoothstep(0.40, 1.0, age));
    return (mix(circle.colorAndRadius.rgb, vec3(1.0), 0.4) * ink
          + circle.colorAndRadius.rgb * halo * 0.18 * circle.fxParams.y) * life;
}

vec3 drawWave(CircleData circle, vec3 position, float facet, float footprint) {
    vec3 delta = position - circle.originAndProgress.xyz;
    float altitude = abs(delta.y);
    float reach = circle.fxParams.z;
    if (altitude >= reach) return vec3(0.0);

    float age = circle.originAndProgress.w;
    float width = circle.fxParams.x;
    float bloom = circle.fxParams.y;
    float travel = 1.0 - pow(max(1.0 - age, 0.0), 1.55);
    float front = mix(0.20, circle.colorAndRadius.w, travel);
    float distance = length(delta.xz);
    float d = distance - front;
    if (d > width * 5.4 || d < -width * 7.5) return vec3(0.0);

    float life = smoothstep(0.0, 0.07, age) * (1.0 - smoothstep(0.38, 1.0, age));
    float surface = mix(0.42, 1.0, facet) * (1.0 - smoothstep(reach * 0.48, reach, altitude));
    float angle = atan(delta.z, delta.x + 0.00001);
    float sweep = 0.5 + 0.5 * cos(angle * 3.0 - age * 11.0);
    float glints = sweep * sweep * sweep;
    vec3 tint = circle.colorAndRadius.rgb;
    vec3 coolEdge = mix(tint, tint.zxy, 0.22);
    vec3 arc = mix(coolEdge, tint, sweep);
    vec3 hotEdge = mix(arc, vec3(1.0, 0.97, 1.0), 0.68 + glints * 0.23);

    float coreWidth = width * 0.25 + footprint * 0.56;
    float crest = gaussian(d / coreWidth);
    float innerHalo = gaussian((d + width * 0.18) / (width * 0.87));
    float softHalo = gaussian(d / (width * 2.3));
    float farHalo = gaussian(d / (width * 3.75));
    float echo = gaussian((d + width * (2.6 + age)) / (width * 0.32 + footprint * 0.40));
    float wake = gaussian((d + width * 1.55) / (width * 2.25))
               * (1.0 - smoothstep(-width, width * 0.20, d));

    float cellSize = 10.0;
    vec3 grid = delta * cellSize;
    vec3 cell = floor(grid);
    float seed = hashCell(cell);
    vec2 local = fract(grid.xz) - 0.5;
    float spark = gaussian(length(local) * 5.8) * smoothstep(0.80, 0.99, seed)
                * wake * (0.40 + 0.60 * glints) * facet;

    vec3 direct = hotEdge * crest * (0.82 + 0.36 * glints)
                + arc * (echo * 0.23 + wake * 0.11 + spark * 0.58);
    vec3 glow = arc * (innerHalo * 0.49 + softHalo * 0.23 + farHalo * 0.10)
              * bloom * (0.76 + 0.24 * sweep);
    return (direct + glow) * life * surface;
}

void main() {
    ivec2 pixel = ivec2(gl_FragCoord.xy);
    vec2 uv = gl_FragCoord.xy / vec2(textureSize(SceneSampler, 0));
    float depth = texelFetch(DepthSampler, pixel, 0).r;
    bool hasSurface = depth > 0.000001;
    vec3 position = unproject(uv, max(depth, 0.00001));
    vec3 ray = normalize(unproject(uv, 0.5));
    float surfaceDepth = hasSurface ? length(position) : 1000.0;

    // Attenuate the wave on risers without breaking the ring at block-height changes.
    vec3 dx = dFdx(position);
    vec3 dy = dFdy(position);
    vec3 normal = cross(dx, dy);
    float normalLength = length(normal);
    float facet = normalLength > 0.000001 ? abs(normal.y) / normalLength : 1.0;
    float footprint = clamp(max(length(dx.xz), length(dy.xz)), 0.005, 0.085);
    vec3 emission = vec3(0.0);
    for (int i = 0; i < int(ScreenParams.y); i++) {
        CircleData circle = Circles[i];
        if (circle.fxParams.w > 0.5) emission += drawSeal(circle, ray, surfaceDepth);
        else if (hasSurface) emission += drawWave(circle, position, facet, footprint);
    }
    if (any(isnan(emission)) || any(isinf(emission)) || max(emission.r, max(emission.g, emission.b)) < 0.002) discard;
    vec4 scene = texelFetch(SceneSampler, pixel, 0);
    fragColor = vec4(scene.rgb + emission, scene.a);
}
