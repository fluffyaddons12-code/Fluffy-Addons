#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D InSampler;

layout(std140) uniform FxConfig {
    vec4 Info;    // unused, time, width and height of the input
    vec4 Data[2]; // step (0 cut out, 1 blur), threshold, spread
};

layout(location = 0) in vec2 texCoord;

layout(location = 0) out vec4 fragColor;

void main() {
    vec2 px = 1.0 / Info.zw;
    if (Data[0].x < 0.5) {
        // Four bilinear reads cover the 4x4 block this quarter-size pixel stands for.
        vec3 c = texture(InSampler, texCoord + vec2(-px.x, -px.y)).rgb
               + texture(InSampler, texCoord + vec2(px.x, -px.y)).rgb
               + texture(InSampler, texCoord + vec2(-px.x, px.y)).rgb
               + texture(InSampler, texCoord + vec2(px.x, px.y)).rgb;
        c *= 0.25;
        float l = dot(c, vec3(0.299, 0.587, 0.114));
        fragColor = vec4(c * smoothstep(Data[0].y, Data[0].y + 0.2, l), 1.0);
        return;
    }
    // A golden-angle spiral, weighted towards the middle.
    float radius = (2.0 + Data[0].z * 22.0) * Info.w / 270.0;
    vec3 sum = texture(InSampler, texCoord).rgb;
    float total = 1.0;
    for (int i = 1; i <= 28; i++) {
        float r = sqrt(float(i) / 28.0);
        float a = float(i) * 2.39996323;
        float w = exp(-2.5 * r * r);
        sum += texture(InSampler, texCoord + vec2(cos(a), sin(a)) * r * radius * px).rgb * w;
        total += w;
    }
    fragColor = vec4(sum / total, 1.0);
}
