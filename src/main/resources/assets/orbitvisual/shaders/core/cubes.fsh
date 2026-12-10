#version 330
#extension GL_ARB_separate_shader_objects : require
layout(location = 0) in vec2 texCoord;
layout(location = 1) in vec4 tint;
layout(location = 0) out vec4 fragColor;

void main() {
    if (texCoord.x > 2.0) {
        vec2 p = texCoord - vec2(4.0, 0.0);
        float haze = exp(-4.6 * dot(p,p)) * (1.0 - smoothstep(0.75, 1.0, length(p)));
        fragColor = vec4(tint.rgb, tint.a * haze * 0.68);
    } else {
        vec2 edge = 1.0 - abs(texCoord);
        vec2 pixel = edge / max(fwidth(texCoord), vec2(0.0001));
        float d = min(pixel.x, pixel.y);
        float line = 1.0 - smoothstep(0.0, 1.18, d);
        float bloom = exp(-0.74 * max(d, 0.0));
        float facing = gl_FrontFacing ? 1.0 : 0.49;
        vec3 color = mix(tint.rgb, vec3(0.90, 0.98, 1.0), facing * line * 0.73);
        float fill = 0.045 + 0.057 * (0.5 + 0.5 * texCoord.y);
        fragColor = vec4(color, tint.a * facing * clamp(fill + 0.66 * line + 0.26 * bloom, 0.0, 1.0));
    }
}
