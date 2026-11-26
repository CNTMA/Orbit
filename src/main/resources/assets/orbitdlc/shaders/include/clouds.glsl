layout(std140) uniform CloudUniforms {
    mat4 InverseViewProjection;
    vec4 CameraAndBase;
    vec4 Layer;
    vec4 SunAndRain;
    vec4 ScreenAndThunder;
};

uniform sampler2D DepthSampler;
const float CLOUD_REACH = 1150.0;

vec3 cloudUnproject(vec2 uv, float depth) {
    float z = mix(depth * 2.0 - 1.0, depth, ScreenAndThunder.x);
    vec4 world = InverseViewProjection * vec4(uv * 2.0 - 1.0, z, 1.0);
    return world.xyz / world.w;
}

float cloudTerrainDistance(vec2 uv) {
    ivec2 size = textureSize(DepthSampler, 0);
    ivec2 pixel = clamp(ivec2(uv * vec2(size)), ivec2(0), size - 1);
    float depth = texelFetch(DepthSampler, pixel, 0).r;
    return depth <= 0.000001 ? CLOUD_REACH : min(CLOUD_REACH, length(cloudUnproject(uv, depth)));
}

vec2 cloudInterval(vec3 ray) {
    float base = CameraAndBase.w - CameraAndBase.y;
    float top = base + Layer.x;
    if (abs(ray.y) < 0.00001) return base < 0.0 && top > 0.0 ? vec2(0.0, CLOUD_REACH) : vec2(1.0, 0.0);
    float t0 = base / ray.y;
    float t1 = top / ray.y;
    return vec2(max(0.0, min(t0, t1)), min(CLOUD_REACH, max(t0, t1)));
}
