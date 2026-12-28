#version 330

// Galaxy Hand – vertex-shader helpers.

// Is this vertex part of your hand, held items or your own player?
// The Galaxy Hand mod tags that geometry by setting the low 4 bits of the
// block-light coordinate to 3 (vanilla always leaves them 0).
// Light tag 3 = hand / held items, 2 = whole body (Galaxy "Whole body"). The body has its own outline toggle.
// Tags 4..15 are other Fluffy users: slot = (tag - 4) / 2, odd = whole body. Their settings live in
// overlay-texture rows 1, 2, 4, 5, 6, 7 (vanilla only samples rows 3 and 10).
// Light tag 1 = your own first-person hand while the glow pass draws its outline.
float galaxy_body_flag = 0.0;
int galaxy_row = 0;
vec2 galaxy_edge = vec2(1.0, 0.0);   // edge glow brightness 0..3, 1 = first-person hand with the glow pass
// The wave crossing the hand: whole part = strength in 1/64, rest = 0.25 just started .. 0.75 gone. The margin keeps
// tiny rounding between the corners of a face from tipping it into the next whole number.
float galaxy_wave = 0.75;
float galaxy_options = 8355711.0;     // the design's own three settings, 8 bits each, 127 = normal

float galaxy_mask(ivec2 uv2, vec3 position) {
    int tag = uv2.x & 15;
    if (tag >= 4) {
        int slot = (tag - 4) / 2;
        galaxy_body_flag = ((tag - 4) & 1) == 1 ? 1.0 : 0.0;
        galaxy_row = slot < 2 ? slot + 1 : slot + 2;
        return 1.0;
    }
    // Your held items may have a look of their own, marked in the lowest bit of the sky light.
    galaxy_row = tag != 2 && (uv2.y & 1) == 1 ? 8 : 0;
    galaxy_body_flag = tag == 2 ? 1.0 : 0.0;
    galaxy_edge.y = tag == 1 ? 1.0 : 0.0;
    return tag > 0 ? 1.0 : 0.0;
}

// Corner of the quad this vertex belongs to (entities and items are drawn as quads).
vec2 galaxy_quad_corner(int vertexId) {
    int c = vertexId % 4;
    return vec2((c == 2 || c == 3) ? 1.0 : 0.0, (c == 1 || c == 2) ? 1.0 : 0.0);
}

// Face brightness from the normal, so each side of the arm/block looks different.
float galaxy_shade(vec3 normal) {
    vec3 n = normalize(normal);
    float a = max(dot(n, normalize(vec3(0.35, 1.0, -0.55))), 0.0);
    float b = max(dot(n, normalize(vec3(-0.6, 0.2, 0.75))), 0.0);
    return clamp(0.35 + 0.55 * a + 0.25 * b, 0.0, 1.0);
}

vec3 galaxy_packed = vec3(0.0);   // own colours, one 24-bit RGB per float

float galaxy_rgb(vec4 c) {
    return floor(c.r * 255.0 + 0.5) * 65536.0 + floor(c.g * 255.0 + 0.5) * 256.0 + floor(c.b * 255.0 + 0.5);
}

void galaxy_default_settings(out vec4 A, out vec4 B, out vec4 C, out vec4 D) {
    A = vec4(1.0 + 512.0, 1.0, GameTime * 1200.0, 0.35);
    B = vec4(1.0, 0.0, 0.5, 1.0);
    C = vec4(0.10, 0.25, 1.0 + 2.0 * 24.0 + 512.0 * 2039.0, 1.0);
    D = vec4(0.6, 1.0, 8.0 + 16.0 * 3967.0, 1.0);
}

// ---- live settings, written by the mod into row 0 of the entity overlay texture (Sampler1) ----
// Each texel holds two 16-bit values (RG and BA). Texel 3's BA is a 0xABCD marker.
float galaxy_u16(float hi, float lo) {
    return (floor(hi * 255.0 + 0.5) * 256.0 + floor(lo * 255.0 + 0.5)) / 65535.0;
}

// A = (style + 32 * design, brightness, seconds at the chosen speed, vaporOpacity), B = (galaxyOpacity, yaw 0..1, pitch 0..1, cosmicEffects)
// C = (starDensity, vaporAngle 0..1, packed: outline + 2 * line width in 1/16 + 512 * high half of the old look's options, followLook)
// D = (twinkleAmount (0 = off), patternSize, packed: starDrift + 16 * low half of those, outlineBrightness 0..2)
// galaxy_unpack in galaxyhand_fragment.glsl takes them apart again.
void galaxy_read_settings(sampler2D overlay, out vec4 A, out vec4 B, out vec4 C, out vec4 D) {
    vec4 t0 = texelFetch(overlay, ivec2(0, galaxy_row), 0);
    vec4 t1 = texelFetch(overlay, ivec2(1, galaxy_row), 0);
    vec4 t2 = texelFetch(overlay, ivec2(2, galaxy_row), 0);
    vec4 t3 = texelFetch(overlay, ivec2(3, galaxy_row), 0);
    vec4 t4 = texelFetch(overlay, ivec2(4, galaxy_row), 0);
    vec4 t5 = texelFetch(overlay, ivec2(5, galaxy_row), 0);
    vec4 t6 = texelFetch(overlay, ivec2(6, galaxy_row), 0);
    vec4 t7 = texelFetch(overlay, ivec2(7, galaxy_row), 0);
    vec4 t8 = texelFetch(overlay, ivec2(8, galaxy_row), 0);
    vec4 t12 = texelFetch(overlay, ivec2(12, galaxy_row), 0);
    bool valid = abs(galaxy_u16(t3.b, t3.a) * 65535.0 - 43981.0) < 0.5;   // 0xABCD
    if (!valid) {
        galaxy_default_settings(A, B, C, D);
        return;
    }
    galaxy_packed = vec3(galaxy_rgb(texelFetch(overlay, ivec2(9, galaxy_row), 0)),
                         galaxy_rgb(texelFetch(overlay, ivec2(10, galaxy_row), 0)),
                         galaxy_rgb(texelFetch(overlay, ivec2(11, galaxy_row), 0)));
    vec4 t13 = texelFetch(overlay, ivec2(13, galaxy_row), 0);
    galaxy_edge.x = galaxy_u16(t13.r, t13.g) * 3.0;
    vec4 t14 = texelFetch(overlay, ivec2(14, galaxy_row), 0);
    galaxy_wave = floor(galaxy_u16(t14.r, t14.g) * 128.0 + 0.5) + galaxy_u16(t13.b, t13.a) * 0.5 + 0.25;
    // The look being replaced rides along above the current one.
    A = vec4(floor(galaxy_u16(t0.r, t0.g) * 511.0 + 0.5) + 512.0 * floor(galaxy_u16(t14.b, t14.a) * 511.0 + 0.5),
             galaxy_u16(t0.b, t0.a) * 3.0,
             (galaxy_u16(t1.r, t1.g) + galaxy_u16(t12.b, t12.a) / 65535.0) * 600.0,   // two halves, or it stutters
             galaxy_u16(t1.b, t1.a));
    B = vec4(galaxy_u16(t2.r, t2.g), galaxy_u16(t2.b, t2.a), galaxy_u16(t3.r, t3.g), galaxy_u16(t8.b, t8.a) > 0.5 ? 1.0 : 0.0);
    galaxy_options = galaxy_rgb(texelFetch(overlay, ivec2(15, galaxy_row), 0));
    // Only your own looks can change with a wave; other players' waves never run.
    float was = galaxy_row == 0 || galaxy_row == 8 ? galaxy_rgb(texelFetch(overlay, ivec2(galaxy_row / 8, 9), 0)) : galaxy_options;
    float more = floor(galaxy_u16(t5.b, t5.a) * 65535.0 + 0.5);     // follow look + 2 * line width in 1/16
    float lined = (galaxy_body_flag > 0.5 ? galaxy_u16(t7.b, t7.a) : galaxy_u16(t5.r, t5.g)) > 0.5 ? 1.0 : 0.0;
    if (galaxy_body_flag > 0.5) galaxy_edge.x *= lined;
    C = vec4(galaxy_u16(t4.r, t4.g) * 0.5, galaxy_u16(t4.b, t4.a),
             lined + 2.0 * floor(more / 2.0) + 512.0 * floor(was / 4096.0),
             mod(more, 2.0));
    D = vec4(galaxy_u16(t6.b, t6.a) > 0.5 ? galaxy_u16(t6.r, t6.g) : 0.0,
             clamp(galaxy_u16(t12.r, t12.g) * 4.0, 0.1, 4.0), floor(galaxy_u16(t7.r, t7.g) * 15.0 + 0.5) + 16.0 * mod(was, 4096.0), galaxy_u16(t8.r, t8.g) * 2.0);
}
