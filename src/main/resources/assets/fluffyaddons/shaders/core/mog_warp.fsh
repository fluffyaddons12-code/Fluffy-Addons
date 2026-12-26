#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D InSampler;

layout(std140) uniform WarpConfig {
    vec4 A; // time, beat pulse, stage, strength
    vec4 B; // scene, shockwave age, shockwave power, impact frame (0 none, > 0 white on black, < 0 the other way round)
    vec4 C; // width, height, seed, -
    vec4 D; // stage color
};

layout(location = 0) in vec2 texCoord;

layout(location = 0) out vec4 fragColor;

const vec3 LUMA = vec3(0.299, 0.587, 0.114);

float hash(vec2 p) {
    return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453);
}

vec3 src(vec2 uv) {
    // Past an edge the picture is mirrored, so no smeared border shows.
    return texture(InSampler, 1.0 - abs(1.0 - mod(uv, 2.0))).rgb;
}

void main() {
    float time = A.x, pulse = A.y, stage = A.z, k = A.w;
    vec2 square = vec2(C.x / C.y, 1.0);
    vec2 p = (texCoord - 0.5) * square;
    float r = length(p);
    vec2 dir = p / max(r, 0.0001);
    // Nothing moves at the crosshair, so aiming stays true; all of it does at the edges.
    float edge = smoothstep(0.10, 0.55, r) * k;

    vec2 q = p - dir * edge * pulse * (0.015 + 0.012 * stage);
    int scene = int(B.x);
    if (scene == 0) {
        // Jelly
        q += edge * (0.004 + 0.004 * stage) * vec2(sin(p.y * 15.0 + time * 7.0), cos(p.x * 12.0 + time * 6.0));
    } else if (scene == 1) {
        // Broken signal: strips of the picture jump sideways
        float strip = floor(p.y * 26.0 + 4.0 * hash(vec2(C.z, 3.0)));
        float h = hash(vec2(strip, C.z));
        if (h > 0.55) {
            q.x += (hash(vec2(C.z, strip)) - 0.5) * 0.34 * edge * (0.3 + 0.7 * pulse);
        }
    } else if (scene == 2) {
        // Whirlpool
        float turn = edge * (0.20 + 0.06 * stage) * sin(time * 2.4);
        q = mat2(cos(turn), sin(turn), -sin(turn), cos(turn)) * q;
    } else {
        // Kaleidoscope around a clear middle
        float part = 6.2831853 / 8.0;
        float a = abs(mod(atan(p.y, p.x) + time * 0.3, part) - part * 0.5) + time * 0.12;
        q = mix(q, r * vec2(cos(a), sin(a)), smoothstep(0.37, 0.41, r) * k);
    }

    // Every kill sends a ring outwards.
    float d = r - B.y * 1.5;
    float ring = exp(-d * d * 420.0) * B.z * smoothstep(0.04, 0.16, r) * k;
    q -= dir * ring * 0.08;

    vec2 uv = q / square + 0.5;
    vec2 split = dir / square * (edge * (0.0015 + 0.0015 * stage + 0.007 * pulse) + ring * 0.014);
    vec3 c = vec3(src(uv + split).r, src(uv).g, src(uv - split).b);

    // Deep fried: more with every stage, most at the edges.
    float fry = (stage - 1.0) / 3.0 * (0.3 * k + 0.7 * edge);
    float l = dot(c, LUMA);
    c = mix(vec3(l), c, 1.0 + 1.1 * fry);
    c = (c - 0.5) * (1.0 + 0.5 * fry) + 0.5;
    if (stage > 2.5) {
        c = mix(c, floor(clamp(c, 0.0, 1.0) * 5.0 + 0.5) / 5.0, 0.75 * edge);
    }
    if (stage > 3.5) {
        // The colors turn round the wheel.
        float h = edge * 2.6 * sin(time * 1.1);
        vec3 axis = vec3(0.57735);
        c = c * cos(h) + cross(axis, c) * sin(h) + axis * dot(axis, c) * (1.0 - cos(h));
    }
    c = mix(c, D.rgb * (0.25 + l), edge * (0.12 + 0.10 * pulse));
    c *= 1.0 - 0.14 * edge * step(0.5, fract(gl_FragCoord.y / C.y * 135.0));
    c += ring * D.rgb * 0.25;

    if (B.w != 0.0) {
        float ink = step(0.40, dot(src(uv), LUMA));
        c = mix(c, vec3(B.w > 0.0 ? ink : 1.0 - ink), abs(B.w));
    }
    fragColor = vec4(clamp(c, 0.0, 1.0), 1.0);
}
