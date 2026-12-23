#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D InSampler;
uniform sampler2D DepthSampler;

layout(std140) uniform BlurConfig {
    mat4 Move; // this frame's screen position -> last frame's
    vec4 Info; // amount, samples, width, height
};

layout(location = 0) in vec2 texCoord;

layout(location = 0) out vec4 fragColor;

const float MAX_LENGTH = 0.12; // of the screen

void main() {
    vec4 before = Move * vec4(texCoord * 2.0 - 1.0, texture(DepthSampler, texCoord).r, 1.0);
    vec2 path = before.w <= 0.0 ? vec2(0.0) : (texCoord - (before.xy / before.w * 0.5 + 0.5)) * Info.x;
    float len = length(path);
    vec3 here = texture(InSampler, texCoord).rgb;
    if (len * max(Info.z, Info.w) < 0.5) {
        fragColor = vec4(here, 1.0);
        return;
    }
    path *= min(1.0, MAX_LENGTH / len);

    // A small per-pixel offset hides the gaps between the samples.
    float shift = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))));
    int count = int(Info.y);
    vec3 sum = here;
    for (int i = 0; i < count; i++) {
        sum += texture(InSampler, texCoord + path * ((float(i) + shift) / float(count) - 0.5)).rgb;
    }
    fragColor = vec4(sum / float(count + 1), 1.0);
}
