#version 330
#extension GL_ARB_separate_shader_objects : require

layout(location = 0) in vec2 texCoord;
layout(location = 1) in vec4 tint;
layout(location = 0) out vec4 fragColor;

void main() {
    if (texCoord.y < 0.0) {
        float height = clamp(texCoord.x, 0.0, 1.0);
        float ink = mix(0.83, 0.42, smoothstep(0.0, 0.76, height)) + 0.17 * height * height;
        fragColor = vec4(tint.rgb, tint.a * ink);
    } else {
        float d = abs(texCoord.x);
        float aa = clamp(0.5 * fwidth(texCoord.x), 0.04, 1.0);
        float line = 1.0 - smoothstep(1.0 - aa, 1.0 + aa, d);
        float bloom = texCoord.y;
        float haloWidth = 0.9 + 1.95 * bloom;
        float halo = 0.65 * bloom * exp(-0.5 * d * d / (haloWidth * haloWidth));
        float alpha = line + (1.0 - line) * halo;
        vec3 emission = mix(tint.rgb, vec3(1.0), 0.44 * line);
        fragColor = vec4(emission, tint.a * alpha);
    }
}
