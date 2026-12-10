#version 330
#extension GL_ARB_separate_shader_objects : require

layout(location = 0) in vec2 localPos;
layout(location = 1) in vec4 flakeColor;
layout(location = 0) out vec4 fragColor;

float twig(vec2 p, vec2 a, vec2 b) {
    vec2 axis = b - a;
    return length(p - a - axis * clamp(dot(p - a, axis) / dot(axis, axis), 0.0, 1.0));
}

void main() {
    float kind = floor((localPos.x + 1.5) * 0.25);
    vec2 p = vec2(localPos.x - 4.0 * kind, localPos.y);
    float r = length(p);
    float footprint = max(fwidth(p.x), fwidth(p.y));
    float sector = abs(mod(atan(p.y, p.x) + 0.523599, 1.047198) - 0.523599);
    vec2 arm = r * vec2(cos(sector), sin(sector));
    float width = kind == 3.0 ? 0.048 : 0.071;
    float branch = twig(arm, vec2(0), vec2(0.88, 0));
    if (kind < 3.0) {
        branch = min(branch, twig(arm, vec2(0.33, 0), vec2(0.55, 0.225)));
        branch = min(branch, twig(arm, vec2(0.57, 0), vec2(0.78, 0.16)));
    }
    if (kind == 2.0) branch = min(branch, twig(arm, vec2(0.72, 0), vec2(0.87, 0.098)));
    float aa = max(0.011, footprint * 0.50);
    float dendrite = 1.0 - smoothstep(max(0.0, width - aa), width + aa, branch);
    float core = kind == 1.0 ? 0.51 : (kind == 3.0 ? 0.18 : 0.28);
    float plate = 1.0 - smoothstep(core - aa, core + aa, arm.x);
    float plateFacet = 0.77 + 0.23 * smoothstep(0.04, 0.15, abs(arm.x - core * 0.73));
    float detail = max(dendrite, plate * plateFacet);
    // At a few pixels wide the individual branches merge, but the six stellar tips still read.
    float tips = pow(max(0.0, cos(sector * 6.0)), 1.65);
    float silhouette = mix(kind == 1.0 ? 0.56 : 0.36, 0.86, tips);
    float star = 1.0 - smoothstep(silhouette - aa * 0.65, silhouette + aa * 0.65, r);
    float alpha = mix(detail, star, smoothstep(0.15, 0.62, footprint));
    alpha *= 1.0 - smoothstep(0.90, 1.04, r);
    fragColor = vec4(flakeColor.rgb, alpha * flakeColor.a);
}
