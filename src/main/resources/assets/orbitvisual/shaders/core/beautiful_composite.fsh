#version 330
#extension GL_ARB_separate_shader_objects : require
#include <orbitvisual:beautiful_light.glsl>

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
uniform sampler2D Sampler2;
uniform sampler2D LightVolume;
layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void main() {
    vec4 original = texture(Sampler0, texCoord);
    float depth = texture(Sampler1, texCoord).r;
    vec3 hit = worldHit(texCoord, depth);
    float key = depthKey(surfaceDistance(hit, depth));
    vec3 normal = cross(dFdx(hit), dFdy(hit));
    normal *= inversesqrt(max(dot(normal, normal), 1e-12));
    if (dot(normal, hit) > 0.0) normal = -normal;
    ivec2 size = textureSize(Sampler2, 0);
    vec2 coord = texCoord * vec2(size) - .5;
    ivec2 base = ivec2(floor(coord));
    vec2 f = fract(coord);
    vec3 radiance = vec3(0);
    float sum = 0.0;
    // Bilateral reconstruction keeps light shafts behind nearby silhouettes at reduced resolutions.
    for (int y = 0; y < 2; y++) for (int x = 0; x < 2; x++) {
        vec4 tap = texelFetch(Sampler2, clamp(base + ivec2(x,y), ivec2(0), size - 1), 0);
        float bilinear = (x == 0 ? 1.0-f.x : f.x) * (y == 0 ? 1.0-f.y : f.y);
        float w = bilinear * exp(-48.0 * abs(key - tap.a));
        radiance += tap.rgb * w;
        sum += w;
    }
    radiance /= max(.012, sum);
    vec3 c = original.rgb;
    float luma = dot(c, LUMA);
    float chroma = max(c.r, max(c.g, c.b)) - min(c.r, min(c.g, c.b));
    vec3 vivid = mix(vec3(luma), c, 1.20 - .12 * chroma);
    float curve = .19 * (luma - .40) * (1.0 - luma) * smoothstep(.0, .20, luma);
    vec3 balance = mix(vec3(.955, .986, 1.060), vec3(1.055, 1.017, .967), smoothstep(.12, .80, luma));
    vec3 graded = (vivid + curve) * balance;
    c = mix(c, graded, LightTintAndGrade.w);
    if (EyeInVolume.w > .5 && depth > .000001 && Effects.x > 0.0) {
        vec3 p = EyeInVolume.xyz + hit + normal * .58 + Sun.xyz * .15;
        float region = fieldWeight(p);
        if (region > 0.0) {
            vec3 field = localLight(LightVolume, p);
            float exposure = Sun.w * Effects.x * region * field.g * (1.0 - .78 * field.b);
            float facing = max(dot(normal, Sun.xyz), 0.0);
            // Cool transmitted skylight in the shade and warm direct light on the lit face.
            vec3 shade = vec3(-.25, -.20, -.10) * (1.0 - field.r);
            vec3 sunlit = (LightTintAndGrade.rgb * .43 - vec3(.15)) * facing * field.r;
            c *= 1.0 + exposure * (shade + sunlit);
        }
    }
    c += (1.0 - clamp(c, 0.0, 1.0)) * (1.0 - exp(-radiance * 1.45));
    fragColor = vec4(clamp(c, 0.0, 1.0), original.a);
}
