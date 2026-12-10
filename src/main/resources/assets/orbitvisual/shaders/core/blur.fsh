#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D Sampler0;
layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void main() {
    vec2 stepSize = vec2(1.0) / vec2(textureSize(Sampler0, 0));
#ifdef HORIZONTAL
    vec2 stepUv = vec2(stepSize.x * 4.5, 0.0);
#elif defined(QUARTER_SIZE)
    vec2 stepUv = vec2(0.0, stepSize.y * 1.125);
#else
    vec2 stepUv = vec2(0.0, stepSize.y * 2.25);
#endif
    vec3 value = texture(Sampler0, texCoord).rgb * 0.227027;
    value += (texture(Sampler0, texCoord + stepUv * 1.384615).rgb
            + texture(Sampler0, texCoord - stepUv * 1.384615).rgb) * 0.316216;
    value += (texture(Sampler0, texCoord + stepUv * 3.230769).rgb
            + texture(Sampler0, texCoord - stepUv * 3.230769).rgb) * 0.070270;
    fragColor = vec4(value, 1.0);
}
