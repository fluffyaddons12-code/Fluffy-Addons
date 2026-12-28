layout(std140) uniform GlowConfig {
    vec4 Size;    // screen width, height, 1 / width, 1 / height
    vec4 Glow1;   // rgb, glow brightness
    vec4 Glow2;   // rgb, seconds
    vec4 Line;    // rgb, line brightness 0..1
    vec4 Hands;   // glow on the left half, on the right half, dark ink instead of light, reach of the light in small pixels
    vec4 Life;    // sparks 0/1, energy after a swing 0..1.5, glow size
};

float hand_side(float x) {
    return x < 0.5 ? Hands.x : Hands.y;
}
