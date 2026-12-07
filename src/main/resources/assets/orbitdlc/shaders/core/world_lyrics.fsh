#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D Sampler0;
layout(location = 0) in vec2 texCoord;
layout(location = 1) in vec4 vertexColor;
layout(location = 2) flat in vec3 lyricsSettings;
layout(location = 0) out vec4 fragColor;

void main() {
    vec4 masks = texture(Sampler0, texCoord);
    float core = masks.a;
    float softness = clamp((lyricsSettings.y - 0.35) / 1.5, 0.0, 1.0);
    float halo = min(0.84, mix(masks.r, masks.g * 1.45, softness) * lyricsSettings.x * 1.4);
    float highlight = 1.0 - smoothstep(lyricsSettings.z - 0.004, lyricsSettings.z + 0.004, texCoord.x);
    vec3 face = mix(vertexColor.rgb * 0.54, mix(vertexColor.rgb, vec3(1.0), 0.22), highlight);
    vec3 glow = mix(vertexColor.rgb, vec3(0.75, 0.62, 1.0), 0.24);
    float outside = halo * (1.0 - core);
    float alpha = core + outside;
    float opacity = alpha * vertexColor.a;
    if (opacity < 0.005) discard;
    fragColor = vec4((face * core + glow * outside) / alpha, opacity);
}
