#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
layout(std140) uniform HandsFx {
    vec4 Flow;
    vec4 Shape;
    vec4 Light;
    vec4 BodyColor;
    vec4 CameraTravel;
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

float coverage(vec2 uv) {
    return texture(Sampler0, uv).a;
}

void main() {
    vec4 hand = texture(Sampler0, texCoord);
    vec3 heat = texture(Sampler1, texCoord).rgb;
    if (max(hand.a, max(heat.r, max(heat.g, heat.b))) < 0.002) discard;

    vec2 screen = vec2(textureSize(Sampler0, 0));
    vec2 radial = (vec2(screen.y / screen.x, 1.0) / 1080.0) * (0.5 + 6.0 * Light.x);
    vec2 diagonal = radial * 0.707107;
    vec2 mirrored = vec2(-diagonal.x, diagonal.y);
    float ringMask = (coverage(texCoord + vec2(radial.x, 0.0)) + coverage(texCoord - vec2(radial.x, 0.0))
                    + coverage(texCoord + vec2(0.0, radial.y)) + coverage(texCoord - vec2(0.0, radial.y))
                    + coverage(texCoord + diagonal) + coverage(texCoord - diagonal)
                    + coverage(texCoord + mirrored) + coverage(texCoord - mirrored)) * 0.125;
    float border = smoothstep(0.035, 0.31, abs(ringMask - hand.a)) * smoothstep(0.0, 0.12, Light.x);

    float flame = Light.w * heat.r;
    float wake = BodyColor.a * heat.b;
    float halo = smoothstep(0.018, 0.83, heat.g) * Light.y;
    float whiteHot = max(smoothstep(0.24, 0.79, flame), 0.57 * smoothstep(0.24, 0.90, wake));
    vec3 color = BodyColor.rgb;
    vec3 incandescent = mix(color, vec3(1.0), 0.985);
    vec3 auraColor = mix(mix(color, vec3(0.90, 0.96, 1.0), 0.27 + halo * 0.18), incandescent,
                         max(whiteHot, border));
    float fireAlpha = smoothstep(0.025, 0.80, flame);
    float wakeAlpha = 0.87 * smoothstep(0.015, 0.88, wake);
    float auraAlpha = max(max(border, fireAlpha), max(wakeAlpha, halo * 0.83));

    // Keep the original model and its texture recoverable with the fill slider.
    // The thin white rim slightly overlaps the interior so a one-pixel item
    // detail remains connected to its external glow during an equip animation.
    vec3 vanilla = hand.rgb / max(hand.a, 0.001);
    float shade = 1.07 + 0.07 * texCoord.y + 0.038 * sin(texCoord.y * 13.0 + texCoord.x * 4.3 + Flow.x * 0.8);
    vec3 fill = mix(vanilla, color * shade, Light.z);
    fill = mix(fill, incandescent, border * 0.80);
    float alpha = hand.a + (1.0 - hand.a) * auraAlpha;
    if (alpha < 0.002) discard;
    vec3 premultiplied = hand.a * fill + (1.0 - hand.a) * auraAlpha * auraColor;
    fragColor = vec4(premultiplied / alpha, alpha);
}
