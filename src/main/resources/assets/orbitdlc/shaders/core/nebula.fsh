#version 330
#extension GL_ARB_separate_shader_objects : require
layout(location = 0) in vec2 TexCoord;
layout(location = 0) out vec4 fragColor;

layout(std140) uniform Aurora {
    mat4 InverseViewProjection;
    vec4 BearingTimeVisibility;
    vec4 CameraAndHeight;
    vec4 Geometry;
    vec4 Light;
    vec4 BaseColor;
    vec4 MiddleColor;
    vec4 TipColor;
};

float ribbon(float x, float t, float seed) {
    return sin(x * .007 + t * .37 + seed) * 136.0
         + sin(x * .018 - t * .25 + seed * 1.3) * 47.0
         + sin(x * .039 + t * .53 - seed) * 16.0;
}

float random1(float i) {
    return fract(sin(i * 127.1 + 23.5) * 43758.5453);
}

float noise1(float x) {
    float f = fract(x);
    return mix(random1(floor(x)), random1(floor(x) + 1.0), f * f * (3.0 - 2.0 * f));
}

void main() {
    vec4 point = InverseViewProjection * vec4(TexCoord * 2.0 - 1.0, 1.0, 1.0);
    vec3 ray = normalize(point.xyz);
    vec2 forward = BearingTimeVisibility.xy;
    float facing = dot(ray.xz, forward);
    if (facing < .13 || ray.y < -.28 || ray.y > .94) discard;

    float across = dot(ray.xz, vec2(-forward.y, forward.x));
    float origin = CameraAndHeight.x;
    float t = BearingTimeVisibility.z;
    float angularFade = smoothstep(.13, .42, facing) * (1.0 - smoothstep(.82, .94, ray.y));
    vec3 emission = vec3(0.0);
    float total = 0.0;
    for (int layer = 0; layer < int(Geometry.w); layer++) {
        float index = float(layer);
        float seed = index * 2.21 + .7;
        float depth = Geometry.x * (1.0 + index * .26);
        // Intersect the view ray with a folded vertical sheet in world space.
        for (int i = 0; i < 4; i++) {
            float x = origin + across * (depth / facing);
            float folded = Geometry.x * (1.0 + index * .26) + ribbon(x, t, seed) * Geometry.y;
            depth = mix(depth, folded, .52);
        }
        float distance = depth / facing;
        float along = origin + across * distance;
        float foldRise = sin(along * .010 + seed + t * .27) * 33.0
                       + sin(along * .019 - t * .18 + seed * 2.0) * 13.0;
        float base = CameraAndHeight.z + index * 41.0 + foldRise * (.30 + .70 * Geometry.y);
        float height = CameraAndHeight.w * (1.0 + index * .07)
                     * (.87 + .27 * sin(along * .011 - t * .24 + seed));
        float v = (CameraAndHeight.y + ray.y * distance - base) / height;
        float lower = smoothstep(-.055, .055, v);
        float veil = lower * exp(-max(0.0, v) * 3.18) * (1.0 - smoothstep(.74, 1.06, v));
        float hem = exp(-pow((v - .035) * 19.0, 2.0));
        float halo = exp(-pow((v - .08) * 4.6, 2.0)) * Light.y;
        float lean = v * sin(along * .011 + seed) * 13.0;
        float column = (along + lean) * .36 + 2.0 * sin(along * .022 + seed + t * .17);
        float threads = mix(.84, .35 + 1.10 * noise1(column) * (.65 + .54 * noise1(column * 2.26 + 19.0)), Geometry.z);
        float swells = .46 + .56 * noise1(along * .015 + seed - t * .20);
        swells *= .80 + .20 * sin(along * .057 + t * .36 + seed);
        float energy = ((veil * .68 + hem * .18) * threads + halo * .27) * swells;
        energy *= 1.11 / (1.0 + .41 * index);

        vec3 color = mix(BaseColor.rgb, MiddleColor.rgb, smoothstep(-.05, .38, v));
        color = mix(color, TipColor.rgb, smoothstep(.26, .72, v));
        color = mix(color, vec3(max(color.r, max(color.g, color.b))), hem * swells * .15);
        emission += color * energy;
        total += energy;
    }

    float opacity = 1.0 - exp(-total * Light.x * angularFade * BearingTimeVisibility.w * 1.45);
    if (opacity < .002) discard;
    fragColor = vec4(emission * (min(opacity, .86) / max(total, .001)), 0.0);
}
