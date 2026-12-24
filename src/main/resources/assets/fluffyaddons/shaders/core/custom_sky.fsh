#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D CloudSampler; // r = first cloud, g = second, b = dust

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
};

layout(location = 0) in vec2 texCoord;

layout(location = 0) out vec4 fragColor;

const float PI = 3.14159265;

float hash(vec3 p) {
    p = fract(p * vec3(0.1031, 0.1030, 0.0973));
    p += dot(p, p.yxz + 33.33);
    return fract((p.x + p.y) * p.z);
}

vec2 around(vec3 d) {
    return vec2(atan(d.z, d.x) / (2.0 * PI) + 0.5, clamp(acos(clamp(d.y, -1.0, 1.0)) / PI, 0.001, 0.999));
}

// One possible star in each cell of a grid on the six sides of a cube, so they don't bunch up at the top.
vec3 starLayer(vec3 d, float cells, float amount, float size, float pixel) {
    vec3 a = abs(d);
    float face;
    vec2 uv;
    if (a.x >= a.y && a.x >= a.z) {
        uv = d.yz / a.x;
        face = d.x > 0.0 ? 0.0 : 1.0;
    } else if (a.y >= a.z) {
        uv = d.xz / a.y;
        face = d.y > 0.0 ? 2.0 : 3.0;
    } else {
        uv = d.xy / a.z;
        face = d.z > 0.0 ? 4.0 : 5.0;
    }
    vec2 at = uv * cells;
    vec3 id = vec3(floor(at), face + cells);
    if (hash(id) > amount) return vec3(0.0);
    vec2 middle = 0.2 + 0.6 * vec2(hash(id + 17.0), hash(id + 41.0));
    float far = length(fract(at) - middle) / cells;
    float strength = 0.35 + 0.65 * hash(id + 5.0);
    float radius = max(size * (0.5 + strength), pixel * 0.7);
    float light = smoothstep(radius, radius * 0.2, far) * strength;
    light *= 1.0 - Stars.z * (0.5 + 0.5 * sin(Info.y * (1.0 + 4.0 * hash(id + 9.0)) + 40.0 * hash(id + 3.0)));
    float hue = hash(id + 23.0);
    vec3 tint = Extra.z < 0.5 ? vec3(1.0) : hue < 0.25 ? vec3(0.7, 0.8, 1.0) : hue > 0.8 ? vec3(1.0, 0.82, 0.65) : vec3(1.0);
    return tint * light;
}

vec3 shooting(vec3 d) {
    vec3 sum = vec3(0.0);
    for (int i = 0; i < 2; i++) {
        float every = 22.0 / Stars.w + float(i) * 1.7;
        float n = floor(Info.y / every);
        float t = fract(Info.y / every) * every; // seconds into this one
        if (t > 1.2) continue;
        vec3 seed = vec3(mod(n, 997.0), float(i) * 13.0, 7.0);
        float turn = hash(seed) * 2.0 * PI;
        vec3 from = normalize(vec3(cos(turn), 0.35 + hash(seed + 1.0), sin(turn)));
        vec3 way = normalize(cross(from, vec3(hash(seed + 2.0) - 0.5, 1.0, hash(seed + 3.0) - 0.5)));
        vec3 head = normalize(from + way * t * 0.45);
        vec3 tail = normalize(from + way * max(0.0, t * 0.45 - 0.16));
        vec3 line = head - tail;
        float k = clamp(dot(d - tail, line) / max(dot(line, line), 1e-6), 0.0, 1.0);
        float far = length(d - tail - line * k);
        sum += vec3(smoothstep(0.0025 * (0.3 + k), 0.0, far) * k * (1.0 - smoothstep(0.8, 1.2, t)));
    }
    return sum;
}

vec3 clouds(vec3 d, int style) {
    vec2 uv = around(d);
    float t = Info.y * Motion.y;
    // Two layers slide past each other, which makes the clouds seem to churn.
    vec3 one = textureLod(CloudSampler, uv + vec2(t * 0.0015, 0.0), 0.0).rgb;
    vec3 two = textureLod(CloudSampler, uv + vec2(-t * 0.0022 + 0.37, 0.0), 0.0).rgb;
    float churn = min(Motion.y * 2.0, 0.45);
    float r = mix(one.r, one.r * (0.45 + 1.1 * two.g), churn);
    float g = mix(one.g, one.g * (0.45 + 1.1 * two.r), churn);
    float strength = First.w * (1.0 - Motion.z * (0.5 + 0.5 * sin(Info.y * 1.3 + uv.x * 12.566)) * 0.6);

    vec3 c = Back.rgb;
    if (style == 6) { // gradient: background at the top, first colour at the horizon, second below
        c = mix(First.rgb, Back.rgb, smoothstep(0.0, 0.75, d.y));
        c = mix(c, Second.rgb, smoothstep(0.0, -0.6, d.y));
        return c + (First.rgb + Second.rgb) * 0.5 * r * r * 0.35 * strength;
    }
    if (style == 5) { // aurora: a few waving curtains above the horizon
        float round = atan(d.z, d.x);
        for (int i = 0; i < 3; i++) {
            float k = float(i);
            float base = 0.22 + 0.13 * k + 0.07 * sin(round * (3.0 + k) + t * 0.12 + k * 2.0) + 0.04 * sin(round * (7.0 + 2.0 * k) - t * 0.2);
            float h = d.y - base;
            float curtain = h < 0.0 ? exp(h * 45.0) : exp(-h * 7.0);
            float rays = textureLod(CloudSampler, vec2(uv.x * 3.0 + t * 0.004 + k * 0.31, 0.5 + 0.03 * k), 0.0).g;
            c += mix(First.rgb, Second.rgb, clamp(h * 4.0, 0.0, 1.0)) * curtain * (0.15 + 0.85 * rays) * strength * 0.75;
        }
        return c;
    }
    if (style == 3) strength *= 1.7; // thin threads need more light
    if (style == 1) strength *= 1.3;
    c += First.rgb * r * strength * 0.75;
    c += Second.rgb * g * strength * 0.6;
    c += vec3(r * g) * strength * (style == 1 ? 0.35 : 0.2);
    return c * (1.0 - one.b * (style == 1 ? 0.75 : 0.35) * min(strength, 1.0));
}

void main() {
    vec4 far = ToWorld * vec4(texCoord * 2.0 - 1.0, 0.5, 1.0);
    vec3 world = normalize(far.xyz / far.w);
    int style = int(Info.x + 0.5);
    float pixel = length(fwidth(world));

    // Fully faded out below the horizon: nothing to add, so none of the sky is worked out there.
    float fade = Extra.x <= 0.0 ? 1.0 : smoothstep(-Extra.x * 0.35, Extra.x * 0.6, world.y);
    if (fade <= 0.0) discard;

    // The sky leans by the tilt and turns slowly about its own axis.
    float ct = cos(Motion.w), st = sin(Motion.w);
    float spin = Info.y * Motion.x * 0.02;
    float cs = cos(spin), ss = sin(spin);
    vec3 look = world;
    float bend = 0.0;
    float away = 100.0; // how far from the hole, in hole radii
    vec3 right = vec3(0.0), top = vec3(0.0);
    if (style == 2) {
        right = normalize(cross(Hole.xyz, vec3(0.0, 1.0, 0.001)));
        top = cross(right, Hole.xyz);
        if (dot(world, Hole.xyz) > 0.0) {
            away = length(world - Hole.xyz) / Hole.w;
            // Gravity: what is near the hole shows the sky from further out.
            bend = Hole.w * 1.6 / max(away, 0.6);
            look = normalize(world + normalize(world - Hole.xyz + 1e-5) * bend);
        }
    }
    vec3 d = vec3(look.x, ct * look.y - st * look.z, st * look.y + ct * look.z);
    d = vec3(cs * d.x - ss * d.z, d.y, ss * d.x + cs * d.z);
    // Gradient and aurora stay level with the horizon.
    vec3 colour = clouds(style == 5 || style == 6 ? look : d, style);

    if (Stars.x > 0.0) {
        float size = 0.0016 * Stars.y;
        colour += starLayer(d, 60.0, Stars.x * 0.55, size, pixel);
        colour += starLayer(d, 140.0, Stars.x * 0.35, size * 0.55, pixel) * 0.7;
    }
    if (Stars.w > 0.5) colour += shooting(world);

    if (style == 2 && away < 12.0) {
        vec2 p = vec2(dot(world - Hole.xyz, right), dot(world - Hole.xyz, top)) / Hole.w;
        colour *= smoothstep(0.92, 1.08, away);
        colour += mix(vec3(1.0), First.rgb, 0.35) * exp(-abs(away - 1.12) * 14.0);
        // The disc is a flat ring seen almost edge on; its near half passes in front of the hole.
        vec2 q = vec2(p.x, (p.y + p.x * 0.12) * 4.0);
        float ring = length(q);
        float disc = smoothstep(1.25, 1.7, ring) * (1.0 - smoothstep(2.6, 4.2, ring));
        if (q.y > 0.0) disc *= smoothstep(0.95, 1.1, away);
        float swirl = textureLod(CloudSampler, vec2(atan(q.y, q.x) / PI + Info.y * Extra.y * 0.08, 0.3 + ring * 0.11), 0.0).r;
        vec3 glow = mix(vec3(1.0, 0.95, 0.85), mix(First.rgb, Second.rgb, smoothstep(2.0, 3.8, ring)), smoothstep(1.3, 2.4, ring));
        colour = mix(colour, glow * (0.65 + 1.3 * swirl), disc * 0.95);
        colour += First.rgb * exp(-away * 0.9) * 0.25 * smoothstep(0.95, 1.2, away);
    }

    fragColor = vec4(colour * Info.w, Info.z * fade);
}
