#version 330
#extension GL_ARB_separate_shader_objects : require

// A tiny picture that says where the outline can be at all, so the other steps skip the rest of the screen.
// Run once to shrink (each spot covers 8 x 8 small pixels) and once to spread by the light's reach.
// r = some of the hand is within reach, g = everything within reach is hand.
#include <fluffyaddons:hand_glow.glsl>

uniform sampler2D InSampler;

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void main() {
    vec2 px = 1.0 / vec2(textureSize(InSampler, 0));
    vec2 found = vec2(0.0, 1.0);
#ifdef SPREAD
    int n = int(ceil((Hands.w + 1.0) / 7.0));
    for (int y = -n; y <= n; y++) {
        for (int x = -n; x <= n; x++) {
            vec2 c = texture(InSampler, texCoord + vec2(x, y) * px).rg;
            found = vec2(max(found.r, c.r), min(found.g, c.g));
        }
    }
#else
    // Each read lands between four pixels, so sixteen of them see all 64.
    for (int y = 0; y < 4; y++) {
        for (int x = 0; x < 4; x++) {
            float c = texture(InSampler, texCoord + (vec2(x, y) * 2.0 - 3.0) * px).r;
            found = vec2(max(found.r, c), min(found.g, c));
        }
    }
    found = vec2(found.r > 0.0 ? 1.0 : 0.0, found.g >= 0.999 ? 1.0 : 0.0);
#endif
    fragColor = vec4(found, 0.0, 1.0);
}
