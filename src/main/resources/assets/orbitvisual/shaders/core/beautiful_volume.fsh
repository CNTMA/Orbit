#version 330
#extension GL_ARB_separate_shader_objects : require
#include <orbitvisual:beautiful_light.glsl>

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
uniform sampler2D Sampler2;
layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

vec3 highlights(vec2 uv) {
    vec3 c = texture(Sampler0, uv).rgb;
    float v = dot(c, LUMA);
    return c * smoothstep(.60, .98, v) * smoothstep(.72, 1.0, max(c.r, max(c.g, c.b)));
}

// Sub-block silhouettes, including the cutouts in leaf textures, sharpen the broad voxel shadows.
float canopyTransmission(float facing, float jitter) {
    float edge = min(min(SunScreen.x, SunScreen.y), min(1.0 - SunScreen.x, 1.0 - SunScreen.y));
    float influence = SunScreen.z * smoothstep(-.16, .08, edge) * smoothstep(.60, .98, facing);
    if (influence < .01 || Sun.w * Effects.x < .01) return 1.0;
    int taps = FieldSize.z < 15.0 ? 8 : 16;
    vec2 path = SunScreen.xy - texCoord;
    float visible = 0.0, sum = 0.0;
    for (int i = 0; i < taps; i++) {
        float t = (float(i) + jitter) / float(taps);
        vec2 uv = texCoord + path * (t * .84);
        float weight = 1.0 - .65 * t;
        visible += (1.0 - smoothstep(.00001, .0006, texture(Sampler1, uv).r)) * weight;
        sum += weight;
    }
    return mix(1.0, .54 + 1.58 * visible / sum, influence);
}

void main() {
    float depth = texture(Sampler1, texCoord).r;
    vec3 hit = worldHit(texCoord, depth);
    float distanceToSurface = surfaceDistance(hit, depth);
    vec3 radiance = vec3(0);
    if (EyeInVolume.w > .5) {
        vec3 dir = normalize(hit);
        float eyeSky = localLight(Sampler2, EyeInVolume.xyz).g;
        float facing = max(dot(dir, Sun.xyz), 0.0);
        float phase = .48 + .75 * facing * facing + 2.70 * pow(facing, 11.0);
        float jitter = .18 + .64 * fract(52.9829189 * fract(dot(floor(gl_FragCoord.xy), vec2(.06711056, .00583715))));
        vec3 shaft = LightTintAndGrade.rgb * Sun.w * Effects.x * phase * canopyTransmission(facing, jitter);
        vec3 air = mix(vec3(.39, .58, .89), LightTintAndGrade.rgb, .36 + .42 * facing);
        vec3 lampTint = vec3(1.0, .52, .18) * Effects.y;
        float steps = FieldSize.z;
        for (int i = 0; i < int(steps); i++) {
            // Quadratic spacing keeps the sampling interval below a block close to the camera.
            float t = (float(i) + jitter) / steps;
            float travel = t * t * distanceToSurface;
            float ds = (2.0 * float(i) + 1.0) * distanceToSurface / (steps * steps);
            vec3 p = EyeInVolume.xyz + dir * travel;
            float inside = fieldWeight(p);
            vec3 light = vec3(.18 * eyeSky * eyeSky, eyeSky, 0);
            if (inside > 0.0) light = mix(light, localLight(Sampler2, p), inside);
            float extinction = exp(-travel * .028);
            float lamp = light.b * light.b * light.b * light.b;
            radiance += extinction * ds * (shaft * light.r * .010
                    + air * light.g * Sun.w * Effects.z * .006
                    + lampTint * lamp * .086);
        }
    }
    if (Effects.w > 0.0) {
        vec2 pixel = 1.0 / vec2(textureSize(Sampler0, 0));
        float radius = max(3.0, 0.011 * float(textureSize(Sampler0, 0).y));
        vec3 glow = highlights(texCoord) * .16;
        for (int i = 0; i < 12; i++) {
            float angle = float(i) * 2.39996323;
            vec2 offset = vec2(cos(angle), sin(angle)) * radius * sqrt(float(i) + .5) * .58;
            glow += highlights(texCoord + pixel * offset) * .07;
        }
        radiance += glow * Effects.w * .30;
    }
    fragColor = vec4(radiance, depthKey(distanceToSurface));
}
