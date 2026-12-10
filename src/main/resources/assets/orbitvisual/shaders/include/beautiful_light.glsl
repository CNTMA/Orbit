layout(std140) uniform BeautifulLight {
    mat4 InverseViewProjection;
    vec4 EyeInVolume;
    vec4 Sun;
    vec4 LightTintAndGrade;
    vec4 Effects;
    vec4 FieldSize;
    vec4 SunScreen;
};

const vec3 LUMA = vec3(.2126, .7152, .0722);
vec3 worldHit(vec2 uv, float depth) {
    float z = depth;
#ifndef RENDERPEARL_DEPTH_IS_ZERO_TO_ONE
    z = depth * 2.0 - 1.0;
#endif
    vec4 p = InverseViewProjection * vec4(uv * 2.0 - 1.0, z, 1.0);
    return p.xyz / max(abs(p.w), .000001);
}
float surfaceDistance(vec3 hit, float depth) {
    return depth <= .000001 ? 64.0 : min(length(hit), 64.0);
}
float depthKey(float distanceToSurface) { return 1.0 / (1.0 + distanceToSurface * .075); }

// Each Y slice occupies a strip of X/Z texels. Clamp within each slice before interpolation.
vec3 localLight(sampler2D field, vec3 p) {
    float w = FieldSize.x, h = FieldSize.y;
    vec3 c = clamp(p - .5, vec3(0), vec3(w - 1.0, h - 1.0, w - 1.0));
    vec2 uv = vec2((c.x + .5) / w, ((floor(c.y) * w) + c.z + .5) / (w * h));
    vec2 next = uv + vec2(0, min(1.0, h - 1.0 - floor(c.y)) / h);
    return mix(texture(field, uv).rgb, texture(field, next).rgb, fract(c.y));
}
float fieldWeight(vec3 p) {
    vec3 edge = min(p, vec3(FieldSize.x, FieldSize.y, FieldSize.x) - p);
    return smoothstep(0.0, 3.0, min(edge.x, min(edge.y, edge.z)));
}
