#version 330
#extension GL_ARB_separate_shader_objects : require

// The outline of the hand: a thin bright line with light around it, and a little light on the hand's own edge.
// The result is laid over the picture as colour + picture * (1 - alpha).
#include <fluffyaddons:hand_glow.glsl>

uniform sampler2D GlowSampler;   // distance to the hand's edge, see hand_glow_distance.fsh
uniform sampler2D NearSampler;
uniform sampler2D DepthSampler;

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

float hand(vec2 at) {
    return step(1e-7, texture(DepthSampler, at).r);
}

// Whole numbers, so every graphics card gets the same result in neighbouring squares.
float hash(vec2 p) {
    ivec2 c = ivec2(floor(p * 64.0 + 0.5));
    uint n = uint(c.x) * 1597334673u ^ uint(c.y) * 3812015801u;
    n = (n ^ (n >> 15u)) * 2246822519u;
    n = (n ^ (n >> 13u)) * 3266489917u;
    return float((n ^ (n >> 16u)) >> 8u) / 16777216.0;
}

float noise(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1.0, 0.0)), f.x), mix(hash(i + vec2(0.0, 1.0)), hash(i + vec2(1.0, 1.0)), f.x), f.y);
}

// Specks of light that break off the outline, rise and burn out.
float sparks(vec2 at, float t, float seed, float energy) {
    vec2 q = at * 22.0 + seed;
    float lane = hash(vec2(floor(q.x), seed));
    q.y -= t * (1.6 + 1.8 * lane) + lane * 31.0;
    vec2 cell = floor(q);
    float h = hash(cell);
    if (h > 0.30 + 0.25 * energy) return 0.0;
    float r = fract(h * 91.7);
    vec2 pos = vec2(0.5 + 0.25 * sin(t * (1.5 + 2.0 * r) + r * 40.0), 0.35 + 0.3 * r);
    float d = length(fract(q) - pos) / (0.07 + 0.08 * r);
    return exp(-d * d) * (0.65 + 0.35 * sin(t * 11.0 + r * 60.0));
}

// Distance to the edge as a part of the light's reach: r outside the hand, g inside it.
vec2 reach(vec2 at) {
    return clamp((texture(GlowSampler, at).rg * (Hands.z + 1.0) - 0.5) / Hands.z, 0.0, 1.0);
}

float fade(float away) {
    return (1.0 - away) * (1.0 - away);
}

void main() {
    vec2 near = texture(NearSampler, texCoord).rg;
    if (near.r < 0.5 || near.g > 0.5) discard;
    int side = texCoord.x < 0.5 ? 0 : 1;
    vec4 Glow1 = Glow1s[side], Glow2 = Glow2s[side], Line = Lines[side], Look = Looks[side], Life = Lifes[side];
    float inside = hand(texCoord);
    vec2 away = reach(texCoord);
    // How far out this spot is, in pixels of the screen.
    float out_ = away.r * Hands.z * Size.y / float(textureSize(GlowSampler, 0).y);
    away = min(away / Look.y, 1.0);
    bool lined = Line.a > 0.0 && inside < 0.5 && out_ < Look.z + 3.0;
    if (!lined && (inside < 0.5 ? away.r >= 1.0 : away.g >= 1.0)) discard;

    float t = Glow2.w;
    vec2 at = vec2(texCoord.x * Size.x * Size.w, texCoord.y);
    float x = fade(away.r);
    float soft = x;
    float lick = 1.0;
    if (Life.x > 0.5 && inside < 0.5) {
        // The outer light drifts upwards in soft tongues, like a calm flame. The light on the edge itself stays put.
        float n = noise(at * 9.0 + vec2(0.0, -t * 1.3)) * 0.65 + noise(at * 21.0 + vec2(3.0, -t * 2.3)) * 0.35;
        lick = 0.55 + 0.9 * n;
        vec2 push = vec2((n - 0.5) * 0.016, -0.014 * n) * Look.w * vec2(Size.y * Size.z, 1.0);
        soft = mix(fade(min(reach(texCoord + push).r / Look.y, 1.0)), x, x);
    }
    float close = x * x;
    close *= close;
    float halo = soft * sqrt(soft) * 0.42 * lick + close * close * 0.62;
    float rim = fade(away.g) * 0.72;
    float light = mix(halo, rim * rim * 0.40, inside);

    // Two colours that slowly travel along the edge, and a gentle pulse.
    float k = 0.5 + 0.5 * sin((at.x - at.y) * 7.0 + t * 1.6);
    vec3 col = mix(Glow1.rgb, Glow2.rgb, k * 0.65);
    light *= Glow1.a * (0.92 + 0.08 * sin(t * 2.3));

    if (Life.x > 0.5 && inside < 0.5) {
        float band = smoothstep(0.008, 0.24, x) * (1.0 - smoothstep(0.60, 1.0, x));
        if (band > 0.0) light += (sparks(at, t, 0.0, Life.y) + sparks(at * 1.7, t * 1.2, 7.0, Life.y) * 0.7) * band * min(Glow1.a, 1.6) * 1.3;
    }

    float line = 0.0;
    if (lined) {
        // A square of looks around the spot keeps the corners of the pixels square, however thick the line is.
        float n = 0.0, m = 0.0;
        for (int i = 0; i < 9; i++) {
            if (i == 4) continue;
            vec2 o = vec2(i % 3 - 1, i / 3 - 1) * Look.z * Size.zw;
            n += hand(texCoord + o);
            m += hand(texCoord + o * 0.5);
        }
        line = max(min(n * 0.5, 1.0), min(m, 1.0)) * Line.a * hand_side(texCoord.x);
    }

    // Very bright light turns white in the middle, like a neon tube.
    col = mix(col, Line.rgb, clamp((light - 0.8) * 0.6, 0.0, 0.6) * (1.0 - inside));
    float noise = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715)))) - 0.5;
    float a = clamp(Look.x > 0.5 ? light : light * 0.45, 0.0, 1.0);
    vec3 glow = Look.x > 0.5 ? col * a : max(col * light + noise / 200.0, 0.0);
    fragColor = vec4(mix(glow, Line.rgb, line), mix(a, 1.0, line));
}
