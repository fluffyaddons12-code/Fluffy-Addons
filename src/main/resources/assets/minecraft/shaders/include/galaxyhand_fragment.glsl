#version 330

// Hand Customization - fragment helpers. Needs <minecraft:globals.glsl> for ScreenSize, or a GALAXY_ASPECT define.
// Live settings come from the mod (see galaxyhand_vertex.glsl):
//   A = (style + 32 * design, brightness, time in seconds at the chosen speed, smoke opacity)
//   B = (effect opacity, yaw 0..1, pitch 0..1, cosmic effects 0/1)
//   C = (star density 0..0.5, smoke angle 0..1 (0 = up, clockwise; 1.0 = random), outline 0/1, follow look 0/1)
//   D = (twinkle 0..1, picture size 0.1..4, star drift 0..9 (0-7 = N..NW, 8 = random, 9 = still), outline brightness 0..2)
//   edge glow (0..3) and whether the glow pass draws the outline come in galaxy_edge.

#ifndef GALAXY_ASPECT
#define GALAXY_ASPECT (ScreenSize.x / max(ScreenSize.y, 1.0))
#endif
#define GALAXY_STYLES 30
#define GALAXY_CUSTOM 31     // the player's own three colours
#define GALAXY_PERIOD 12.0        // pattern units per full 360-degree turn (every design repeats seamlessly)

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

// A.x = colour theme + 32 * design, + 512 * the look it is replacing.
int galaxy_style(vec4 A) {
    int s = int(A.x + 0.5) % 32;
    return s == GALAXY_CUSTOM ? s : min(s, GALAXY_STYLES - 1);
}

int galaxy_design(vec4 A) { return int(A.x + 0.5) / 32 % 16; }

vec3 galaxy_packed = vec3(0.0);   // own colours, one 24-bit RGB per float
float galaxy_wave = 0.75;         // see galaxyhand_vertex.glsl; .75 = no wave
vec3 gLo, gHi, gAcc, gVoid, gGlow, gLine, gVapor;
vec3 gDeep;                       // the darkest shade; stays white on the Void theme
vec3 gOpt = vec3(1.0);            // the design's own three settings, 0..2 with 1 = normal
vec3 gOptBefore = vec3(1.0);      // the same for the design a wave is replacing
float gLineWidth = 1.25;          // outline thickness in screen pixels
float gInk = 0.0;                 // 1 on the white Void theme, where light is drawn as dark ink

vec3 g_unpack(float f) {
    int n = int(f + 0.5);
    return vec3((n >> 16) & 255, (n >> 8) & 255, n & 255) / 255.0;
}

// Takes apart what galaxyhand_vertex.glsl packed together to fit the few values a shader can pass on.
void galaxy_unpack(float options, inout vec4 C, inout vec4 D) {
    int now = int(options + 0.5), c = int(C.z + 0.5), d = int(D.z + 0.5);
    int was = (c >> 9) << 12 | d >> 4;
    gOpt = vec3((now >> 16) & 255, (now >> 8) & 255, now & 255) / 127.0;
    gOptBefore = vec3((was >> 16) & 255, (was >> 8) & 255, was & 255) / 127.0;
    gLineWidth = max(float((c >> 1) & 255) / 16.0 * 0.75, 1.0);
    C.z = float(c & 1);
    D.z = float(d & 15);
}

// A pattern size that still fits a whole number of times around you, so there is never a seam.
float g_fit(float cells, float size, float evenly) {
    return max(floor(cells / clamp(size, 0.35, 2.0) / evenly + 0.5), 1.0) * evenly;
}

void galaxy_load_palette(int st) {
    gInk = st == 5 ? 1.0 : 0.0;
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
    gDeep = gInk > 0.5 ? gVoid : gVoid * 0.55;
}

// Adds light of colour c. On the white theme it darkens towards c instead, or it would all burn out.
vec3 g_lit(vec3 col, vec3 c, float k) {
    return gInk > 0.5 ? mix(col, c * 0.45, clamp(k, 0.0, 1.0)) : col + c * k;
}

// Fixed random numbers 0..1 for every spot of a grid. They work in whole numbers on purpose: a graphics card may round
// the same decimal sum differently in two places, and then neighbouring squares of a pattern no longer fit together.
uvec4 g_mix(uvec4 n) {
    n = (n ^ (n >> 15u)) * 2246822519u;
    return (n ^ (n >> 14u)) >> 8u;
}

// For grid squares: p holds whole numbers.
float g_cell(vec2 p) {
    ivec2 c = ivec2(floor(p + 0.5));
    uint n = uint(c.x) * 1597334673u ^ uint(c.y) * 3812015801u;
    n = (n ^ (n >> 15u)) * 2246822519u;
    return float((n ^ (n >> 14u)) >> 8u) * 5.9604645e-8;
}

// For anything else, in steps of 1/64.
float g_hash(vec2 p) {
    return g_cell(p * 64.0);
}

// x mod per for whole numbers; plain mod() may return per itself instead of 0.
float g_wrap(float x, float per) {
    return x - per * floor((x + 0.5) / per);
}

mat2 g_rot(float a) {
    float s = sin(a), c = cos(a);
    return mat2(c, s, -s, c);
}

// Value noise that repeats every `per` cells horizontally (per <= 0: no wrap).
float g_noise(vec2 p, float per) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float x1 = i.x + 1.0;
    if (per > 0.0) {
        i.x = g_wrap(i.x, per);
        x1 = i.x > per - 1.5 ? 0.0 : i.x + 1.0;
    }
    // The four corners at once, the same way as g_cell.
    ivec3 c = ivec3(floor(vec3(i.x, x1, i.y) + 0.5));
    uvec2 cx = uvec2(c.xy) * 1597334673u;
    uint cy = uint(c.z) * 3812015801u;
    vec4 h = vec4(g_mix(cx.xyxy ^ uvec4(cy, cy, cy + 3812015801u, cy + 3812015801u))) * 5.9604645e-8;
    vec2 m = mix(h.xz, h.yw, f.x);
    return mix(m.x, m.y, f.y);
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

// Irregular cells that slowly move. x = distance to the nearest centre, y = distance to the border, z = the cell's own number.
vec3 g_cells(vec2 q, float per, float t) {
    vec2 cb = floor(q);
    float f1 = 9.0, f2 = 9.0, id = 0.0;
    for (int j = -1; j <= 1; j++) {
        for (int i = -1; i <= 1; i++) {
            vec2 cell = cb + vec2(i, j);
            float h = g_cell(vec2(g_wrap(cell.x, per), cell.y));
            vec2 d = q - cell - 0.5 - 0.36 * sin(vec2(h * 40.0, h * 77.0) + t);
            float l = dot(d, d);
            if (l < f1) { f2 = f1; f1 = l; id = h; } else if (l < f2) { f2 = l; }
        }
    }
    f1 = sqrt(f1);
    return vec3(f1, sqrt(f2) - f1, id);
}

// One layer of stars. drift: 0-7 = travel towards a compass direction, 8 = each its own way, 9 = still.
// x = light, y = how warm the star's colour is.
vec2 g_stars(vec2 uv, float scale, float t, float size, float density, float tw, float drift, float flare) {
    vec2 p = uv * scale;
    int mode = int(drift + 0.5);
    // No star strays more than a square from its own middle, so the four nearest squares are enough.
    vec2 cb = floor(mode >= 9 ? p : p - 0.5);
    int reach = mode >= 9 ? 0 : 1;
    ivec2 c = ivec2(floor(vec2(g_wrap(cb.x, GALAXY_PERIOD * scale), cb.y) + 0.5));
    ivec2 c1 = ivec2(c.x + 1 >= int(GALAXY_PERIOD * scale + 0.5) ? 0 : c.x + 1, c.y + 1);
    vec4 all = vec4(g_mix(uvec4(c.x, c1.x, c.x, c1.x) * 1597334673u ^ uvec4(c.y, c.y, c1.y, c1.y) * 3812015801u)) * 5.9604645e-8;
    vec2 best = vec2(0.0);
    // Most squares hold no star.
    if (reach == 0 ? all.x < 1.0 - density : max(max(all.x, all.y), max(all.z, all.w)) < 1.0 - density) return best;
    for (int j = 0; j <= reach; j++) {
        for (int i = 0; i <= reach; i++) {
            float h = all[j * 2 + i];
            if (h < 1.0 - density) continue;
            vec2 cell = cb + vec2(i, j);
            float r = fract(h * 137.7), r2 = fract(h * 713.3);
            vec2 pos = cell + 0.5 + (vec2(r, r2) - 0.5) * 0.6;
            float fade = 1.0;
            if (mode < 9) {
                float ang = mode == 8 ? r * 6.2831853 : (float(mode) + (r - 0.5) * 0.45) * 0.7853982;
                float life = fract(t * (0.09 + 0.17 * r2) + r2 * 7.0 + r);
                pos += vec2(sin(ang), cos(ang)) * (life - 0.5) * 1.1;
                fade = sin(life * 3.1415927);
            }
            vec2 v = p - pos;
            float d = length(v);
            if (d > size * 9.0) continue;
            float s = 0.5 + 0.5 * sin(t * (1.5 + r * 3.0) + r * 40.0);
            float light = smoothstep(size, size * 0.3, d) + 0.35 * exp(-d * d / (size * size * 5.0));
            if (flare > 0.5 && r > 0.55) {   // the bigger ones get long, thin rays
                vec2 a = abs(v) / size;
                float ray = max(1.0 - max(a.x / 8.5, a.y * 1.6), 0.0) + max(1.0 - max(a.y / 8.5, a.x * 1.6), 0.0);
                light = light * 1.3 + ray * ray * 0.9;
            }
            light *= fade * mix(1.0, 0.3 + 1.4 * s * s, tw);
            if (light > best.x) best = vec2(light, r2);
        }
    }
    return best;
}

vec3 g_star_colour(vec2 star) {
    return mix(mix(gLine, vec3(1.0), 0.5), star.y > 0.5 ? gGlow : gAcc, abs(star.y - 0.5) * 0.9);
}

// Small bright dots that rise and sway, one per cell: embers, sparks, bubbles.
float g_risers(vec2 p, float scale, float t, float size, float amount) {
    vec2 q = p * scale;
    float col = floor(q.x);
    float hc = g_cell(vec2(g_wrap(col, GALAXY_PERIOD * scale), 3.0));
    q.y -= t * (0.7 + hc) * scale * 0.35 + hc * 19.0;
    vec2 cell = floor(q);
    float h = g_cell(vec2(g_wrap(cell.x, GALAXY_PERIOD * scale), cell.y));
    if (h > amount) return 0.0;
    float r = fract(h * 97.3);
    vec2 pos = vec2(0.5 + 0.28 * sin(t * (1.0 + r * 2.0) + r * 30.0), 0.3 + 0.4 * r);
    float d = length(fract(q) - pos) / (size * (0.5 + r));
    return exp(-d * d * 2.0) * (0.6 + 0.4 * sin(t * 9.0 + r * 60.0));
}

// Shooting stars: each cell now and then sends one streak across itself.
float g_meteor(vec2 p, float t) {
    vec2 cell = floor(p / vec2(1.5, 1.0));
    vec2 local = p - cell * vec2(1.5, 1.0);
    vec2 key = vec2(g_wrap(cell.x, GALAXY_PERIOD / 1.5), cell.y);
    float clock = t / 3.4 + g_cell(key);
    float life = fract(clock) / 0.26;
    if (life >= 1.0 || g_hash(key + floor(clock) * 0.37) < 0.5) return 0.0;
    vec2 dir = vec2(0.894, -0.447);
    vec2 rel = local - (vec2(0.12, 0.88) + dir * life);
    float along = clamp(-dot(rel, dir), 0.0, min(0.55, life));
    float d = length(rel + dir * along);
    float tail = 1.0 - along / 0.55;
    tail *= tail;
    return (smoothstep(0.016, 0.0, d) * 1.6 + smoothstep(0.08, 0.0, d) * 0.3) * tail * sin(life * 3.1415927);
}

vec3 g_hue_rotate(vec3 c, float a) {
    const mat3 toYIQ = mat3(0.299, 0.596, 0.211, 0.587, -0.274, -0.523, 0.114, -0.322, 0.312);
    const mat3 toRGB = mat3(1.0, 1.0, 1.0, 0.956, -0.272, -1.106, 0.621, -0.647, 1.703);
    vec3 yiq = toYIQ * c;
    float s = sin(a), co = cos(a);
    yiq.yz = mat2(co, s, -s, co) * yiq.yz;
    return max(toRGB * yiq, 0.0);
}

// Thin silky smoke flowing towards angle01 (0 = up, 0.25 = right, ...). Returns 0..1.
float g_vapor(vec2 uv, float t, float angle01) {
    float th = angle01 * 6.2831853;
    vec2 dir = vec2(sin(th), cos(th));
    vec2 q = vec2(dot(uv, dir) - t * 0.35, dot(uv, vec2(-dir.y, dir.x)));
    float bend = g_noise(q * vec2(1.1, 1.6), 0.0);
    float body = g_noise(vec2(q.x * 0.9, q.y * 3.2 + bend * 3.5), 0.0);
    float silk = 1.0 - abs(2.0 * g_noise(vec2(q.x * 1.3 + 7.0, q.y * 6.0 + bend * 6.5), 0.0) - 1.0);
    return smoothstep(0.35, 0.95, body) * (0.35 + 0.65 * silk * silk);
}

// ---- the designs. p scrolls with the camera and repeats every 12 units sideways; t is animation time. ----

// Two-colour nebula with bright folds, little spiral galaxies and layered stars.
vec3 g_galaxy(vec2 p, vec2 sv, float t, vec4 A, vec4 B, vec4 C, vec4 D) {
    vec2 q = p * 1.5;
    vec2 w = vec2(g_noise(q + vec2(t * 0.05, 0.0), 18.0), g_noise(q + vec2(5.0, 5.2 - t * 0.04), 18.0));
    float n = g_fbm(q + w * 1.3, 18.0, 4) * 1.07;
    float fold = 1.0 - abs(2.0 * n - 1.0) * 2.2;
    fold = max(fold, 0.0);
    fold *= fold * fold;
    vec3 col = mix(gVoid, mix(gLo, gHi, smoothstep(0.35, 0.75, w.x)), smoothstep(0.25, 0.60, n));
    col = mix(col, gAcc, smoothstep(0.42, 0.95, n) * 0.80);
    // The brightest gas glows in two colours, and thin dark dust runs through it.
    col = g_lit(col, mix(gGlow, gVapor, smoothstep(0.35, 0.65, w.x)), smoothstep(0.50, 1.05, n + (w.y - 0.5) * 0.35) * 0.60 * gOpt.x);
    col *= 1.0 - fold * min(0.35 * gOpt.y, 0.8) * smoothstep(0.35, 0.65, w.y) * (1.0 - gInk);
    float light = 0.0;
    bool fx = B.w > 0.5;
    if (fx) {
        // Spiral galaxies, one in most cells, each with its own size, tilt and turn.
        vec2 cs = vec2(2.0, 1.6);
        vec2 cell = floor(p / cs);
        float h = g_cell(vec2(g_wrap(cell.x, 6.0), cell.y));
        if (h > 0.25) {
            float r1 = fract(h * 37.7), r2 = fract(h * 91.3);
            vec2 v = p - (cell + 0.5 + (vec2(r1, r2) - 0.5) * 0.4) * cs;
            v = g_rot(r1 * 6.2831853) * v * (1.5 + r2);
            v.y *= 1.7 + r2;
            float r = length(v);
            if (r < 1.0) {
                float arms = 0.5 + 0.5 * cos(2.0 * atan(v.y, v.x) - 7.0 * log(r + 0.05) - t * 0.35);
                float disc = exp(-r * 5.0) * smoothstep(1.0, 0.5, r);
                col = g_lit(col, mix(gGlow, gAcc, r2), disc * (0.25 + arms * arms * 1.15));
                col = g_lit(col, gLine, exp(-r * 20.0) * 1.1);
            }
        }
        light += g_meteor(p, t);
    }
    if (C.x > 0.001 && gOpt.z > 0.02) {
        float star = 0.3 + 0.7 * gOpt.z;
        vec2 s = g_stars(p, 5.0, t, 0.040 * star, C.x * 1.5, D.x, D.z, B.w);
        vec2 s2 = g_stars(p + vec2(0.0, 3.7), 11.0, t, 0.055 * star, C.x * 1.5, D.x, D.z, 0.0);
        vec2 s3 = g_stars(p + vec2(0.0, 9.1), 30.0, t, 0.110 * star, C.x * 1.2, D.x, 9.0, 0.0);   // fine dust, always still
        col = g_lit(col, g_star_colour(s), s.x * 1.1);
        col = g_lit(col, g_star_colour(s2), s2.x * 0.9);
        light += s3.x * 0.45;
    }
    col = g_lit(col, gLine, light);
    if (A.w > 0.004) {
        float v;
        if (C.y > 0.99) {   // random: two streams that cross and slowly turn
            v = max(g_vapor(sv, t, 0.13 + 0.05 * sin(t * 0.05)), g_vapor(sv + 7.3, t * 0.8, 0.55 + 0.06 * sin(t * 0.07)) * 0.85);
        } else {
            v = g_vapor(sv, t, C.y);
        }
        col = mix(col, gVapor, v * A.w);
    }
    return col;
}

// Dark crust plates drifting on molten rock; now and then one melts through.
vec3 g_lava(vec2 p, float t) {
    float w = g_noise(p * 2.0 + vec2(0.0, t * 0.15), 24.0);
    float n = g_fit(24.0, gOpt.y, 1.0);
    vec3 c = g_cells(p * n / GALAXY_PERIOD + (w - 0.5) * 0.9 + vec2(0.0, -t * 0.08), n, t * 0.22);
    float grain = g_noise(p * 9.0, 108.0);
    float melt = smoothstep(0.55, 1.0, sin(t * 0.45 + c.z * 60.0)) * (1.0 - c.x);
    float heat = exp(-c.y * (7.0 - 3.0 * w) / max(gOpt.x, 0.08)) + melt * 0.75;
    vec3 col = mix(gDeep, gLo, 0.15 + 0.55 * grain * smoothstep(0.0, 0.6, c.y));
    col = mix(col, gHi, smoothstep(0.12, 0.55, heat));
    col = mix(col, gGlow, smoothstep(0.45, 0.85, heat));
    col = mix(col, gLine, smoothstep(0.85, 1.25, heat + (w - 0.5) * 0.3) * 0.8);
    return g_lit(col, gGlow, g_risers(p, 5.0, t, 0.09, 0.5 * gOpt.z) * 1.2);
}

// Sunlit water: a bright net of light, soft beams from above and rising bubbles.
vec3 g_water(vec2 p, float uvy, float t) {
    float w = g_noise(p * 1.5 + vec2(t * 0.12, t * 0.1), 18.0);
    vec2 q = p * 2.5 + vec2(w * 1.6, w);
    float a = g_cells(q, 30.0, t * 0.9).x;
    float b = g_cells(q * 1.6 + vec2(3.0, 7.0), 48.0, t * 0.7 + 2.0).x;
    float net = a * a * a * 1.2 + b * b * b * 0.6;
    vec3 col = mix(gVoid, gLo, 0.35 + 0.65 * w);
    col = mix(col, gHi, clamp(0.45 + uvy * 0.35 + (w - 0.5) * 0.5, 0.0, 1.0) * 0.85);
    float beam = g_noise(vec2((p.x + p.y * 0.5) * 3.0, t * 0.15), 36.0);
    col = g_lit(col, gGlow, smoothstep(0.55, 0.95, beam) * 0.22 * gOpt.y + net * 0.40 * gOpt.x);
    col = g_lit(col, gLine, smoothstep(0.65, 1.25, net) * 0.75 * gOpt.x);
    vec2 bq = vec2(p.x * 3.0, p.y * 3.0);
    float lane = g_hash(vec2(g_wrap(floor(bq.x), 36.0), 4.0));
    bq.y -= t * (0.4 + 0.5 * lane) - lane * 9.0;
    vec2 cell = floor(bq);
    float h = g_hash(vec2(g_wrap(cell.x, 36.0), cell.y));
    if (h > 1.0 - 0.38 * gOpt.z) {
        float r = 0.07 + 0.13 * fract(h * 53.0);
        vec2 v = fract(bq) - 0.5 - vec2(0.22 * sin(t * 1.4 + h * 50.0), 0.0);
        float d = length(v);
        col = g_lit(col, gLine, smoothstep(0.045, 0.0, abs(d - r)) * 0.55 + smoothstep(0.05, 0.0, length(v + vec2(r, -r) * 0.45)) * 0.8);
    }
    return col;
}

// Storm clouds lit from inside by forked bolts.
vec3 g_lightning(vec2 p, float t) {
    float cloud = g_fbm(p * 1.5 + vec2(t * 0.08, 0.0), 0.0 + 18.0, 3);
    vec3 col = mix(gDeep, mix(gLo, gHi, 0.25), smoothstep(0.22, 0.65, cloud));
    float near = 0.0, core = 0.0;
    float wide = 0.25 + 0.75 * gOpt.y * gOpt.y;
    float c0 = floor(p.x / 0.75);
    for (int i = -1; i <= 1; i++) {
        float c = c0 + float(i);
        float k = g_wrap(c, 16.0);
        float clock = t * 1.6 + g_hash(vec2(k, 2.0)) * 5.0;
        float beat = floor(clock);
        float age = fract(clock);
        float power = step(1.0 - 0.65 * gOpt.x, g_hash(vec2(k, beat + 9.0))) * exp(-age * 3.2) * (0.7 + 0.3 * step(0.5, fract(age * 9.0))) + 0.10 * min(gOpt.x, 1.0);
        float y = p.y * 2.4 + k * 7.0;
        float x = (c + 0.5) * 0.75 + (g_noise(vec2(y, beat), 0.0) - 0.5) * 0.8 + (g_noise(vec2(y * 3.7, beat + 5.0), 0.0) - 0.5) * 0.24 + (g_noise(vec2(y * 11.0, beat), 0.0) - 0.5) * 0.09;
        float d = abs(p.x - x);
        // A thinner branch leaves the bolt somewhere on its way down.
        float fork = fract(p.y * 0.6 + k * 0.31 + beat * 0.17);
        float side = g_hash(vec2(k + 0.5, beat)) > 0.5 ? 1.0 : -1.0;
        float d2 = abs(p.x - x - side * (1.0 - fork) * 0.42 - (g_noise(vec2(y * 7.0, beat + 2.0), 0.0) - 0.5) * 0.14);
        near += (exp(-d * 9.0) + exp(-d2 * 14.0) * 0.5 * fork) * power;
        core += (smoothstep(0.020 * wide, 0.004 * wide, d) + smoothstep(0.012 * wide, 0.002 * wide, d2) * 0.7 * fork) * min(power * 1.6, 1.0);
    }
    col = g_lit(col, gGlow, near * (0.30 + 1.1 * cloud * cloud) * gOpt.z);
    return g_lit(col, gLine, core * 1.2);
}

// Tall folded curtains of light over a starry night.
vec3 g_aurora(vec2 p, float uvy, float t) {
    vec3 col = mix(gVoid, gLo * 0.55, clamp(0.45 - uvy * 0.4, 0.0, 1.0));
    vec2 st = g_stars(p, 12.0, t, 0.060, 0.10 * gOpt.z, 0.7, 9.0, 0.0);
    col = g_lit(col, gLine, st.x * 0.7);
    for (int i = 0; i < 3; i++) {
        float fi = float(i);
        float fold = g_noise(vec2(p.x * 1.5 + fi * 5.0 + t * 0.10, t * 0.12 + fi * 3.0), 18.0);
        float y0 = sin(p.x * 1.0471976 + t * 0.25 + fi * 2.4) * 0.22 * gOpt.y + fold * 0.55 * gOpt.y;
        float h = mod(p.y - y0 - fi * 0.62, 1.86);
        float rays = g_noise(vec2(p.x * 8.0 + fold * 9.0, t * 0.5 + fi * 7.0), 96.0);
        rays = 0.30 + 0.95 * rays * rays;
        float a = smoothstep(0.0, 0.05, h) * exp(-h * (3.4 - 1.8 * rays) / max(gOpt.x, 0.1));
        vec3 c = mix(mix(gAcc, gHi, smoothstep(0.35, 1.1, h)), gGlow, exp(-h * 7.0));
        col = g_lit(col, c, a * rays * 1.5);
        col = g_lit(col, gLine, smoothstep(0.04, 0.0, abs(h - 0.045)) * rays * 0.28);
    }
    return col;
}

// Drawn flames: clean bands of colour with a bright rim, and sparks flying up.
vec3 g_fire(vec2 p, float uvy, float t) {
    // Three layers that rise at their own speeds and pull each other sideways, so no layer's grid shows.
    float n0 = g_fit(36.0, gOpt.y, 1.0);
    float k = n0 / GALAXY_PERIOD;
    float w = g_noise(vec2(p.x * 2.0 + 0.4 * sin(p.y * 3.0 - t * 1.1), p.y * 1.7 - t * 0.9), 24.0) - 0.5;
    vec2 q = vec2(p.x * k + w * 2.2 + 0.25 * sin(p.y * 4.0 - t * 2.0), p.y * 1.3 - t * 1.5 + w * 0.8);
    float a = g_noise(q, n0);
    float b = g_noise(q * 2.0 + vec2(a * 1.6 + 4.0, -t * 0.9), n0 * 2.0);
    float c = g_noise(q * 4.0 + vec2(b * 1.8, -t * 1.6 + 7.0), n0 * 4.0);
    float n = a * 0.54 + b * 0.31 + c * 0.15;
    float heat = n * 1.45 - (uvy + 0.9) * 0.34 / max(gOpt.x, 0.15) - 0.03 + (gOpt.x - 1.0) * 0.16;
    vec3 col = mix(gDeep, gLo * 0.8, smoothstep(0.05, 0.30, heat));
    col = mix(col, gLo, smoothstep(0.300, 0.325, heat) * 0.8);
    col = mix(col, gHi, smoothstep(0.420, 0.445, heat));
    col = mix(col, gGlow, smoothstep(0.560, 0.590, heat));
    col = mix(col, gAcc, smoothstep(0.700, 0.735, heat) * 0.8);
    col = mix(col, gLine, smoothstep(0.830, 0.880, heat));
    col = g_lit(col, gGlow, exp(-abs(heat - 0.43) * 60.0) * 0.5);
    return g_lit(col, gLine, g_risers(p, 6.0, t * 1.5, 0.085, 0.40 * gOpt.z) * 1.3);
}

// Holographic card foil: small triangles that each catch the light at another moment.
vec3 g_holo(vec2 p, float t) {
    float n = g_fit(60.0, gOpt.y, 1.0);     // columns per turn
    vec2 q = p * n / GALAXY_PERIOD;
    q.x += g_wrap(floor(q.y), 2.0) * 0.5;
    vec2 cell = floor(q), f = fract(q);
    float up = step(abs(f.x - 0.5) * 2.0, 1.0 - f.y);
    float side = f.x > 0.5 ? 1.0 : 0.0;
    float id = g_hash(vec2(g_wrap(cell.x + (1.0 - up) * side, n), cell.y) + vec2(up * 0.37, 0.0));
    float wave = (p.x * 0.5 + p.y * 0.75 + g_noise(p * 1.5 + vec2(0.0, t * 0.15), 18.0) * 0.6 + t * 0.10 + id * 0.16) * 6.2831853;
    vec3 col = mix(gLo, gHi, 0.5 + 0.5 * sin(wave));
    col = mix(col, gAcc, 0.5 + 0.5 * sin(wave * 2.0 + 2.1));
    col += 0.24 * gOpt.x * cos(wave * 2.0 + vec3(0.0, 2.1, 4.2)) * (1.0 - gInk * 0.6);
    col *= 0.80 + 0.35 * id;
    float sweep = max(sin(wave * 0.5 + 0.8 + id * 0.5), 0.0);
    sweep *= sweep; sweep *= sweep; sweep *= sweep; sweep *= sweep;
    col = g_lit(col, gLine, sweep * 0.55 * gOpt.z);
    float spark = max(sin(t * (0.8 + id) + id * 90.0), 0.0);
    spark *= spark; spark *= spark; spark *= spark; spark *= spark;
    return max(g_lit(col, gLine, spark * 0.55 * gOpt.z), 0.0);
}

// One sheet of falling symbols. x = symbol, y = how bright its trail is, z = the leading symbol.
vec3 g_rain(vec2 p, vec2 size, float columns, float t, float seed) {
    vec2 cell = floor(p / size);
    vec2 f = p / size - cell;
    float k = g_wrap(cell.x, columns) + seed;
    float h = g_hash(vec2(k, 7.0));
    float v = fract(cell.y * size.y / 2.4 + t * (0.10 + 0.20 * h) + h * 13.0);
    float glyph = 0.0;
    vec2 g = (f - vec2(0.14, 0.10)) / vec2(0.72, 0.80);
    if (g.x > 0.0 && g.x < 1.0 && g.y > 0.0 && g.y < 1.0) {
        // Mirrored 5 x 6 dots look like letters, random ones look like static.
        vec2 bit = floor(g * vec2(5.0, 6.0));
        bit.x = abs(bit.x - 2.0) + (g_hash(vec2(k, cell.y)) > 0.6 ? step(2.5, bit.x) * 3.0 : 0.0);
        float change = floor(t * (0.35 + h * 0.5) + g_hash(vec2(k, cell.y + 0.5)) * 5.0);
        glyph = step(0.46, g_hash(bit * 1.7 + vec2(k * 3.0 + change * 11.0, cell.y * 7.0)));
    }
    float tail = max(1.0 - v / max(gOpt.x, 0.1), 0.0);
    if (gOpt.x > 1.0) tail = max(tail, (1.0 - v) * gOpt.x * 0.5);
    tail = min(tail, 1.0);
    return vec3(glyph, tail * tail * tail, smoothstep(size.y / 2.4 * 1.01, 0.0, v));
}

// Falling code: a sharp sheet in front of a small, dim one.
vec3 g_matrix(vec2 p, float t) {
    float n = g_fit(120.0, gOpt.y, 1.0);
    vec3 back = g_rain(p * vec2(1.0, 1.0) + vec2(0.0, 5.0), vec2(1.0, 1.25) * GALAXY_PERIOD / (n * 2.0), n * 2.0, t * 0.7, 300.0);
    vec3 front = g_rain(p, vec2(1.0, 1.25) * GALAXY_PERIOD / n, n, t, 0.0);
    vec3 col = mix(gDeep, gLo, front.y * 0.30);
    col = g_lit(col, gHi, back.x * back.y * 0.35 * gOpt.z);
    col = mix(col, mix(gHi, gGlow, front.y), front.x * min(front.y * 1.5 + 0.06, 1.0));
    return mix(col, gLine, front.x * step(0.01, front.z) * 0.9);
}

// Cut gemstones: flat faces that brighten as the light turns, with glints on the edges.
vec3 g_crystal(vec2 p, float t) {
    float n = g_fit(30.0, gOpt.y, 1.0);
    vec2 q = p * n / GALAXY_PERIOD;
    vec3 c = g_cells(q, n, t * 0.12);
    vec3 s = g_cells(q * 2.0 + vec2(0.0, 11.0), n * 2.0, c.z * 20.0);
    float a = c.z * 62.0, b = s.z * 40.0;
    float face = 0.5 + 0.5 * dot(vec2(cos(a), sin(a)), vec2(cos(t * 0.6), sin(t * 0.6)));
    float cut = 0.5 + 0.5 * sin(b + t * 0.8);
    vec3 col = mix(gVoid, gLo, 0.35 + 0.65 * cut);
    col = mix(col, gHi, face * 0.85);
    col = mix(col, gAcc, smoothstep(0.72, 1.0, face) * cut * 0.8);
    col *= 0.75 + 0.45 * smoothstep(0.0, 0.7, c.x);
    col = g_lit(col, gGlow, (smoothstep(0.05, 0.0, s.y) * 0.20 + smoothstep(0.22, 0.0, c.y) * 0.16) * gOpt.x);
    col = mix(col, gLine, smoothstep(0.045, 0.010, c.y) * min((0.45 + 0.55 * face) * gOpt.x, 1.0));
    float flash = max(sin(t * 1.1 + b), 0.0);
    flash *= flash; flash *= flash; flash *= flash; flash *= flash;
    return g_lit(col, gLine, flash * 0.35 * gOpt.z);
}

// Heavy ink-like smoke curling over itself.
vec3 g_smoke(vec2 p, float t) {
    vec2 q = p * 1.5;
    vec2 a = vec2(g_noise(q * 1.0 + vec2(0.0, -t * 0.22), 18.0), g_noise(q + vec2(4.0, 1.3 + t * 0.10), 18.0));
    vec2 b = vec2(g_noise(q * 2.0 + a * 4.0 * gOpt.y + vec2(0.0, -t * 0.3), 36.0), g_noise(q * 2.0 + a * 4.0 * gOpt.y + vec2(9.0, 5.0), 36.0));
    float n = g_fbm(q * 2.0 + b * 2.4 * gOpt.y + vec2(0.0, -t * 0.25), 36.0, 3) * 1.14;
    float curl = 1.0 - abs(2.0 * b.x - 1.0);
    n += (gOpt.x - 1.0) * 0.22;
    vec3 col = mix(gDeep, mix(gLo, gHi, 0.25), smoothstep(0.18, 0.50, n));
    col = mix(col, gHi, smoothstep(0.35, 0.70, n) * (0.45 + 0.55 * a.x));
    col = mix(col, gAcc, smoothstep(0.42, 0.78, n * (0.6 + 0.7 * a.y)) * 0.85);
    curl *= curl; curl *= curl; curl *= curl;
    return g_lit(col, gVapor, curl * smoothstep(0.35, 0.7, n) * 0.42 * gOpt.z);
}

// Black holes bending the stars around them, each with a hot spinning disc.
vec3 g_blackhole(vec2 p, float t) {
    vec2 cs = vec2(1.5, 1.3);
    float row = floor(p.y / cs.y);
    vec2 o = vec2(p.x + g_wrap(row, 2.0) * 0.75, p.y);
    vec2 cell = vec2(floor(o.x / cs.x), row);
    float h = g_hash(vec2(g_wrap(cell.x, 8.0), cell.y));
    vec2 v = o - (cell + 0.5) * cs;
    float r = length(v);
    float size = (0.13 + 0.05 * h) * (0.35 + 0.65 * gOpt.x);
    vec2 bent = p - v / max(r, 0.02) * size * size * 1.6 / max(r, size * 0.8) * smoothstep(0.62, 0.30, r);
    float n = g_noise(bent * 2.0 + vec2(t * 0.05, 0.0), 24.0);
    vec3 col = mix(gDeep, gLo, n * 0.65);
    col = mix(col, gHi, smoothstep(0.55, 1.0, n) * 0.4);
    vec2 st = g_stars(bent, 10.0, t, 0.060, 0.16 * gOpt.z, 0.6, 9.0, 0.0);
    col = g_lit(col, g_star_colour(st), st.x);
    // The disc: a tilted ring of streaks, faster close in; its near half passes in front of the hole.
    vec2 d = g_rot(0.5 + h * 1.6) * v;
    vec2 tilt = vec2(d.x, d.y * 3.1);
    float dr = length(tilt) / size;
    float ang = atan(tilt.y, tilt.x);
    float turn = ang * 0.95492966 + t * 1.6 / (0.5 + dr) - dr * 1.2;      // six streaks around
    float streak = 0.45 + 0.55 * g_noise(vec2(mod(turn, 6.0), dr * 4.0), 6.0) + 0.35 * sin(dr * 14.0) * 0.4;
    float disc = smoothstep(1.15, 1.45, dr) * exp(-(dr - 1.3) * 0.95) * smoothstep(5.0, 3.5, dr) * smoothstep(0.65, 0.48, r);
    float side = 0.90 + 0.22 * tilt.x / (size * max(dr, 0.6));                // the side turning towards you is brighter
    float hole = smoothstep(size * 0.92, size * 0.86, r);
    col *= 1.0 - hole;
    float x = (r - size) / size;
    col = g_lit(col, gLine, exp(-abs(x) * 22.0) * 0.95 + exp(-abs(x) * 5.0) * 0.18);
    col = g_lit(col, gGlow, exp(-max(x, 0.0) * 2.4) * 0.35 * (1.0 - hole));
    float seen = 1.0 - hole * step(0.0, d.y);
    return g_lit(col, mix(gGlow, gLine, clamp(1.9 - dr, 0.0, 1.0) * 0.8), disc * streak * side * seen * 1.7 * gOpt.y);
}

// Glowing lines gliding over a soft gradient, like a height map that keeps changing.
vec3 g_waves(vec2 p, float t) {
    const float K = 0.52359878;             // one wave per turn
    float f = sin(p.x * K * 4.0 + p.y * 1.7 + t * 0.35)
            + sin(p.x * K * 3.0 - p.y * 2.6 - t * 0.28 + 1.3)
            + 0.7 * sin(p.x * K * 7.0 + 1.6 * sin(p.y * 2.1 + t * 0.4) + t * 0.2);
    f = f * 0.185 + 0.5;
    vec3 col = mix(gVoid, gLo, smoothstep(0.0, 0.5, f));
    col = mix(col, gHi, smoothstep(0.45, 1.0, f) * 0.75);
    float x = f * 9.0 * max(gOpt.y, 0.15) - t * 0.25;
    float d = abs(fract(x) - 0.5) * 2.0;    // 1 on a line, 0 between two
    float id = g_wrap(floor(x + 0.5), 3.0);
    vec3 c = id < 0.5 ? gGlow : id < 1.5 ? gAcc : gHi;
    float g = d * d; g *= g;
    float run = 0.55 + 0.45 * sin(p.x * K * 6.0 + p.y * 2.0 - t * 2.0 + id * 2.1);   // light running along
    col = g_lit(col, c, g * 0.55 * run * gOpt.z);
    return g_lit(col, gLine, smoothstep(1.0 - 0.14 * gOpt.x, 1.0 - 0.03 * gOpt.x, d + 0.0001) * step(0.01, gOpt.x) * (0.35 + 0.65 * run));
}

// uv: the place on the screen, y -1..1 and x scaled to match.
vec3 galaxy_color_at(vec2 uv, vec4 A, vec4 B, vec4 C, vec4 D) {
    // A wave runs out from the wrist after a swing or an item switch, bending the picture as it passes.
    // While a new design comes in, everything the wave hasn't reached yet still shows the old one.
    float age = (fract(galaxy_wave) - 0.25) * 2.0;
    float ring = 0.0;
    if (age < 0.995) {
        vec2 v = uv - vec2(GALAXY_ASPECT * 0.62, -1.05);
        float r = length(v);
        float front = pow(max(age, 0.0), 0.85) * 3.0;
        if (r > front) {
            A.x = floor(A.x / 512.0);
            gOpt = gOptBefore;
        }
        float x = (r - front) * 5.5;
        ring = exp(-x * x) * floor(galaxy_wave) / 64.0 * (1.0 - age);
        uv += v / max(r, 0.01) * ring * 0.13 * sin(x * 1.6 + 0.6);
    }
    int st = galaxy_style(A);
    galaxy_load_palette(st);
    float t = A.z;
    // Follow look: turning right scrolls to the part on your right, looking up shows the part above.
    vec2 look = C.w > 0.5 ? vec2(B.y * GALAXY_PERIOD, (0.5 - B.z) * 6.0) : vec2(0.0);
    vec2 sv = uv * 1.5 / D.y;         // pattern size: smaller shows more of the design on the hand
    vec2 p = sv + look;               // look is added after, so the sideways repeat stays 12 units
    int design = galaxy_design(A);
    vec3 col;
    if (design == 0) col = g_galaxy(p, sv, t, A, B, C, D);
    else if (design == 1) col = g_lava(p, t);
    else if (design == 2) col = g_water(p, uv.y, t);
    else if (design == 3) col = g_lightning(p, t);
    else if (design == 4) col = g_aurora(p, uv.y, t);
    else if (design == 5) col = g_fire(p, uv.y, t);
    else if (design == 6) col = g_holo(p, t);
    else if (design == 7) col = g_matrix(p, t);
    else if (design == 8) col = g_crystal(p, t);
    else if (design == 9) col = g_smoke(p, t);
    else if (design == 10) col = g_blackhole(p, t);
    else col = g_waves(p, t);
    col = g_lit(col, mix(gGlow, gLine, ring * 0.5), ring * 0.75);
    if (st == 7) col = g_hue_rotate(col, t * 0.6 + uv.x * 0.8 + B.y * 6.2831853);   // rainbow
    return col * A.y;
}

// clip: interpolated clip-space position of the fragment.
vec3 galaxy_color(vec4 clip, vec4 A, vec4 B, vec4 C, vec4 D) {
    return galaxy_color_at(clip.xy / clip.w * vec2(GALAXY_ASPECT, 1.0), A, B, C, D);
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
bool galaxy_is_side_strip(sampler2D tex, vec2 uv, vec2 q) {
    vec2 size = vec2(textureSize(tex, 0));
    vec2 ux = dFdx(uv) * size, uy = dFdy(uv) * size;
    vec2 qx = dFdx(q), qy = dFdy(q);
    float det = qx.x * qy.y - qx.y * qy.x;
    if (abs(det) < 1e-12) return true;
    // How many texture pixels the face spans along each of its two sides.
    float a = length(ux * qy.y - uy * qx.y) / abs(det);
    float b = length(uy * qx.x - ux * qy.x) / abs(det);
    return min(a, b) < 1.5;
}

// Pixels to the nearest transparent texel (outline of a flat item sprite).
// Works in the texture's own pixels, so it fits every pack from 16x up. When those get smaller than the line on
// screen, it looks as many of them away as the line needs.
float galaxy_alpha_edge_px(sampler2D tex, vec2 uv) {
    ivec2 last = textureSize(tex, 0) - 1;
    vec2 tc = uv * vec2(last + 1);
    vec2 w = max(fwidth(tc), vec2(1e-5));
    vec2 stride = max(ceil(w * gLineWidth), vec2(1.0));
    vec2 cell = floor(tc);
    vec2 f = tc - cell;
    float best = 1e4;
    for (int x = -1; x <= 1; x++) {
        for (int y = -1; y <= 1; y++) {
            if (x == 0 && y == 0) continue;
            vec2 o = vec2(x, y) * stride;
            if (texelFetch(tex, clamp(ivec2(cell + o), ivec2(0), last), 0).a > 0.1) continue;
            vec2 d = max(max(o - f, f - o - 1.0), vec2(0.0));
            best = min(best, length(d / w));
        }
    }
    return best;
}

// original: what the game would have drawn. edgePx: distance to the outline. shade: 0..1.
// edge.x: glow brightness 0..3. edge.y: 1 on your own first-person hand, where the glow pass draws the outline.
vec3 galaxy_apply(vec3 original, vec4 clip, float shade, float edgePx, vec2 edge, vec4 A, vec4 B, vec4 C, vec4 D) {
    int st = galaxy_style(A);
    vec3 col = galaxy_color(clip, A, B, C, D);
    col *= mix(0.55, 1.10, shade);
    if (C.z > 0.5 || edge.x > 0.0) {
        vec3 glowCol = gGlow;
        vec3 lineCol = gLine;
        if (st == 7) {
            glowCol = g_hue_rotate(vec3(0.95, 0.42, 0.90), A.z * 0.6 + B.y * 6.2831853);
            lineCol = mix(vec3(1.0), glowCol, 0.3);
        }
        // Light that fades inwards from every edge. On your own hand it is faint: the real glow is around the hand.
        float soft = exp(-edgePx / 5.0) * edge.x * (edge.y > 0.5 ? 0.22 : 0.55);
        col = g_lit(col, glowCol, soft);
        if (edge.y < 0.5 && C.z > 0.5) {
            float line = 1.0 - smoothstep(gLineWidth, gLineWidth + 1.0, edgePx);
            // Outline brightness D.w (0..2): below 1 fades the line out, above 1 pushes it to full white (black on Void).
            lineCol = mix(lineCol, vec3(1.0 - gInk), clamp(D.w - 1.0, 0.0, 1.0));
            col = mix(col, lineCol, line * min(D.w, 1.0));
        }
    }
    return mix(original, col, B.x);
}
