#version 330
#extension GL_ARB_separate_shader_objects : require

// The same designs as on the hand, drawn into small pictures for the menu.
layout(std140) uniform PreviewConfig {
    vec4 A;
    vec4 B;
    vec4 C;
    vec4 D;
    vec4 Own;     // the player's own colours, glow brightness
    vec4 Info;    // 0 = whole picture, 1 = one tile per design, 2 = a hand; width / height; tiles across; tiles down
    vec4 Options[12];   // each design's own three settings, line width
};

#define GALAXY_ASPECT Info.y
#include <minecraft:galaxyhand_fragment.glsl>

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

// Distance to a four-sided shape in picture units, negative inside.
float quad(vec2 p, vec2 a, vec2 b, vec2 c, vec2 d) {
    vec2 q[5] = vec2[](a, b, c, d, a);
    float far = -1e4, near = 1e4;
    for (int i = 0; i < 4; i++) {
        vec2 e = q[i + 1] - q[i];
        vec2 v = p - q[i];
        far = max(far, (v.x * e.y - v.y * e.x) / length(e));
        near = min(near, length(v - e * clamp(dot(v, e) / dot(e, e), 0.0, 1.0)));
    }
    return far < 0.0 ? far : near;
}

void main() {
    galaxy_packed = Own.rgb;
    gOpt = Options[galaxy_design(A)].xyz;
    vec2 v = texCoord * 2.0 - 1.0;
    if (Info.x < 0.5) {
        fragColor = vec4(galaxy_color_at(v * vec2(Info.y, 1.0), A, B, C, D), 1.0);
        return;
    }
    if (Info.x < 1.5) {
        vec2 at = vec2(texCoord.x, 1.0 - texCoord.y) * Info.zw;
        vec2 cell = floor(at);
        vec2 f = (at - cell) * 2.0 - 1.0;
        vec4 one = A;
        one.x = float(galaxy_style(A)) + 32.0 * (cell.x + cell.y * Info.z);
        gOpt = Options[clamp(int(cell.x + cell.y * Info.z), 0, 11)].xyz;
        fragColor = vec4(galaxy_color_at(vec2(f.x * Info.y, -f.y) * 0.50 + vec2(0.35, -0.25), one, B, C, D), 1.0);
        return;
    }
    // A hand: top, front and right side of an arm.
    vec2 p = vec2(texCoord.x * 140.0, (1.0 - texCoord.y) * 180.0);
    vec3 d = vec3(quad(p, vec2(26, 80), vec2(74, 60), vec2(96, 45), vec2(48, 65)),
                  quad(p, vec2(26, 80), vec2(66, 208), vec2(114, 188), vec2(74, 60)),
                  quad(p, vec2(74, 60), vec2(114, 188), vec2(136, 172), vec2(96, 45)));
    float all = min(d.x, min(d.y, d.z));
    float shade = d.x < 0.0 ? 1.0 : d.y < 0.0 ? 0.75 : 0.45;
    vec3 col = galaxy_color_at(vec2(0.35 + p.x / 140.0 * 1.1, 0.15 - p.y / 180.0 * 1.3), A, B, C, D) * mix(0.55, 1.10, shade);
    vec3 glow = mix(gGlow, gAcc, 0.35 + 0.35 * sin(p.x * 0.05 + p.y * 0.04 + A.z * 1.6));
    vec3 line = gLine;
    if (galaxy_style(A) == 7) {
        glow = g_hue_rotate(vec3(0.95, 0.42, 0.90), A.z * 0.6);
        line = mix(vec3(1.0), glow, 0.3);
    }
    float light = exp(-abs(all) / 9.0) * Own.a;
    float edge = (1.0 - smoothstep(Options[0].w * 0.4, Options[0].w * 0.4 + 1.0, abs(all))) * C.z * min(D.w, 1.0);
    float in_ = 1.0 - smoothstep(-0.5, 0.5, all);
    col = g_lit(col, glow, light * 0.35);
    vec3 outer = mix(glow, line, clamp(light - 0.6, 0.0, 0.6));
    vec4 res = mix(vec4(outer, clamp(light * 0.85, 0.0, 1.0)), vec4(col, 1.0), in_);
    fragColor = mix(res, vec4(line, 1.0), edge);
}
