#version 330
#extension GL_ARB_separate_shader_objects : require

// How far every spot is from the hand's edge, in small pixels: r = outside the hand, g = inside it.
// Run once sideways and once upwards. Unlike a blur this keeps every corner of every pixel of the item.
#include <fluffyaddons:hand_glow.glsl>

uniform sampler2D InSampler;
uniform sampler2D NearSampler;

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

// Kept as (distance + 0.5) / (reach + 1), since a half covered pixel's edge runs through its middle.
void main() {
    vec2 near = texture(NearSampler, texCoord).rg;
    if (near.r < 0.5 || near.g > 0.5) {
        fragColor = vec4(near.r < 0.5 ? 1.0 : 0.0, near.r < 0.5 ? 0.0 : 1.0, 0.0, 1.0);
        return;
    }
    float full = Hands.z + 1.0;
    int n = int(ceil(Hands.z));
    vec2 best = vec2(full);
    ivec2 at = ivec2(gl_FragCoord.xy);
    ivec2 last = textureSize(InSampler, 0) - 1;
    for (int i = -n; i <= n; i++) {
        float away = abs(float(i));
#ifdef UPWARDS
        vec2 d = texelFetch(InSampler, clamp(at + ivec2(0, i), ivec2(0), last), 0).rg * full - 0.5;
        vec2 slant = sqrt(d * d + away * away);
        vec2 found = mix(slant, d + away, lessThanEqual(d, vec2(0.5)));
        // Nothing found sideways stays out of reach.
        found = mix(found, vec2(full), greaterThan(d, vec2(Hands.z)));
#else
        float c = texelFetch(InSampler, clamp(at + ivec2(i, 0), ivec2(0), last), 0).r;
        vec2 found = vec2(c > 0.01 ? away + 0.5 - c : full, c < 0.99 ? away + c - 0.5 : full);
#endif
        best = min(best, found);
    }
    fragColor = vec4(clamp((best + 0.5) / full, 0.0, 1.0), 0.0, 1.0);
}
