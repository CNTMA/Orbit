#version 330
#extension GL_ARB_separate_shader_objects : require
layout(std140) uniform Flurries {
    mat4 ViewProjection;
    vec4 LocalAndTime;
    vec4 Grid;
    vec4 Drift;
    vec4 Style;
    vec4 Roofs[651];
};
layout(location = 0) out vec2 ParticleUV;
layout(location = 1) flat out vec4 Appearance;
const vec2 CORNERS[6] = vec2[6](vec2(-1,-1),vec2(1,-1),vec2(1,1),vec2(-1,-1),vec2(1,1),vec2(-1,1));

float hash(vec3 p) {
    p = fract(p * vec3(.1031, .1030, .0973));
    p += dot(p, p.yzx + 33.33);
    return fract((p.x + p.y) * p.z);
}

void main() {
    int count = int(Grid.w), width = int(Grid.z);
    int index = gl_InstanceIndex / count;
    ivec2 cell = ivec2(index % width, index / width) - width / 2;
    float time = LocalAndTime.w;
    vec2 flow = time * Drift.xy * .48;
    vec3 key = vec3(mod(vec2(cell) + Grid.xy - floor(flow), 4096.0), float(gl_InstanceIndex % count));
    float random = hash(key + 5.0);
    float speed = Drift.z * mix(.68, 2.35, random);
    float phase = random * 18.0 + time * (.8 + random * .45);
    vec2 offset = vec2(hash(key + 10.0), hash(key + 28.0))
                  + fract(flow) + vec2(sin(phase), cos(phase * .76)) * .13;
    float volume = 34.0;
    float lower = LocalAndTime.y - volume * .5;
    float height = mod(hash(key + 19.0) * volume - speed * time - lower, volume) + lower;
    ivec2 landedCell = cell + width / 2 + ivec2(floor(offset));
    bool gridEdge = any(lessThan(landedCell, ivec2(0))) || any(greaterThanEqual(landedCell, ivec2(width)));
    int roofIndex = clamp(landedCell.y * width + landedCell.x, 0, width * width - 1);
    float roof = Style.z > .5 ? Roofs[roofIndex / 4][roofIndex % 4] : -1e5;
    vec3 center = vec3(float(cell.x) + LocalAndTime.x + offset.x, height - LocalAndTime.y,
                       float(cell.y) + LocalAndTime.z + offset.y);
    float dist = length(center), reach = (Grid.z - 1.0) * .5;
    ParticleUV = CORNERS[gl_VertexIndex];
    Appearance = vec4(0.0);
    if (gridEdge || height < roof || dist < .25 || dist > reach || hash(key + 63.0) > Style.y * 8.0 / Grid.w) {
        gl_Position = vec4(2, 2, 2, 1);
        return;
    }

    vec3 view = center / dist;
    vec3 side = cross(view, vec3(0, 1, 0));
    side = length(side) > .0001 ? normalize(side) : vec3(1, 0, 0);
    vec3 up = normalize(cross(side, view));
    float size = min(mix(.016, .086, random * random) * Drift.w, dist * .038);
    float angle = phase * .42;
    mat2 spin = mat2(cos(angle), sin(angle), -sin(angle), cos(angle));
    vec2 local = spin * ParticleUV;
    vec3 vertex = center + (side * local.x + up * local.y) * size;
    vertex.y = max(vertex.y, roof - LocalAndTime.y);
    gl_Position = ViewProjection * vec4(vertex, 1);
    float fade = smoothstep(.25, 1.1, dist) * (1.0 - smoothstep(reach * .64, reach, dist));
    fade *= smoothstep(0.0, .48, height - roof);
    fade *= smoothstep(0.0, 1.5, height - lower) * smoothstep(0.0, 1.5, lower + volume - height);
    // Subpixel flakes fade into soft specks rather than aliasing their arms.
    Appearance = vec4(fade, Style.x, smoothstep(.0019, .016, size / dist), Style.w);
}