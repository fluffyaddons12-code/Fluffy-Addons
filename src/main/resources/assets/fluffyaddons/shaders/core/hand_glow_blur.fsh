#version 330
#extension GL_ARB_separate_shader_objects : require

// One direction of a soft blur; run once sideways and once upwards.
#include <fluffyaddons:hand_glow.glsl>

uniform sampler2D InSampler;

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void main() {
    vec2 size = vec2(textureSize(InSampler, 0));
#ifdef UPWARDS
    vec2 o = vec2(0.0, Hands.w / size.y);
#else
    vec2 o = vec2(Hands.w / size.x, 0.0);
#endif
    float sum = texture(InSampler, texCoord).r;
    float all = 1.0;
    for (int i = 1; i <= 6; i++) {
        float x = float(i);
        float w = exp(-x * x * 0.09);
        sum += w * (texture(InSampler, texCoord + o * x).r + texture(InSampler, texCoord - o * x).r);
        all += 2.0 * w;
    }
    fragColor = vec4(sum / all);
}
