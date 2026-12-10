#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:fog.glsl>
#include <minecraft:globals.glsl>
#include <minecraft:texture_sampling.glsl>
#include <minecraft:oit.glsl>
#include <minecraft:terrainglobals.glsl>
#ifndef MULTIDRAW_TERRAIN
    #include <minecraft:chunksection.glsl>
#endif
#ifndef JUMP_ONLY
#define WET_TERRAIN
#include <orbitvisual:wet_surface.glsl>
#include <orbitvisual:snow_surface.glsl>
#endif
#ifdef JUMP_WAVES
#include <orbitvisual:jump_wave.glsl>
#endif

uniform sampler2D Sampler0;
layout(location = 0) in float sphericalVertexDistance;
layout(location = 1) in float cylindricalVertexDistance;
layout(location = 2) in vec4 vertexColor;
layout(location = 3) in vec2 texCoord0;
layout(location = 4) in float chunkVisibility;
layout(location = 5) in vec4 wetSurfacePoint;
#ifndef JUMP_ONLY
layout(location = 6) flat in int frostGlass;
#endif

#ifndef OIT_ALPHA_ONLY
layout(location = 0) out vec4 fragColor;
#endif

void main() {
    vec2 texelSize = 1.0 / TextureSize;
    vec4 texel = UseRgss == 1 ? sampleRGSS(Sampler0, texCoord0, texelSize) : sampleNearest(Sampler0, texCoord0, texelSize);
    vec4 color = texel * vertexColor;
    #if defined(ALPHA_CUTOUT) && !defined(JUMP_ONLY)
    // Only the frost shader for glass can restore coverage to transparent texels.
    if (frostGlass < 0 && color.a < ALPHA_CUTOUT) discard;
    #endif
    #ifndef OIT_ALPHA_ONLY
    #ifndef JUMP_ONLY
    if (!isFluid(texCoord0)) color = weatherBlock(color, texel.rgb, vertexColor.rgb, wetSurfacePoint, frostGlass, texCoord0);
    #endif
    #ifdef JUMP_WAVES
    color.rgb = jumpWave(color.rgb, wetSurfacePoint.xyz);
    #endif
    color = mix(FogColor * vec4(1, 1, 1, color.a), color, chunkVisibility);
    #endif
    #ifdef ALPHA_CUTOUT
    if (color.a < ALPHA_CUTOUT) discard;
    #endif
    #ifdef OIT_ALPHA_ONLY
    executeAlphaOnlyPhase(gl_FragCoord.z, color.a);
    #else
    #ifdef OIT_ACCUMULATE
    color = sampleColorForAccumulation(color);
    vec4 fogColor = vec4(FogColor.rgb * color.a, FogColor.a);
    #else
    vec4 fogColor = FogColor;
    #endif
    fragColor = apply_fog(color, sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart,
                          FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, fogColor);
    #endif
}
