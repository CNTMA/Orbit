#version 330
#extension GL_ARB_separate_shader_objects : require

layout(std140) uniform WeatherData {
    mat4 ViewProjection;
    vec4 CameraAndTime;
    vec4 Weather;
    vec4 Style;
    vec4 Columns[480];
};
layout(location = 0) out vec2 ParticleUV;
layout(location = 1) flat out vec4 Appearance;

const vec2 CORNERS[6] = vec2[6](vec2(-1, -1), vec2(1, -1), vec2(1, 1),
                                vec2(-1, -1), vec2(1, 1), vec2(-1, 1));

float hash(vec3 p) {
    p = fract(p * vec3(0.1031, 0.1030, 0.0973));
    p += dot(p, p.yzx + 33.33);
    return fract((p.x + p.y) * p.z);
}

void main() {
    int count = int(Style.z);
    int columnIndex = gl_InstanceIndex / count;
    int particleIndex = gl_InstanceIndex - columnIndex * count;
    vec4 column = Columns[columnIndex];
    vec3 key = vec3(mod(floor(column.xy + CameraAndTime.xz + 0.5), 8192.0), float(particleIndex));
    float random = hash(key + 29.7);
    bool snow = Style.x > 0.5;
    float time = CameraAndTime.w;
    float speed = snow ? mix(0.95, 2.65, random) : mix(15.0, 26.0, random);
    float cycle = hash(key + 57.0) * 64.0 - time * speed;
    vec2 origin = vec2(hash(key + 4.0), hash(key + 19.0));
    vec2 air = vec2(0.76, -0.38) * Weather.z;
    float drift = snow ? 0.40 + random * 0.31 : 0.66;
    vec2 xz = fract(origin + time * air * drift +
                   (snow ? vec2(sin(time * 1.8 + random * 31.0), cos(time * 1.2 + random * 13.0)) * 0.105 : vec2(0.0)));
    float height = column.z + mod(cycle - CameraAndTime.y - column.z, 64.0);
    vec3 point = vec3(column.x + xz.x, height, column.y + xz.y);
    float distance = length(point);
    ParticleUV = CORNERS[gl_VertexIndex];
    Appearance = vec4(0.0);
    if (height > column.w || distance < 0.16 || distance > Weather.y * 1.22) {
        gl_Position = vec4(2.0, 2.0, 2.0, 1.0);
        return;
    }
    float fade = smoothstep(0.25, 1.6, distance) * (1.0 - smoothstep(Weather.y * 0.62, Weather.y * 1.22, distance));
    fade *= smoothstep(column.z, column.z + 0.29, height) * (1.0 - smoothstep(column.w - 0.55, column.w, height));
    vec3 view = point / distance;
    vec3 axis = snow ? vec3(0, 1, 0) : normalize(vec3(-air.x * 0.51, 1.0, -air.y * 0.51));
    vec3 side = cross(view, axis);
    side = length(side) > 0.0001 ? normalize(side) : vec3(1.0, 0.0, 0.0);
    if (snow) axis = normalize(cross(side, view));
    float halfLength = (snow ? mix(0.013, 0.054, random * random) : mix(0.17, 0.46, random)) * Style.y;
    float width = snow ? halfLength : mix(0.007, 0.016, random);
    width = max(width, distance * (snow ? 0.63 : 0.90) / Style.w);
    vec3 vertex = point + side * (ParticleUV.x * width) + axis * (ParticleUV.y * halfLength);
    vertex.y = max(vertex.y, column.z);
    gl_Position = ViewProjection * vec4(vertex, 1.0);
    Appearance = vec4(fade * Weather.x, Weather.w, Style.x, random);
}
