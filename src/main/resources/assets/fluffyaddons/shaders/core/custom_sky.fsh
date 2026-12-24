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
    vec4 Sun;     // sun direction x and y (it moves east to west), how much it is day, star angle
    vec4 Glow;    // sunrise and sunset colour, strength
    vec4 Day;     // the game's sky colour, moon phase
    vec4 Moon;    // moon direction x and y, radius in radians, style (0 = the game's moon)
    vec4 MoonLook; // tint, glow
    vec4 Disc;    // sun direction x and y, radius in radians, style (0 = the game's sun)
    vec4 DiscLook; // tint, glow
};

layout(location = 0) in vec2 texCoord;
// Worked out once for the whole sky by the vertex shader.
layout(location = 1) flat in vec4 Lean;   // cos and sin of the tilt, cos and sin of the turning
layout(location = 2) flat in vec2 Rise;   // cos and sin of the star angle
layout(location = 3) flat in vec4 Tail0;  // shooting star: tail, 1 while it flies
layout(location = 4) flat in vec4 Line0;  // tail to head, how bright
layout(location = 5) flat in vec4 Tail1;
layout(location = 6) flat in vec4 Line1;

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

// Which side of a cube a direction goes through, and where on it.
void cube(vec3 d, out vec2 uv, out float face) {
    vec3 a = abs(d);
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
}

// One possible star in each cell of a grid on the six sides of a cube, so they don't bunch up at the top.
vec3 starLayer(vec2 uv, float face, float cells, float amount, float size, float pixel) {
    vec2 at = uv * cells;
    vec3 id = vec3(floor(at), face + cells);
    if (hash(id) > amount) return vec3(0.0);
    vec2 middle = 0.2 + 0.6 * vec2(hash(id + 17.0), hash(id + 41.0));
    float far = length(fract(at) - middle) / cells;
    // Past the widest a star here could be: nothing to add.
    if (far >= max(size * 1.5, pixel * 0.7)) return vec3(0.0);
    float strength = 0.35 + 0.65 * hash(id + 5.0);
    float radius = max(size * (0.5 + strength), pixel * 0.7);
    float light = smoothstep(radius, radius * 0.2, far) * strength;
    light *= 1.0 - Stars.z * (0.5 + 0.5 * sin(Info.y * (1.0 + 4.0 * hash(id + 9.0)) + 40.0 * hash(id + 3.0)));
    float hue = hash(id + 23.0);
    vec3 tint = Extra.z < 0.5 ? vec3(1.0) : hue < 0.25 ? vec3(0.7, 0.8, 1.0) : hue > 0.8 ? vec3(1.0, 0.82, 0.65) : vec3(1.0);
    return tint * light;
}

float shootingStar(vec3 d, vec4 tail, vec4 line) {
    float k = clamp(dot(d - tail.xyz, line.xyz) / max(dot(line.xyz, line.xyz), 1e-6), 0.0, 1.0);
    float far = length(d - tail.xyz - line.xyz * k);
    return smoothstep(0.0025 * (0.3 + k), 0.0, far) * k * line.w;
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
    float strength = First.w;
    if (Motion.z > 0.0) strength *= 1.0 - Motion.z * (0.5 + 0.5 * sin(Info.y * 1.3 + uv.x * 12.566)) * 0.6;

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
            float h = abs(d.y) - base;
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

// The moon as a lit ball, drawn over whatever is behind it.
vec3 moon(vec3 world, vec3 colour, float pixel) {
    vec3 at = vec3(Moon.x, Moon.y, 0.0);
    float up = smoothstep(-0.15, 0.02, at.y);
    if (up <= 0.0 || dot(world, at) <= 0.0) return colour;
    vec3 right = vec3(0.0, 0.0, 1.0);
    vec3 top = cross(right, at);
    vec2 p = vec2(dot(world, right), dot(world, top)) / Moon.z;
    float far = length(p);
    if (far > 6.0) return colour;
    int style = int(Moon.w + 0.5) - 1;
    float soft = max(pixel / Moon.z, 0.02);
    float phase = Day.w / 8.0 * 2.0 * PI;
    bool phased = style == 0 || style == 2;
    vec3 tint = style == 0 ? vec3(0.92, 0.93, 0.98) : style == 2 ? vec3(0.95, 0.25, 0.16) : MoonLook.rgb;
    float seen = phased ? 0.3 + 0.7 * (0.5 + 0.5 * cos(phase)) : 1.0;
    colour += tint * MoonLook.w * seen * up * (exp(-max(far - 1.0, 0.0) * 2.2) * 0.35 + exp(-far * 0.6) * 0.12);

    float ball = smoothstep(1.0 + soft, 1.0 - soft, far) * up;
    if (ball > 0.0) {
        vec3 n = vec3(p, sqrt(max(1.0 - far * far, 0.0)));
        vec3 face;
        float noise = textureLod(CloudSampler, p * 0.09 + vec2(0.31, 0.5), 0.0).g;
        float fine = textureLod(CloudSampler, p * 0.23 + vec2(0.62, 0.45), 0.0).r;
        if (style == 1) {
            face = mix(tint, vec3(1.0), 0.1 + 0.5 * n.z * n.z) * (0.9 + 0.2 * fine);
        } else if (style == 3) {
            // Bands round the planet.
            float band = 0.5 + 0.5 * sin((p.y + p.x * 0.25) * 11.0 + noise * 4.0);
            float light = clamp(dot(n, normalize(vec3(-0.6, 0.4, 0.7))), 0.0, 1.0);
            face = mix(tint * 0.55, mix(tint, vec3(1.0), 0.45), band) * (0.12 + 0.95 * light);
        } else {
            float seas = smoothstep(0.25, 0.75, noise);
            float craters = 1.0;
            for (int i = 0; i < 9; i++) {
                float k = float(i);
                vec2 c = vec2(hash(vec3(k, 1.0, 5.0)), hash(vec3(k, 2.0, 5.0))) * 1.6 - 0.8;
                float r = 0.06 + 0.16 * hash(vec3(k, 3.0, 5.0));
                float q = length(p - c) / r;
                craters += smoothstep(1.25, 1.0, q) * smoothstep(0.7, 1.0, q) * 0.14 - smoothstep(1.0, 0.6, q) * 0.12;
            }
            float light = smoothstep(-0.12, 0.25, dot(n, vec3(sin(phase), 0.0, cos(phase))));
            face = tint * (1.0 - 0.38 * seas + 0.25 * (fine - 0.5)) * craters * (0.55 + 0.45 * n.z) * (0.07 + 0.93 * light);
        }
        colour = mix(colour, face, ball);
    }
    if (style == 3) {
        vec2 q = vec2(p.x * 0.94 + p.y * 0.34, (p.y * 0.94 - p.x * 0.34) * 3.6);
        float r = length(q);
        float ring = smoothstep(1.3, 1.45, r) * (1.0 - smoothstep(2.1, 2.3, r)) * (0.6 + 0.4 * sin(r * 26.0));
        // The far half goes behind the planet.
        if (q.y > 0.0) ring *= 1.0 - ball;
        colour = mix(colour, mix(tint, vec3(1.0), 0.55), ring * 0.85 * up);
    }
    return colour;
}

// The sun, drawn over whatever is behind it.
vec3 sun(vec3 world, vec3 colour, float pixel) {
    vec3 at = vec3(Disc.x, Disc.y, 0.0);
    float up = smoothstep(-0.15, 0.02, at.y);
    if (up <= 0.0 || dot(world, at) <= 0.0) return colour;
    vec3 right = vec3(0.0, 0.0, 1.0);
    vec3 top = cross(right, at);
    vec2 p = vec2(dot(world, right), dot(world, top)) / Disc.z;
    float far = length(p);
    if (far > 7.0) return colour;
    int style = int(Disc.w + 0.5) - 1;
    float soft = max(pixel / Disc.z, 0.02);
    vec3 tint = DiscLook.rgb;
    float out1 = max(far - 1.0, 0.0);
    // Fades to nothing before the cut at seven radii.
    float edge = 1.0 - smoothstep(4.5, 7.0, far);
    float halo = (exp(-out1 * 2.0) * 0.6 + exp(-far * 0.55) * 0.3) * DiscLook.w * edge;
    float ball = smoothstep(1.0 + soft, 1.0 - soft, far) * up;
    float angle = atan(p.y, p.x) / (2.0 * PI);
    if (style == 2) { // eclipse: a black disc inside a thin ragged crown
        float flare = textureLod(CloudSampler, vec2(angle * 3.0 + Info.y * 0.004, 0.4), 0.0).g;
        colour += mix(tint, vec3(1.0), exp(-out1 * 8.0)) * (exp(-out1 * (2.5 + 5.0 * (1.0 - flare))) * edge + halo * 0.4) * up;
        return mix(colour, vec3(0.012, 0.008, 0.02), ball);
    }
    colour += tint * halo * up;
    vec3 face;
    if (style == 0) { // slowly boiling surface with rays
        vec2 flow = vec2(Info.y * 0.006, 0.0);
        float a = textureLod(CloudSampler, p * 0.11 + vec2(0.4, 0.5) + flow, 0.0).r;
        float b = textureLod(CloudSampler, p * 0.23 + vec2(0.7, 0.45) - flow, 0.0).g;
        face = mix(tint * 0.85, vec3(1.0, 0.97, 0.85), clamp(0.25 + a * 0.8 + b * 0.5 - far * far * 0.35, 0.0, 1.0));
        float rays = 0.5 + 0.3 * sin(angle * 2.0 * PI * 9.0 + Info.y * 0.3) + 0.2 * sin(angle * 2.0 * PI * 17.0 - Info.y * 0.5);
        colour += tint * rays * exp(-out1 * 1.3) * DiscLook.w * edge * (1.0 - ball) * up;
    } else if (style == 1) {
        face = mix(tint, vec3(1.0), 0.85 - 0.6 * min(far * far, 1.0));
    } else { // yellow above, the colour below, cut by dark stripes that widen downwards
        face = mix(tint * vec3(1.0, 0.45, 1.1), mix(tint, vec3(1.0, 0.95, 0.5), 0.6), clamp(p.y * 0.55 + 0.5, 0.0, 1.0));
        float below = clamp(-p.y + 0.15, 0.0, 1.0);
        ball *= below <= 0.0 ? 1.0 : smoothstep(below * 0.55 - 0.08, below * 0.55 + 0.08, fract(p.y * 4.5 - Info.y * 0.15));
    }
    return mix(colour, face, ball);
}

void main() {
    vec4 far = ToWorld * vec4(texCoord * 2.0 - 1.0, 0.5, 1.0);
    vec3 world = normalize(far.xyz / far.w);
    int style = int(Info.x + 0.5);
    float pixel = length(fwidth(world));

    // Fully faded out below the horizon: nothing to add, so none of the sky is worked out there.
    float fade = Extra.x <= 0.0 ? 1.0 : smoothstep(-Extra.x * 0.35, Extra.x * 0.6, world.y);
    if (fade <= 0.0) discard;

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
    // Clouds and stars rise and set with the time, as the game's stars do.
    // The sky leans by the tilt and turns slowly about its own axis.
    float ct = Lean.x, st = Lean.y, cs = Lean.z, ss = Lean.w;
    float ca = Rise.x, sa = Rise.y;
    vec3 timed = vec3(ca * look.x + sa * look.y, ca * look.y - sa * look.x, look.z);
    vec3 d = vec3(timed.x, ct * timed.y - st * timed.z, st * timed.y + ct * timed.z);
    d = vec3(cs * d.x - ss * d.z, d.y, ss * d.x + cs * d.z);
    // Gradient and aurora stay level with the horizon.
    vec3 colour = clouds(style == 5 || style == 6 ? look : d, style);
    float day = Sun.z;
    if (day > 0.0) {
        // By day the clouds turn into pale washes of their colours over blue sky.
        vec3 extra = max(colour - Back.rgb, 0.0);
        float thick = clamp(max(max(extra.r, extra.g), extra.b) * 1.2, 0.0, 0.8);
        vec3 tint = extra / max(max(max(extra.r, extra.g), extra.b), 0.001);
        vec3 light = mix(Day.rgb, mix(tint, vec3(1.0), 0.25), thick);
        colour = mix(colour, light, day * (style == 5 ? 0.85 : 1.0));
    }

    float dark = 1.0 - 0.92 * day;
    if (Stars.x > 0.0) {
        float size = 0.0016 * Stars.y;
        vec2 uv;
        float face;
        cube(d, uv, face);
        colour += starLayer(uv, face, 60.0, Stars.x * 0.55, size, pixel) * dark;
        colour += starLayer(uv, face, 140.0, Stars.x * 0.35, size * 0.55, pixel) * 0.7 * dark;
    }
    // Most of the time none is flying.
    if (Tail0.w > 0.5) colour += shootingStar(world, Tail0, Line0) * dark;
    if (Tail1.w > 0.5) colour += shootingStar(world, Tail1, Line1) * dark;

    if (Glow.a > 0.0) {
        // Strongest along the horizon on the sun's side, with a faint ring all the way round.
        float side = max(dot(normalize(world.xz + vec2(1e-5, 0.0)), vec2(sign(Sun.x), 0.0)), 0.0);
        float low = exp(-abs(world.y) * 3.5);
        colour = mix(colour, Glow.rgb, Glow.a * low * (0.25 + 0.75 * side * side));
    }

    if (Disc.w > 0.5) colour = sun(world, colour, pixel);
    if (Moon.w > 0.5) colour = moon(world, colour, pixel);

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

    colour *= Info.w;
    // Above 100% the black parts are lifted too, or a dark sky would hardly change.
    if (Info.w > 1.0) colour += max(1.0 - colour, 0.0) * (Info.w - 1.0) * 0.12;
    fragColor = vec4(colour, Info.z * fade);
}
