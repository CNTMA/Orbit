#version 330
#extension GL_ARB_separate_shader_objects : require
layout(location = 0) in vec2 TexCoord;
layout(location = 0) out vec4 fragColor;
uniform sampler2D SceneSampler;
uniform sampler2D DepthSampler;
layout(std140) uniform KillEffectData {
    mat4 InverseViewProjection;
    vec4 Header;
    vec4 Effects[12];
};

vec3 unproject(vec2 uv, float d) {
    vec4 p = InverseViewProjection * vec4(uv * 2.0 - 1.0, mix(d * 2.0 - 1.0, d, Header.x), 1.0);
    return p.xyz / p.w;
}

float hash(float value) {
    return fract(sin(value * 13.137 + 71.2) * 43758.5453);
}

float glow(float d, float w) {
    float x = d / max(.001, w);
    return exp(-x*x);
}

void main() {
    float depth = texture(DepthSampler, TexCoord).r;
    float bounds = depth > .000001 ? length(unproject(TexCoord, depth)) : 1e5;
    vec3 ray = normalize(unproject(TexCoord, 1.0));
    vec3 energy = vec3(0.0);
    vec2 warp = vec2(0.0);
    float shade = 0.0, split = 0.0;
    for (int i = 0; i < int(Header.y); ++i) {
        vec4 effect = Effects[i*3];
        vec4 tone = Effects[i*3+1];
        vec4 style = Effects[i*3+2];
        float progress = effect.w;
        float alive = smoothstep(0.0, .10, progress)*(1.0 - smoothstep(.63, 1.0, progress));
        vec3 center = effect.xyz;
        float nearest = dot(ray, center);
        if (nearest < .1) continue;
        float occlusion = 1.0 - smoothstep(.045, .22, nearest - bounds - tone.w * .43);
        if (occlusion < .01) continue;
        vec3 p = ray * nearest - center;
        vec3 facing = normalize(center);
        vec3 right = cross(facing, vec3(0,1,0));
        right = dot(right,right) > .001 ? normalize(right) : vec3(1,0,0);
        vec3 up = normalize(cross(right, facing));
        vec2 offset = vec2(dot(p, right), dot(p, up));
        float theta = atan(offset.y, offset.x);
        if (style.x < .5) {
            float radius = tone.w * (.62 + .15 * sin(progress*3.14)) * (.24 + .76 * alive);
            float ring = length(p)/max(radius,.001);
            if (ring > 4.3) continue;
            float lens = glow(ring - 1.48,.97) * alive * occlusion;
            warp += vec2(-offset.x, offset.y) * lens * style.y * .17 / max(nearest,1.8);
            shade = max(shade,(1.0 - smoothstep(.94,1.035,ring)) * alive * occlusion);
            vec3 warm = mix(tone.rgb,vec3(1.0,.53,.23),.61);
            float arcs = .65 + .35 * sin(theta * 4.0 + progress*24.0 + sin(theta*6.0));
            float photon = glow(ring-1.08,.095);
            energy += occlusion*alive*style.y * (mix(tone.rgb, vec3(1,.89,1),.48) * photon * arcs * 1.38
                      + tone.rgb * glow(ring-1.23,.38) * .42);
            vec3 normal = normalize(vec3(.31,.83,.47));
            float den = dot(ray, normal);
            float crossDistance = abs(den) > .015 ? dot(center,normal) / den : -1.0;
            if (crossDistance > 0 && crossDistance < bounds+.04) {
                vec3 disc = (ray*crossDistance-center)/radius;
                float r = length(disc);
                float discAngle = atan(disc.z,disc.x);
                float spin = sin(r * 22.0 - progress * 35.0 + discAngle * 4.0) * .5 + .5;
                float belt = smoothstep(1.08,1.31,r) * (1.0 - smoothstep(1.65,3.15,r));
                energy += mix(tone.rgb,warm,clamp(spin*.70+.21,0.0,1.0)) * belt * (.26+.53*spin) * alive*style.y;
            }
            if (style.z > .5) {
                float streak = pow(max(0.0,sin(theta*23.0 + ring*2.8 - progress*29.0)),24.0);
                energy += tone.rgb * streak * glow(ring-2.14,.72) * alive * occlusion * .28;
            }
        } else {
            float scale = tone.w * 1.13;
            vec2 grid = offset / scale;
            float mask = (1.0 - smoothstep(.38,1.36,length(grid * vec2(1.22,.87)))) * alive * occlusion;
            float frame = floor(progress*46.0);
            float line = hash(floor(grid.y*15.0) + frame*29.0);
            float bands = step(.56,line)*mask;
            warp.x += (line-.5)*bands*.072*style.y;
            warp.y += (hash(frame)-.5)*bands*.011;
            split += (line*.011+.002)*bands*style.y;
            float cell = hash(floor(grid.x*18.0)+floor(grid.y*27.0)*83.0+frame*127.0);
            float flash = step(.92,cell) * mask * (.32+ .68*line);
            energy += mix(tone.rgb,vec3(1,.25,.51),line) * (flash*.7 + bands*.14)*style.y;
            if (style.z > .5) energy += tone.rgb * glow(length(grid) - progress*1.57,.045) * mask * .45;
        }
    }
    vec2 uv = clamp(TexCoord + warp, .001, .999);
    vec4 scene = texture(SceneSampler, uv);
    if (split > .0001) {
        scene.r = texture(SceneSampler, clamp(uv+vec2(split,0),.001,.999)).r;
        scene.b = texture(SceneSampler, clamp(uv-vec2(split,0),.001,.999)).b;
    }
    fragColor = vec4(mix(scene.rgb, vec3(.007,.003,.016), min(.98,shade)) + (1.0-exp(-energy))*.93, scene.a);
}