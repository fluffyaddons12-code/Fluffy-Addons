#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D InSampler;
uniform sampler2D OldSampler;

layout(std140) uniform BlurConfig {
    mat4 Move;
    vec4 Info; // amount, samples, width, height
};

layout(location = 0) in vec2 texCoord;

layout(location = 0) out vec4 fragColor;

void main() {
    vec3 now = texture(InSampler, texCoord).rgb;
    vec3 old = texture(OldSampler, texCoord).rgb;
    vec3 diff = now - old;
    // Always at least one of 255 colour steps closer, or faint trails would stay on screen for good.
    vec3 change = max(abs(diff) * (1.0 - Info.x), min(abs(diff), vec3(1.0 / 255.0)));
    fragColor = vec4(old + sign(diff) * change, 1.0);
}
