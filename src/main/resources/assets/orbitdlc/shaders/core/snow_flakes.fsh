#version 330
#extension GL_ARB_separate_shader_objects : require
layout(location = 0) in vec2 ParticleUV;
layout(location = 1) flat in vec4 Appearance;
layout(location = 0) out vec4 fragColor;

void main() {
    vec2 uv = ParticleUV;
    float r = length(uv), a = atan(uv.y, uv.x);
    vec2 ray = vec2(cos(round(a / 1.04719755) * 1.04719755), sin(round(a / 1.04719755) * 1.04719755));
    vec2 branch = vec2(dot(uv, ray), abs(dot(uv, vec2(-ray.y, ray.x))));
    float aa = max(.024, fwidth(r));
    float arms = (1.0 - smoothstep(.042, .042 + aa, branch.y)) * (1.0 - smoothstep(.72, .9, r));
    float barbs = (1.0 - smoothstep(.028, .028 + aa, abs(branch.y - (branch.x - .41) * 1.25)))
                  * smoothstep(.38, .47, branch.x) * (1.0 - smoothstep(.58, .71, branch.x));
    float crystal = max(max(arms, barbs * .8), 1.0 - smoothstep(.10, .19 + aa, r));
    float soft = exp(-r * r * 6.2) * (1.0 - smoothstep(.70, 1.0, r));
    float alpha = mix(soft * .88, max(crystal * .84, soft * .45), Appearance.z) * Appearance.x;
    if (alpha < .006) discard;
    vec3 night = mix(vec3(.68, .77, .92), vec3(.56, .74, 1.0), Appearance.w);
    fragColor = vec4(mix(night, vec3(.98, .99, 1.0), Appearance.y), alpha);
}