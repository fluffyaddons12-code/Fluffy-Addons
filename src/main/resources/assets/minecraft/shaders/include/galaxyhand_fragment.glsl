#version 330

// Galaxy Hand – fragment helpers. Needs <minecraft:globals.glsl> (GameTime, ScreenSize).
// Live settings come from the mod (see galaxyhand_vertex.glsl):
//   A = (style, brightness, vaporPhase, vaporOpacity)
//   B = (galaxyOpacity, yaw 0..1, pitch 0..1, cosmicEffects 0/1)
//   D = (twinkleAmount 0..1, patternSize 0.2..2, starDrift 0..9 (0-7 = N..NW, 8 = random, 9 = still), outlineBrightness 0..2)
//   C = (starDensity 0..0.5, vaporAngle 0..1 (0 = up, clockwise; 1.0 = random/multi), outline 0/1, followLook 0/1)

#define GALAXY_LINE_PX 1.25        // outline thickness in screen pixels
#define GALAXY_STYLES 30
#define GALAXY_CUSTOM 31     // the player's own three colours
#define GALAXY_PERIOD 12.0        // galaxy units per full 360-degree turn (pattern repeats seamlessly)

// Palettes: low, high, accent (nebula), void, glow, line, vapor
const vec3 G_LOW[GALAXY_STYLES] = vec3[](
    vec3(0.26, 0.36, 0.92), vec3(0.020, 0.018, 0.075), vec3(0.02, 0.10, 0.18), vec3(0.25, 0.02, 0.02),
    vec3(0.00, 0.10, 0.30), vec3(0.90, 0.90, 0.92), vec3(0.85, 0.45, 0.65), vec3(0.26, 0.36, 0.92),
    vec3(0.000, 0.000, 0.000), vec3(0.350, 0.050, 0.300), vec3(0.000, 0.120, 0.050), vec3(0.100, 0.050, 0.200),
    vec3(0.080, 0.000, 0.000), vec3(0.550, 0.750, 1.000), vec3(0.050, 0.100, 0.000), vec3(0.550, 0.700, 0.850),
    vec3(0.150, 0.100, 0.350),
    vec3(0.239, 0.000, 0.078),
    vec3(0.478, 0.149, 0.000),
    vec3(0.541, 0.353, 0.000),
    vec3(0.043, 0.290, 0.235),
    vec3(0.004, 0.165, 0.227),
    vec3(0.012, 0.063, 0.290),
    vec3(0.145, 0.027, 0.275),
    vec3(0.290, 0.000, 0.208),
    vec3(0.690, 0.325, 0.247),
    vec3(0.071, 0.000, 0.420),
    vec3(0.169, 0.071, 0.024),
    vec3(0.078, 0.078, 0.086),
    vec3(0.102, 0.039, 0.227));
const vec3 G_HIGH[GALAXY_STYLES] = vec3[](
    vec3(0.70, 0.26, 0.82), vec3(0.075, 0.045, 0.200), vec3(0.05, 0.35, 0.35), vec3(0.80, 0.25, 0.05),
    vec3(0.00, 0.55, 0.75), vec3(1.00, 1.00, 1.00), vec3(1.00, 0.75, 0.85), vec3(0.70, 0.26, 0.82),
    vec3(0.020, 0.020, 0.030), vec3(1.000, 0.550, 0.200), vec3(0.100, 0.600, 0.300), vec3(0.550, 0.350, 0.050),
    vec3(0.450, 0.000, 0.050), vec3(1.000, 0.600, 0.850), vec3(0.350, 0.650, 0.000), vec3(0.850, 0.950, 1.000),
    vec3(0.550, 0.450, 0.850),
    vec3(0.769, 0.039, 0.235),
    vec3(1.000, 0.478, 0.000),
    vec3(1.000, 0.824, 0.122),
    vec3(0.310, 0.878, 0.690),
    vec3(0.000, 0.655, 0.627),
    vec3(0.090, 0.275, 0.847),
    vec3(0.478, 0.169, 0.820),
    vec3(1.000, 0.122, 0.561),
    vec3(1.000, 0.690, 0.541),
    vec3(1.000, 0.180, 0.769),
    vec3(0.710, 0.396, 0.165),
    vec3(0.467, 0.467, 0.490),
    vec3(1.000, 0.353, 0.122));
const vec3 G_ACCENT[GALAXY_STYLES] = vec3[](
    vec3(0.96, 0.52, 0.96), vec3(0.24, 0.13, 0.52), vec3(0.30, 1.00, 0.60), vec3(1.00, 0.70, 0.20),
    vec3(0.40, 0.95, 1.00), vec3(0.80, 0.80, 0.84), vec3(1.00, 0.95, 0.98), vec3(0.96, 0.52, 0.96),
    vec3(0.050, 0.050, 0.060), vec3(1.000, 0.350, 0.450), vec3(0.600, 1.000, 0.500), vec3(1.000, 0.850, 0.350),
    vec3(0.900, 0.100, 0.150), vec3(1.000, 0.950, 1.000), vec3(0.800, 1.000, 0.100), vec3(1.000, 1.000, 1.000),
    vec3(0.850, 0.750, 1.000),
    vec3(1.000, 0.302, 0.475),
    vec3(1.000, 0.753, 0.302),
    vec3(1.000, 0.949, 0.478),
    vec3(0.761, 1.000, 0.941),
    vec3(0.361, 0.949, 0.839),
    vec3(0.310, 0.545, 1.000),
    vec3(0.780, 0.545, 1.000),
    vec3(1.000, 0.541, 0.816),
    vec3(1.000, 0.878, 0.761),
    vec3(0.000, 0.898, 1.000),
    vec3(0.941, 0.690, 0.478),
    vec3(0.847, 0.847, 0.871),
    vec3(1.000, 0.902, 0.420));
const vec3 G_VOID[GALAXY_STYLES] = vec3[](
    vec3(0.10, 0.08, 0.38), vec3(0.000, 0.000, 0.020), vec3(0.01, 0.04, 0.10), vec3(0.08, 0.00, 0.00),
    vec3(0.00, 0.03, 0.12), vec3(0.97, 0.97, 0.98), vec3(0.55, 0.20, 0.40), vec3(0.10, 0.08, 0.38),
    vec3(0.000, 0.000, 0.000), vec3(0.150, 0.020, 0.150), vec3(0.000, 0.050, 0.020), vec3(0.050, 0.020, 0.100),
    vec3(0.000, 0.000, 0.000), vec3(0.400, 0.500, 0.850), vec3(0.020, 0.050, 0.000), vec3(0.300, 0.450, 0.650),
    vec3(0.060, 0.040, 0.180),
    vec3(0.071, 0.000, 0.039),
    vec3(0.180, 0.051, 0.000),
    vec3(0.227, 0.141, 0.000),
    vec3(0.012, 0.129, 0.106),
    vec3(0.000, 0.067, 0.110),
    vec3(0.004, 0.020, 0.133),
    vec3(0.055, 0.008, 0.125),
    vec3(0.110, 0.000, 0.086),
    vec3(0.416, 0.173, 0.165),
    vec3(0.035, 0.000, 0.188),
    vec3(0.071, 0.027, 0.000),
    vec3(0.012, 0.012, 0.016),
    vec3(0.027, 0.008, 0.078));
const vec3 G_GLOW[GALAXY_STYLES] = vec3[](
    vec3(0.95, 0.42, 0.90), vec3(0.30, 0.50, 1.00), vec3(0.30, 1.00, 0.70), vec3(1.00, 0.45, 0.10),
    vec3(0.20, 0.85, 1.00), vec3(0.35, 0.35, 0.40), vec3(1.00, 0.55, 0.75), vec3(1.00, 1.00, 1.00),
    vec3(0.900, 0.900, 1.000), vec3(1.000, 0.500, 0.300), vec3(0.300, 1.000, 0.500), vec3(1.000, 0.800, 0.300),
    vec3(1.000, 0.150, 0.200), vec3(0.600, 0.850, 1.000), vec3(0.600, 1.000, 0.000), vec3(0.700, 0.900, 1.000),
    vec3(0.750, 0.600, 1.000),
    vec3(1.000, 0.184, 0.388),
    vec3(1.000, 0.580, 0.149),
    vec3(1.000, 0.875, 0.200),
    vec3(0.427, 1.000, 0.800),
    vec3(0.122, 0.878, 0.784),
    vec3(0.184, 0.420, 1.000),
    vec3(0.659, 0.302, 1.000),
    vec3(1.000, 0.247, 0.682),
    vec3(1.000, 0.616, 0.478),
    vec3(0.000, 0.941, 1.000),
    vec3(0.878, 0.541, 0.271),
    vec3(0.769, 0.769, 0.800),
    vec3(1.000, 0.690, 0.180));
const vec3 G_LINE[GALAXY_STYLES] = vec3[](
    vec3(1.00, 0.88, 0.99), vec3(0.72, 0.84, 1.00), vec3(0.80, 1.00, 0.90), vec3(1.00, 0.90, 0.70),
    vec3(0.80, 0.97, 1.00), vec3(0.05, 0.05, 0.06), vec3(1.00, 0.95, 0.97), vec3(1.00, 1.00, 1.00),
    vec3(1.000, 1.000, 1.000), vec3(1.000, 0.900, 0.800), vec3(0.850, 1.000, 0.900), vec3(1.000, 0.950, 0.750),
    vec3(1.000, 0.700, 0.700), vec3(1.000, 1.000, 1.000), vec3(0.900, 1.000, 0.700), vec3(1.000, 1.000, 1.000),
    vec3(0.950, 0.900, 1.000),
    vec3(1.000, 0.816, 0.863),
    vec3(1.000, 0.902, 0.769),
    vec3(1.000, 0.984, 0.878),
    vec3(0.914, 1.000, 0.973),
    vec3(0.827, 1.000, 0.973),
    vec3(0.816, 0.871, 0.996),
    vec3(0.925, 0.863, 1.000),
    vec3(1.000, 0.878, 0.949),
    vec3(1.000, 0.957, 0.918),
    vec3(0.902, 0.992, 1.000),
    vec3(1.000, 0.910, 0.824),
    vec3(1.000, 1.000, 1.000),
    vec3(1.000, 0.969, 0.839));
const vec3 G_VAPOR[GALAXY_STYLES] = vec3[](
    vec3(1.00, 0.85, 1.00), vec3(0.55, 0.65, 1.00), vec3(0.70, 1.00, 0.85), vec3(1.00, 0.80, 0.55),
    vec3(0.75, 0.95, 1.00), vec3(0.70, 0.70, 0.74), vec3(1.00, 1.00, 1.00), vec3(1.00, 1.00, 1.00),
    vec3(0.600, 0.600, 0.650), vec3(1.000, 0.800, 0.700), vec3(0.750, 1.000, 0.800), vec3(1.000, 0.900, 0.600),
    vec3(0.900, 0.400, 0.400), vec3(1.000, 1.000, 1.000), vec3(0.800, 1.000, 0.500), vec3(1.000, 1.000, 1.000),
    vec3(0.900, 0.850, 1.000),
    vec3(1.000, 0.651, 0.741),
    vec3(1.000, 0.824, 0.604),
    vec3(1.000, 0.949, 0.659),
    vec3(0.784, 1.000, 0.933),
    vec3(0.659, 0.961, 0.918),
    vec3(0.663, 0.761, 1.000),
    vec3(0.847, 0.722, 1.000),
    vec3(1.000, 0.749, 0.894),
    vec3(1.000, 0.902, 0.839),
    vec3(1.000, 0.608, 0.918),
    vec3(0.957, 0.792, 0.635),
    vec3(0.863, 0.863, 0.886),
    vec3(1.000, 0.851, 0.627));

// A.x = colour theme + 32 * design.
int galaxy_style(vec4 A) {
    int s = int(A.x + 0.5) % 32;
    return s == GALAXY_CUSTOM ? s : min(s, GALAXY_STYLES - 1);
}

int galaxy_design(vec4 A) { return int(A.x + 0.5) / 32; }

vec3 galaxy_packed = vec3(0.0);   // own colours, one 24-bit RGB per float
vec3 gLo, gHi, gAcc, gVoid, gGlow, gLine, gVapor;

vec3 g_unpack(float f) {
    int n = int(f + 0.5);
    return vec3((n >> 16) & 255, (n >> 8) & 255, n & 255) / 255.0;
}

void galaxy_load_palette(int st) {
    if (st == GALAXY_CUSTOM) {
        gLo = g_unpack(galaxy_packed.x);
        gHi = g_unpack(galaxy_packed.y);
        gAcc = g_unpack(galaxy_packed.z);
        gVoid = gLo * 0.3;
        gGlow = gAcc;
        gLine = mix(gAcc, vec3(1.0), 0.7);
        gVapor = mix(gAcc, vec3(1.0), 0.55);
    } else {
        gLo = G_LOW[st];
        gHi = G_HIGH[st];
        gAcc = G_ACCENT[st];
        gVoid = G_VOID[st];
        gGlow = G_GLOW[st];
        gLine = G_LINE[st];
        gVapor = G_VAPOR[st];
    }
}

float galaxy_time() {
    return GameTime * 1200.0;        // seconds; GameTime is 0..1 over 20 minutes
}

float g_hash(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

// Value noise that repeats every `per` cells horizontally (per <= 0: no wrap).
float g_noise(vec2 p, float per) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float x0 = i.x, x1 = i.x + 1.0;
    if (per > 0.0) { x0 = mod(x0, per); x1 = mod(x1, per); }
    float a = g_hash(vec2(x0, i.y));
    float b = g_hash(vec2(x1, i.y));
    float c = g_hash(vec2(x0, i.y + 1.0));
    float d = g_hash(vec2(x1, i.y + 1.0));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

float g_fbm(vec2 p, float per, int octaves) {
    float v = 0.0;
    float a = 0.5;
    for (int i = 0; i < octaves; i++) {
        v += a * g_noise(p, per);
        p = p * 2.0 + vec2(17.0, 9.2);
        per *= 2.0;
        a *= 0.5;
    }
    return v;
}

// One layer of stars. drift: 0-7 = all stars travel towards a compass direction (0 = up,
// clockwise) at their own speeds, 8 = random (every star its own direction), 9 = still.
// Moving stars fade in, travel, and fade out, each on its own timing.
float g_stars(vec2 uv, float scale, float t, float size, float density, float per, float tw, float drift, float flare) {
    vec2 p = uv * scale;
    vec2 cb = floor(p);
    int mode = int(drift + 0.5);
    int reach = mode >= 9 ? 0 : 1;
    float best = 0.0;
    for (int j = -1; j <= 1; j++) {
        for (int i = -1; i <= 1; i++) {
            if (reach == 0 && (i != 0 || j != 0)) continue;
            vec2 cell = cb + vec2(i, j);
            vec2 hc = vec2(per > 0.0 ? mod(cell.x, per * scale) : cell.x, cell.y);
            float h = g_hash(hc);
            if (h < 1.0 - density) continue;
            float r = fract(h * 13.7), r2 = fract(h * 71.3);
            vec2 pos = cell + 0.5 + vec2(g_hash(hc + 3.1) - 0.5, g_hash(hc + 7.7) - 0.5) * 0.6;
            float fade = 1.0;
            if (mode < 9) {
                float ang = mode == 8
                    ? r * 6.2831853 + 0.4 * sin(t * (0.05 + r2 * 0.08) + r * 20.0)
                    : float(mode) / 8.0 * 6.2831853 + (r - 0.5) * 0.35;
                float speed = 0.10 + 0.20 * r2;
                float life = fract(t * speed / 1.6 + r2 * 7.0 + r);
                pos += vec2(sin(ang), cos(ang)) * (life - 0.5) * 1.6;
                fade = sin(life * 3.1415927);
            }
            float d = length(p - pos);
            if (d > size * 6.0) continue;
            float s = 0.5 + 0.5 * sin(t * (1.5 + r * 3.0) + r * 40.0);
            float twinkle = 1.0 + ((0.25 + 1.5 * s * s) - 1.0) * tw;
            float light = smoothstep(size, 0.0, d) + smoothstep(size * 5.0, 0.0, d) * 0.45;
            if (flare > 0.5 && r > 0.75) {   // a few big stars get a cross-shaped sparkle
                vec2 a = abs(p - pos);
                light += (smoothstep(size * 6.0, 0.0, a.x) * smoothstep(size * 0.7, 0.0, a.y)
                        + smoothstep(size * 6.0, 0.0, a.y) * smoothstep(size * 0.7, 0.0, a.x)) * 0.8;
            }
            best = max(best, light * twinkle * fade);
        }
    }
    return best;
}

// Shooting stars: the galaxy is split into cells, and each cell now and then sends one streak across itself.
float g_meteor(vec2 p, float t) {
    vec2 cell = floor(p / vec2(1.5, 1.0));
    vec2 local = p - cell * vec2(1.5, 1.0);
    vec2 key = vec2(mod(cell.x, GALAXY_PERIOD / 1.5), cell.y);
    float clock = t / 3.0 + g_hash(key);
    float life = fract(clock) / 0.3;
    if (life >= 1.0 || g_hash(key + floor(clock) * 0.37) < 0.55) return 0.0;
    vec2 dir = vec2(0.894, -0.447);
    vec2 rel = local - (vec2(0.15, 0.85) + dir * life * 0.9);
    float along = clamp(-dot(rel, dir), 0.0, min(0.45, life * 0.9));
    float d = length(rel + dir * along);
    float tail = 1.0 - along / 0.45;
    return (smoothstep(0.022, 0.0, d) * 1.4 * tail + smoothstep(0.07, 0.0, d) * 0.25 * tail) * sin(life * 3.1415927);
}

vec3 g_hue_rotate(vec3 c, float a) {
    const mat3 toYIQ = mat3(0.299, 0.596, 0.211, 0.587, -0.274, -0.523, 0.114, -0.322, 0.312);
    const mat3 toRGB = mat3(1.0, 1.0, 1.0, 0.956, -0.272, -1.106, 0.621, -0.647, 1.703);
    vec3 yiq = toYIQ * c;
    float s = sin(a), co = cos(a);
    yiq.yz = mat2(co, s, -s, co) * yiq.yz;
    return max(toRGB * yiq, 0.0);
}

// Swirling vapour streams, like smoke in a wind tunnel, flowing towards angle01
// (0 = up, 0.25 = right, ...) in screen space. Returns 0..1 density.
float g_vapor(vec2 uv, float phase, float angle01) {
    float th = angle01 * 6.2831853;
    vec2 dir = vec2(sin(th), cos(th));
    vec2 p = vec2(dot(uv, dir), dot(uv, vec2(-dir.y, dir.x)));   // x along the flow
    vec2 q = p * 1.3;
    vec2 w = vec2(g_fbm(q * vec2(0.7, 1.8) + vec2(-phase * 0.9, 0.0), 0.0, 3),
                  g_fbm(q * vec2(0.7, 1.8) + vec2(-phase * 0.7 + 4.0, 2.3), 0.0, 3));
    float v = g_fbm(vec2(q.x * 0.5 - phase * 0.8, q.y * 2.6) + w * 2.2, 0.0, 5);
    float bands = 0.6 + 0.4 * sin(q.y * 9.0 + w.y * 8.0 - phase * 2.0);
    return clamp(smoothstep(0.45, 0.85, v) * bands, 0.0, 1.0);
}

// ---- other designs. p scrolls with the camera and repeats every 12 units sideways; t is animation time. ----

vec3 g_lava(vec2 p, float t) {
    vec2 q = p * 1.5;
    float w = g_noise(q * 2.0 + vec2(0.0, t * 0.25), 36.0);
    float n = g_fbm(q + vec2(w * 0.9, w * 0.6 - t * 0.12), 18.0, 3);
    float ridge = clamp(1.0 - abs(n - 0.46) * 5.0, 0.0, 1.0);
    vec3 col = mix(gVoid, gLo, smoothstep(0.25, 0.65, n));
    col = mix(col, gHi, smoothstep(0.35, 0.85, ridge));
    return mix(col, gGlow * 1.25, smoothstep(0.75, 1.0, ridge));
}

vec3 g_water(vec2 p, float uvy, float t) {
    float w = g_noise(p * 2.0 + vec2(t * 0.2, t * 0.15), 24.0);
    vec2 q = p * 3.0 + vec2(w * 1.4);
    float a = g_noise(q + vec2(t * 0.45, t * 0.3), 36.0);
    float b = g_noise(q + vec2(-t * 0.35, -t * 0.4) + 5.2, 36.0);
    float c = 1.0 - abs(a - b);
    c *= c; c *= c; c *= c;     // thin bright caustic lines
    vec3 col = mix(gLo, gHi, clamp(uvy * 0.5 + 0.35 + w * 0.4, 0.0, 1.0));
    return col + gGlow * c * 0.55 + gLine * c * c * c * 0.45;
}

vec3 g_lightning(vec2 p, float t) {
    float cloud = g_fbm(p * 1.5 + vec2(t * 0.1, 0.0), 18.0, 3);
    vec3 col = mix(gVoid, gLo, smoothstep(0.25, 0.8, cloud));
    float c0 = floor(p.x / 0.6);
    for (int i = -1; i <= 1; i++) {
        float c = c0 + float(i);
        float k = mod(c, 20.0);
        float beat = floor(t * 3.0 + g_hash(vec2(k, 2.0)) * 3.0);
        float power = 0.25 + 0.75 * smoothstep(0.2, 0.8, g_hash(vec2(k, beat)));
        float x = (c + 0.5) * 0.6
                + (g_noise(vec2(p.y * 3.0 + k * 7.0, beat), 0.0) - 0.5) * 0.55
                + (g_noise(vec2(p.y * 11.0 + k * 3.0, beat), 0.0) - 0.5) * 0.16;
        float d = abs(p.x - x);
        col += (gGlow * smoothstep(0.22, 0.0, d) * 0.6 + gLine * smoothstep(0.022, 0.004, d)) * power;
    }
    return col;
}

vec3 g_aurora(vec2 p, float uvy, float t) {
    vec3 col = mix(gVoid, gLo * 0.6, clamp(0.5 - uvy * 0.5, 0.0, 1.0));
    float streak = 0.55 + 0.45 * g_noise(vec2(p.x * 14.0 + t * 0.3, t * 0.2), 168.0);
    for (int i = 0; i < 3; i++) {
        float fi = float(i);
        float y0 = sin(p.x * 1.5707963 + t * 0.4 + fi * 2.1) * 0.18
                 + g_noise(vec2(p.x * 2.0 + fi * 9.0, t * 0.15 + fi), 24.0) * 0.45;
        float h = mod(p.y - y0 - fi * 0.55 + 0.2, 1.65);
        float a = smoothstep(0.0, 0.06, h) * exp(-h * 2.3);
        col += mix(gHi, i == 1 ? gAcc : gGlow, exp(-h * 6.0)) * a * streak * 1.5;
    }
    col += gLine * g_stars(p, 13.0, t, 0.050, 0.06, GALAXY_PERIOD, 0.6, 9.0, 0.0) * 0.7;
    return col;
}

vec3 g_fire(vec2 p, float uvy, float t) {
    float w = g_noise(vec2(p.x * 3.0, p.y * 2.0 - t * 1.1), 36.0);
    float n = g_fbm(vec2(p.x * 3.0 + w * 0.8, p.y * 2.2 - t * 1.8), 36.0, 3);
    float heat = clamp(n * 1.6 - (uvy + 0.75) * 0.40, 0.0, 1.0);
    vec3 col = mix(gVoid, gLo, smoothstep(0.02, 0.3, heat));
    col = mix(col, gHi, smoothstep(0.25, 0.55, heat));
    col = mix(col, gGlow, smoothstep(0.5, 0.75, heat));
    return mix(col, gLine, smoothstep(0.8, 1.0, heat) * 0.65);
}

vec3 g_holo(vec2 p, float t) {
    float k = p.x * 0.5 + p.y * 0.8 + g_noise(p * 2.0 + vec2(0.0, t * 0.2), 24.0) * 0.45 + t * 0.12;
    float a = k * 6.2831853;
    vec3 col = mix(gLo, gHi, 0.5 + 0.5 * sin(a));
    col = mix(col, gAcc, 0.5 + 0.5 * sin(a * 2.0 + 2.1));
    col += 0.18 * cos(a * 2.0 + vec3(0.0, 2.1, 4.2));   // rainbow foil sheen
    float glint = max(sin(a * 5.0), 0.0);
    glint *= glint; glint *= glint; glint *= glint;
    float scan = 0.9 + 0.1 * sin(p.y * 160.0 - t * 4.0);
    return max(col * scan + gLine * glint * 0.45, 0.0);
}

vec3 g_matrix(vec2 p, float t) {
    vec2 size = vec2(0.075, 0.095);
    vec2 cell = floor(p / size);
    vec2 local = p / size - cell;
    float k = mod(cell.x, 160.0);
    float h = g_hash(vec2(k, 7.0));
    float v = fract(cell.y * size.y / 2.2 + t * (0.18 + 0.3 * h) + h * 13.0);
    float glyph = 0.0;
    if (local.x > 0.12 && local.x < 0.88 && local.y > 0.08 && local.y < 0.92) {
        vec2 bit = floor((local - vec2(0.12, 0.08)) / vec2(0.76, 0.84) * vec2(3.0, 5.0));
        float change = floor(t * (0.6 + h) + g_hash(vec2(k, cell.y)) * 5.0);
        glyph = step(0.48, g_hash(bit + vec2(k * 3.0 + change * 11.0, cell.y * 7.0)));
    }
    float tail = (1.0 - v) * (1.0 - v);
    tail *= tail;
    vec3 col = gVoid * 0.6 + gLo * tail * 0.25;
    col += mix(gHi, gGlow, tail) * glyph * (tail * 1.3 + 0.08);
    return col + gLine * glyph * smoothstep(0.06, 0.0, v);
}

vec3 g_crystal(vec2 p, float t) {
    vec2 q = p * 4.0;
    vec2 cb = floor(q);
    float f1 = 9.0, f2 = 9.0, id = 0.0;
    for (int j = -1; j <= 1; j++) {
        for (int i = -1; i <= 1; i++) {
            vec2 cell = cb + vec2(i, j);
            vec2 hc = vec2(mod(cell.x, 48.0), cell.y);
            float h = g_hash(hc);
            vec2 pos = cell + 0.5 + 0.35 * sin(vec2(h, g_hash(hc + 3.1)) * 40.0 + t * 0.35);
            float d = length(q - pos);
            if (d < f1) { f2 = f1; f1 = d; id = h; } else if (d < f2) { f2 = d; }
        }
    }
    vec3 col = mix(gLo, gHi, fract(id * 7.3));
    col = mix(col, gAcc, step(0.72, fract(id * 3.7)) * 0.7);
    col *= 0.65 + 0.55 * clamp(1.0 - f1, 0.0, 1.0);
    float flash = max(sin(t * 1.3 + id * 43.0), 0.0);
    flash *= flash; flash *= flash; flash *= flash;
    col += gGlow * flash * 0.45;
    return mix(col, gLine, smoothstep(0.07, 0.0, f2 - f1) * 0.75);
}

vec3 g_design(int design, vec2 p, float uvy, float t) {
    if (design == 1) return g_lava(p, t);
    if (design == 2) return g_water(p, uvy, t);
    if (design == 3) return g_lightning(p, t);
    if (design == 4) return g_aurora(p, uvy, t);
    if (design == 5) return g_fire(p, uvy, t);
    if (design == 6) return g_holo(p, t);
    if (design == 7) return g_matrix(p, t);
    return g_crystal(p, t);
}

// clip: interpolated clip-space position of the fragment.
vec3 galaxy_color(vec4 clip, vec4 A, vec4 B, vec4 C, vec4 D) {
    int st = galaxy_style(A);
    vec2 ndc = clip.xy / clip.w;
    float aspect = ScreenSize.x / max(ScreenSize.y, 1.0);
    vec2 uv = vec2(ndc.x * aspect, ndc.y);
    float t = galaxy_time();

    // Follow look: turning right scrolls to the part of the galaxy on your right,
    // looking up shows the part above. Still: fixed like a looping gif.
    vec2 look = C.w > 0.5 ? vec2(B.y * GALAXY_PERIOD, (0.5 - B.z) * 6.0) : vec2(0.0);
    float size = D.y;                 // pattern size: smaller shows more of the design on the hand
    vec2 p = uv / size + look;        // look is added after, so the sideways repeat stays 12 units
    vec2 sv = uv / size;

    galaxy_load_palette(st);
    int design = galaxy_design(A);
    vec3 col;
    if (design > 0) {
        col = g_design(design, p, uv.y, A.z);
    } else {
    float gy = clamp((uv.y + uv.x * 0.35) * 0.9 + 0.55, 0.0, 1.0);
    col = mix(gLo, gHi, smoothstep(0.0, 1.0, gy));

    float per = GALAXY_PERIOD * 1.5;
    vec2 q = p * 1.5;
    vec2 warp = vec2(g_fbm(q + vec2(t * 0.04, t * 0.025), per, 3),
                     g_fbm(q + vec2(-t * 0.035, t * 0.05) + 5.2, per, 3));
    float neb = g_fbm(q + warp * 1.8 + vec2(t * 0.015, -t * 0.01), per, 5);
    col = mix(col, gAcc, smoothstep(0.50, 0.85, neb) * 0.55);
    col = mix(col, gVoid, smoothstep(0.50, 0.15, neb) * 0.60);

    bool fx = B.w > 0.5;
    if (fx) {
        // Bright gas filaments and dark dust lanes, drawn from the noise we already have.
        col *= 1.0 - smoothstep(0.045, 0.0, abs(neb - 0.43)) * 0.30;
        col = mix(col, gGlow, smoothstep(0.045, 0.0, abs(neb - 0.57)) * 0.32);
    }

    float dens = C.x;
    float tw = D.x;
    float drift = D.z;
    float s = 0.0;
    if (dens > 0.001) {
        s += g_stars(p, 7.0, t, 0.045, dens, GALAXY_PERIOD, tw, drift, B.w) * 1.1;
        s += g_stars(p + vec2(0.0, 3.7), 13.0, t, 0.050, dens, GALAXY_PERIOD, tw, drift, 0.0);
        s += g_stars(p + vec2(0.0, 9.1), 24.0, t, 0.060, dens, GALAXY_PERIOD, tw, drift, 0.0) * 0.6;
    }
    if (fx) s += g_meteor(p, t);
    if (st == 5) col = mix(col, vec3(0.0), clamp(s, 0.0, 1.0));   // Void: black stars on white
    else col += mix(vec3(1.0), gLine, 0.3) * s;

    float vap = 0.0;
    if (A.w < 0.004) {
        // vapour is turned off: skip its noise
    } else if (C.y > 0.99) {
        // Random: several streams crossing in different directions, each slowly veering.
        for (int i = 0; i < 3; i++) {
            float fi = float(i);
            float ang = fract(0.13 + fi * 0.37 + 0.06 * sin(t * (0.05 + fi * 0.021) + fi * 2.1));
            vec2 off = vec2(fi * 7.3, fi * 3.1);
            vap = max(vap, g_vapor(sv + off, A.z * (0.8 + fi * 0.2), ang) * (1.0 - fi * 0.15));
        }
    } else {
        vap = g_vapor(sv, A.z, C.y);
    }
    col = mix(col, gVapor, vap * A.w);
    }

    if (st == 7) col = g_hue_rotate(col, t * 0.6 + uv.x * 0.8 + B.y * 6.2831853);   // rainbow
    return col * A.y;
}

// Pixels to the nearest edge of the current quad. Huge for quads that are thin on screen.
float galaxy_quad_edge_px(vec2 q) {
    vec2 w = max(fwidth(q), vec2(1e-5));
    vec2 sizePx = 1.0 / w;
    if (min(sizePx.x, sizePx.y) < 12.0) return 1e4;
    vec2 d = min(q, 1.0 - q) / w;
    return min(d.x, d.y);
}

// True for the thin side strips of flat (extruded) items: their UVs barely change in one direction.
bool galaxy_is_side_strip(sampler2D tex, vec2 uv) {
    vec2 size = vec2(textureSize(tex, 0));
    vec2 dx = dFdx(uv * size);
    vec2 dy = dFdy(uv * size);
    float det = abs(dx.x * dy.y - dx.y * dy.x);
    float len = max(dot(dx, dx), dot(dy, dy));
    return det < len * 0.02;
}

// Pixels to the nearest transparent texel (outline of a flat item sprite).
float galaxy_alpha_edge_px(sampler2D tex, vec2 uv) {
    vec2 size = vec2(textureSize(tex, 0));
    vec2 tc = uv * size;
    vec2 cell = floor(tc);
    vec2 f = tc - cell;
    vec2 w = max(fwidth(tc), vec2(1e-5));
    float best = 1e4;
    for (int x = -1; x <= 1; x++) {
        for (int y = -1; y <= 1; y++) {
            if (x == 0 && y == 0) continue;
            float a = texture(tex, (cell + vec2(x, y) + 0.5) / size).a;
            if (a > 0.1) continue;
            float dx = x > 0 ? (1.0 - f.x) : (x < 0 ? f.x : 0.0);
            float dy = y > 0 ? (1.0 - f.y) : (y < 0 ? f.y : 0.0);
            best = min(best, length(vec2(dx / w.x, dy / w.y)));
        }
    }
    return best;
}

// original: what the game would have drawn. edgePx: distance to the outline. shade: 0..1.
vec3 galaxy_apply(vec3 original, vec4 clip, float shade, float edgePx, vec4 A, vec4 B, vec4 C, vec4 D) {
    if (C.z < 0.5) edgePx = 1e4;   // outline turned off
    int st = galaxy_style(A);
    vec3 col = galaxy_color(clip, A, B, C, D);
    col *= mix(0.6, 1.08, shade);
    // Outline is only the thin edge line: no glow bleeding into the rest of the model.
    float line = 1.0 - smoothstep(GALAXY_LINE_PX, GALAXY_LINE_PX + 1.0, edgePx);
    vec3 glowCol = gGlow;
    vec3 lineCol = gLine;
    if (st == 7) {
        float h = galaxy_time() * 0.6 + B.y * 6.2831853;
        glowCol = g_hue_rotate(vec3(0.95, 0.42, 0.90), h);
        lineCol = mix(vec3(1.0), glowCol, 0.3);
    }
    // Outline brightness D.w (0..2): below 1 fades the line out, above 1 pushes it to full white (black on Void).
    lineCol = mix(lineCol, st == 5 ? vec3(0.0) : vec3(1.0), clamp(D.w - 1.0, 0.0, 1.0));
    col = mix(col, lineCol, line * min(D.w, 1.0));
    return mix(original, col, B.x);
}
