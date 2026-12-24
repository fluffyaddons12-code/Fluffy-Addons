#version 330
#extension GL_ARB_separate_shader_objects : require

layout(std140) uniform SkyConfig {
    mat4 ToWorld; // screen -> direction from the camera
    vec4 Info;    // style, seconds, opacity, brightness
    vec4 First;   // rgb, cloud strength
    vec4 Second;
    vec4 Back;
    vec4 Stars;   // amount, size, twinkle, shooting stars
    vec4 Motion;  // turning, cloud movement, pulse, tilt
    vec4 Hole;    // direction, radius in radians
    vec4 Extra;   // horizon fade, disc spin, coloured stars
    vec4 Sun;     // sun direction x and y (it moves east to west), how much it is day, star angle
    vec4 Glow;    // sunrise and sunset colour, strength
    vec4 Day;     // the game's sky colour, moon phase
    vec4 Moon;    // moon direction x and y, radius in radians, style (0 = the game's moon)
    vec4 MoonLook; // tint, glow
    vec4 Disc;    // sun direction x and y, radius in radians, style (0 = the game's sun)
    vec4 DiscLook; // tint, glow
};

layout(location = 0) out vec2 texCoord;
layout(location = 1) flat out vec4 Lean;
layout(location = 2) flat out vec2 Rise;
layout(location = 3) flat out vec4 Tail0;
layout(location = 4) flat out vec4 Line0;
layout(location = 5) flat out vec4 Tail1;
layout(location = 6) flat out vec4 Line1;

const float PI = 3.14159265;

float hash(vec3 p) {
    p = fract(p * vec3(0.1031, 0.1030, 0.0973));
    p += dot(p, p.yxz + 33.33);
    return fract((p.x + p.y) * p.z);
}

// Where shooting star i is right now. tail.w is 0 while there is none.
void shooting(int i, out vec4 tail, out vec4 line) {
    tail = vec4(0.0);
    line = vec4(0.0);
    if (Stars.w <= 0.5) return;
    float every = 22.0 / Stars.w + float(i) * 1.7;
    float n = floor(Info.y / every);
    float t = fract(Info.y / every) * every; // seconds into this one
    if (t > 1.2) return;
    vec3 seed = vec3(mod(n, 997.0), float(i) * 13.0, 7.0);
    float turn = hash(seed) * 2.0 * PI;
    vec3 from = normalize(vec3(cos(turn), 0.35 + hash(seed + 1.0), sin(turn)));
    vec3 way = normalize(cross(from, vec3(hash(seed + 2.0) - 0.5, 1.0, hash(seed + 3.0) - 0.5)));
    vec3 head = normalize(from + way * t * 0.45);
    vec3 back = normalize(from + way * max(0.0, t * 0.45 - 0.16));
    tail = vec4(back, 1.0);
    line = vec4(head - back, 1.0 - smoothstep(0.8, 1.2, t));
}

// One triangle over the whole screen, as the game's screenquad.
void main() {
    vec2 uv = vec2((gl_VertexIndex << 1) & 2, gl_VertexIndex & 2);
    gl_Position = vec4(uv * vec2(2, 2) + vec2(-1, -1), 0, 1);
    texCoord = uv;
    float spin = Info.y * Motion.x * 0.02;
    Lean = vec4(cos(Motion.w), sin(Motion.w), cos(spin), sin(spin));
    Rise = vec2(cos(Sun.w), sin(Sun.w));
    shooting(0, Tail0, Line0);
    shooting(1, Tail1, Line1);
}
