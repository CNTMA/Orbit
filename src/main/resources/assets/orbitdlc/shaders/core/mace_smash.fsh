#version 330
#extension GL_ARB_separate_shader_objects : require
layout(location = 0) in vec2 TexCoord;
layout(location = 0) out vec4 fragColor;
uniform sampler2D DepthSampler;
uniform sampler2D SceneSampler;
layout(std140) uniform MaceImpact {
    mat4 InverseViewProjection;
    vec4 Header;
    vec4 Shape;
    vec4 Style;
    vec4 Palette;
    vec4 CameraBlocks;
    vec4 Hits[4];
};

vec3 positionAt(vec2 uv, float depth) {
    vec4 p = InverseViewProjection * vec4(uv * 2.0 - 1.0, mix(depth * 2.0 - 1.0, depth, Header.x), 1.0);
    return p.xyz / p.w;
}

float hash(vec3 p) {
    vec3 q = fract(p * vec3(.1031, .11369, .13787));
    q += dot(q, q.yzx + 19.19);
    return fract((q.x + q.y) * q.z);
}

float pulse(float x, float width) {
    x /= max(width, .002);
    return exp(-x * x);
}

float expanding(float t) {
    return Shape.x * (1.0 - pow(1.0 - clamp(t, 0.0, 1.0), 1.47));
}

void main() {
    float depth = texture(DepthSampler, TexCoord).r;
    bool terrain = depth > .000001;
    vec3 surface = terrain ? positionAt(TexCoord, depth) : vec3(0);
    vec3 ray = normalize(positionAt(TexCoord, 1.0));
    float nearLimit = terrain ? length(surface) : 1e4;
    vec3 primary = Palette.rgb;
    vec3 secondary = mix(primary.brg, vec3(.48, .89, 1.0), .52);
    vec3 light = vec3(0);
    vec2 displacement = vec2(0);
    float chromatic = 0.0;
    vec2 texel = 1.0 / vec2(textureSize(SceneSampler, 0));

    for (int i = 0; i < int(Header.y); ++i) {
        vec3 center = Hits[i].xyz;
        float progress = Hits[i].w;
        float fade = 1.0 - smoothstep(.30, .99, progress);
        float front = expanding(progress);
        if (terrain) {
            vec3 relative = surface - center;
            float radial = length(relative.xz);
            float angle = atan(relative.z, relative.x);
            float reach = (1.0 - smoothstep(1.3, 4.4, abs(relative.y))) * fade;
            float fold = sin(angle * 12.0 + radial * .7) * .085 + cos(angle * 27.0) * .025;
            float wave = radial - front + fold;
            float core = pulse(wave, Shape.y * .76);
            float halo = pulse(wave, Shape.y * 2.9);
            float echo = 0.0;
            if (Header.z > .5 && progress > .11) {
                echo = pulse(radial - expanding(progress - .11), Shape.y * .48)
                       * smoothstep(.11, .21, progress) * .54;
            }
            float ribs = .3 + .7 * pow(abs(sin(angle * 40.0 + radial * .77)), 7.0);
            light += reach * (primary * (core * .61 + halo * Shape.w * .22)
                     + secondary * (echo * .73 + core * ribs * .24));
            float spark = hash(floor(relative * vec3(7, 12, 7)));
            light += secondary * Style.z * reach * halo * pow(spark, 28.0) * 1.12;

            vec3 cell = floor(surface + CameraBlocks.xyz + .005);
            float phase = hash(cell) * 6.2831;
            float quake = pulse(wave + .32, Shape.y * 3.7) * reach * Style.x;
            displacement += vec2(sin(progress * 81.0 + phase), cos(progress * 68.0 + phase * 2.0))
                          * texel * quake * vec2(7.2, 11.5);
            float slice = hash(vec3(floor(TexCoord.y * 84.0), floor(progress * 31.0), i));
            float glitch = step(.51, slice) * pulse(wave, Shape.y * 3.4) * reach * Style.y;
            displacement.x += texel.x * (slice - .5) * glitch * 27.0;
            chromatic += glitch * (3.0 + slice * 9.0);
        }

        if (Shape.z > 0.0) {
            float flatRay = dot(ray.xz, ray.xz);
            float t = dot(center.xz, ray.xz) / max(flatRay, .00001);
            if (t > .12 && t < nearLimit + .045) {
                vec3 beamPoint = ray * t - center;
                float beamAge = (1.0 - smoothstep(.13, .77, progress));
                float height = Shape.z * (.36 + .64 * smoothstep(0.0, .26, progress));
                float y = beamPoint.y;
                float beamFade = smoothstep(-.19, .12, y) * (1.0 - smoothstep(height * .56, height, y))
                                 * smoothstep(.12, .9, t);
                float radius = length(beamPoint.xz);
                float w = Style.w * (.71 + .29 * (1.0 - smoothstep(0.0, height, y)));
                float thread = .75 + .25 * sin(y * 16.0 - progress * 94.0 + radius * 12.0);
                float spine = pulse(radius, w * .49);
                float aura = pulse(radius, w * 2.6);
                light += beamAge * beamFade * (mix(primary, vec3(1), .70) * spine * thread
                          + primary * aura * (.28 + Shape.w * .26));
                float coil = pulse(radius - (w * 1.6 + .08 * sin(y * 7.0 - progress * 55.0)), w * .21);
                light += secondary * beamAge * beamFade * coil * thread * Style.z * .34;
            }
        }
    }

    // Prevent the displacement from pulling background colors over foreground silhouettes.
    vec2 uv = clamp(TexCoord + displacement, texel * .5, 1.0 - texel * .5);
    float movedDepth = texture(DepthSampler, uv).r;
    if (terrain && (movedDepth <= .000001 || distance(positionAt(uv, movedDepth), surface) > .48)) {
        uv = TexCoord;
        chromatic = 0.0;
    }
    vec4 scene = texture(SceneSampler, uv);
    vec2 shift = vec2(min(chromatic, 14.0) * texel.x, 0.0);
    if (chromatic > .04) {
        scene.r = texture(SceneSampler, uv + shift).r;
        scene.b = texture(SceneSampler, uv - shift).b;
    }
    fragColor = vec4(scene.rgb + (1.0 - exp(-light)) * .88, scene.a);
}