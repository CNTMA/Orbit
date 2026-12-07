#version 330
#extension GL_ARB_separate_shader_objects : require
#include <orbitdlc:clouds.glsl>

layout(location = 0) in vec2 TexCoord;
layout(location = 0) out vec4 fragColor;
uniform sampler2D CloudSampler;

void main() {
    vec3 ray = normalize(cloudUnproject(TexCoord, 1.0));
    vec2 interval = cloudInterval(ray);
    float depth = min(interval.y, cloudTerrainDistance(TexCoord));
    if (depth <= interval.x || isnan(depth)) discard;

    // Filter only within the same depth neighborhood to retain the edges of nearby blocks.
    ivec2 size = textureSize(CloudSampler, 0);
    vec2 position = TexCoord * vec2(size) - 0.5;
    ivec2 origin = ivec2(floor(position));
    vec2 blend = fract(position);
    vec4 cloud = vec4(0.0);
    float total = 0.0;
    for (int y = 0; y < 2; ++y) {
        for (int x = 0; x < 2; ++x) {
            ivec2 pixel = clamp(origin + ivec2(x, y), ivec2(0), size - 1);
            vec2 sampleUv = (vec2(pixel) + 0.5) / vec2(size);
            float sampleDepth = min(interval.y, cloudTerrainDistance(sampleUv));
            float weight = mix(1.0 - blend.x, blend.x, float(x)) * mix(1.0 - blend.y, blend.y, float(y));
            weight *= 1.0 - smoothstep(5.0, 18.0, abs(depth - sampleDepth));
            cloud += texelFetch(CloudSampler, pixel, 0) * weight;
            total += weight;
        }
    }
    if (total < 0.001 || cloud.a < 0.001) discard;
    fragColor = vec4(cloud.rgb / cloud.a, cloud.a / total);
}
