#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D Sampler0;
layout(location = 0) in vec2 texCoord;
layout(location = 1) in vec4 tint;
layout(location = 0) out vec4 fragColor;

void main() {
    vec4 sprite = texture(Sampler0, texCoord);
    float alpha = tint.a * sprite.a;
    if (alpha < 0.004) discard;
    vec3 core = mix(tint.rgb, vec3(1.0), 0.10 * sprite.a * sprite.a);
    fragColor = vec4(sprite.rgb * core, alpha);
}
