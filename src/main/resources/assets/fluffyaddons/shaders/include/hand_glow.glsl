// Everything in pairs belongs to the left and the right half of the screen: an empty hand and an item can differ.
layout(std140) uniform GlowConfig {
    vec4 Size;       // screen width, height, 1 / width, 1 / height
    vec4 Hands;      // glow on the left half, on the right half, reach of the light in small pixels
    vec4 Glow1s[2];   // rgb, glow brightness
    vec4 Glow2s[2];   // rgb, seconds
    vec4 Lines[2];    // rgb, line brightness 0..1
    vec4 Looks[2];    // dark ink instead of light, reach of this half (1 = the whole reach), line width in screen pixels, glow size
    vec4 Lifes[2];    // sparks 0/1, energy after a swing 0..1.5
};

float hand_side(float x) {
    return x < 0.5 ? Hands.x : Hands.y;
}
