#version 330
#extension GL_ARB_separate_shader_objects : require

// Where the first-person hand is, small. The game empties the depth picture right before it draws the hand,
// so everything in it is hand or held item.
#include <fluffyaddons:hand_glow.glsl>

uniform sampler2D DepthSampler;

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void main() {
    vec2 o = Size.zw * 1.5;
    float n = step(1e-7, texture(DepthSampler, texCoord + o).r)
            + step(1e-7, texture(DepthSampler, texCoord - o).r)
            + step(1e-7, texture(DepthSampler, texCoord + vec2(o.x, -o.y)).r)
            + step(1e-7, texture(DepthSampler, texCoord + vec2(-o.x, o.y)).r);
    fragColor = vec4(n * 0.25 * hand_side(texCoord.x));
}
