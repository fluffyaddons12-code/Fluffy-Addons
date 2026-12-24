#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D InSampler;
uniform sampler2D BloomSampler;

layout(std140) uniform FxConfig {
    vec4 Info;     // filters in this pass, time, width, height
    vec4 Data[32]; // two per filter: (number, strength, p0, p1) (p2, p3, -, -)
};

layout(location = 0) in vec2 texCoord;

layout(location = 0) out vec4 fragColor;

const int COLOR = 0, TONE = 1, TEMPERATURE = 2, FILMIC = 3, SPLIT = 4, TINT = 5, MONO = 6, COLORBLIND = 7,
    VIGNETTE = 8, GRAIN = 9, SCANLINES = 10, POSTERIZE = 11, LETTERBOX = 12, SHARPEN = 13, BLOOM = 14,
    SMOOTH = 15, ABERRATION = 16, TILTSHIFT = 17, PIXELATE = 18;

const vec3 LUMA = vec3(0.299, 0.587, 0.114);

float luma(vec3 c) {
    return dot(c, LUMA);
}

vec3 src(vec2 uv) {
    return texture(InSampler, uv).rgb;
}

vec3 hue(float degrees) {
    return clamp(abs(mod(degrees / 60.0 + vec3(0.0, 4.0, 2.0), 6.0) - 3.0) - 1.0, 0.0, 1.0);
}

float noise(vec2 p) {
    return fract(52.9829189 * fract(dot(p, vec2(0.06711056, 0.00583715))));
}

// The filters that read around their pixel. Only ever the first of a pass.
vec3 around(int type, vec3 here, vec4 a, vec4 b) {
    vec2 px = 1.0 / Info.zw;
    if (type == SHARPEN) {
        vec2 o = px * a.w;
        vec3 n = src(texCoord + vec2(0.0, -o.y));
        vec3 s = src(texCoord + vec2(0.0, o.y));
        vec3 w = src(texCoord + vec2(-o.x, 0.0));
        vec3 e = src(texCoord + vec2(o.x, 0.0));
        vec3 sharp = here + (4.0 * here - n - s - w - e) * (a.z / 100.0) * 0.6;
        // Kept near the neighbours' range, so edges don't ring.
        vec3 lo = min(here, min(min(n, s), min(w, e)));
        vec3 hi = max(here, max(max(n, s), max(w, e)));
        return clamp(sharp, lo - 0.08, hi + 0.08);
    }
    if (type == BLOOM) {
        vec3 glow = texture(BloomSampler, texCoord).rgb * (a.z / 100.0) * 2.2;
        return 1.0 - (1.0 - here) * (1.0 - clamp(glow, 0.0, 1.0));
    }
    if (type == SMOOTH) {
        vec3 n = src(texCoord + vec2(0.0, -px.y));
        vec3 s = src(texCoord + vec2(0.0, px.y));
        vec3 w = src(texCoord + vec2(-px.x, 0.0));
        vec3 e = src(texCoord + vec2(px.x, 0.0));
        float m = luma(here), ln = luma(n), ls = luma(s), lw = luma(w), le = luma(e);
        float contrast = max(m, max(max(ln, ls), max(lw, le))) - min(m, min(min(ln, ls), min(lw, le)));
        if (contrast < 0.06) {
            return here;
        }
        // Blend along the edge: across the direction in which the brightness changes most.
        vec2 along = abs(ln - ls) > abs(lw - le) ? vec2(px.x, 0.0) : vec2(0.0, px.y);
        vec3 blend = (src(texCoord + along * 0.75) + src(texCoord - along * 0.75) + (n + s + w + e) * 0.25) / 3.0;
        return mix(here, blend, a.z / 100.0);
    }
    if (type == ABERRATION) {
        vec2 off = (texCoord - 0.5) * dot(texCoord - 0.5, texCoord - 0.5) * (a.z / 100.0) * 0.07;
        return vec3(src(texCoord - off).r, here.g, src(texCoord + off).b);
    }
    if (type == TILTSHIFT) {
        float d = abs((1.0 - texCoord.y) - a.z / 100.0);
        float amount = smoothstep(a.w / 200.0, a.w / 200.0 + 0.25, d);
        float radius = amount * (b.x / 100.0) * Info.w * 0.018;
        if (radius < 0.5) {
            return here;
        }
        vec3 sum = here;
        float shift = noise(gl_FragCoord.xy) * 6.2831853;
        for (int i = 1; i <= 16; i++) {
            float an = float(i) * 2.39996323 + shift * 0.15;
            sum += src(texCoord + vec2(cos(an), sin(an)) * sqrt(float(i) / 16.0) * radius * px);
        }
        return sum / 17.0;
    }
    if (type == PIXELATE) {
        vec2 size = px * max(1.0, a.z * Info.w / 1080.0);
        return src((floor(texCoord / size) + 0.5) * size);
    }
    return here;
}

// The filters that are only maths on one colour.
vec3 grade(int type, vec3 c, vec4 a, vec4 b) {
    if (type == COLOR) {
        c += a.z / 400.0;
        c = (c - 0.5) * (1.0 + a.w / 200.0) + 0.5;
        c = mix(vec3(luma(c)), c, 1.0 + b.x / 100.0);
        float sat = max(c.r, max(c.g, c.b)) - min(c.r, min(c.g, c.b));
        c = mix(vec3(luma(c)), c, 1.0 + (b.y / 100.0) * (1.0 - clamp(sat, 0.0, 1.0)));
    } else if (type == TONE) {
        c = max(c, 0.0) * exp2(a.z / 100.0);
        float l = clamp(luma(c), 0.0, 1.0);
        c += (a.w / 300.0) * smoothstep(0.4, 1.0, l);
        c += (b.x / 300.0) * (1.0 - smoothstep(0.0, 0.6, l));
        c = pow(max(c, 0.0), vec3(exp2(-b.y / 100.0)));
    } else if (type == TEMPERATURE) {
        float t = a.z / 100.0, g = a.w / 100.0;
        c *= vec3(1.0 + 0.18 * t + 0.05 * g, 1.0 - 0.1 * g, 1.0 - 0.18 * t + 0.05 * g);
    } else if (type == FILMIC) {
        c = clamp(c, 0.0, 1.0);
        c = mix(c, c * c * (3.0 - 2.0 * c), a.z / 100.0);
        c = c * (1.0 - a.w / 500.0) + a.w / 500.0;
    } else if (type == SPLIT) {
        float l = clamp(luma(c), 0.0, 1.0);
        vec3 shade = hue(a.z), light = hue(a.w);
        c += (shade - luma(shade)) * (1.0 - l) * (b.x / 100.0) * 0.25;
        c += (light - luma(light)) * l * (b.x / 100.0) * 0.25;
    } else if (type == TINT) {
        vec3 tint = hue(a.z) * 0.6 + 0.4;
        c = mix(c, c * tint / luma(tint), a.w / 100.0);
    } else if (type == MONO) {
        float l = (luma(c) - 0.5) * (1.0 + a.w / 100.0) + 0.5;
        c = mix(vec3(l), l * vec3(1.2, 1.0, 0.75), a.z / 100.0);
    } else if (type == COLORBLIND) {
        // What the missing cone would have shown is moved into the channels that are still seen.
        vec3 lms = mat3(17.8824, 3.45565, 0.02996, 43.5161, 27.1554, 0.18431, 4.11935, 3.86714, 1.46709) * c;
        vec3 sim = lms;
        if (a.z < 0.5) {
            sim.x = 2.02344 * lms.y - 2.52581 * lms.z;
        } else if (a.z < 1.5) {
            sim.y = 0.494207 * lms.x + 1.24827 * lms.z;
        } else {
            sim.z = -0.395913 * lms.x + 0.801109 * lms.y;
        }
        vec3 seen = mat3(0.080944, -0.0102485, -0.000365, -0.130504, 0.0540193, -0.0041216, 0.116721, -0.113615, 0.693511) * sim;
        vec3 lost = c - seen;
        c += a.z < 1.5 ? vec3(0.0, 0.7 * lost.r + lost.g, 0.7 * lost.r + lost.b)
                       : vec3(lost.r + 0.7 * lost.b, lost.g + 0.7 * lost.b, 0.0);
    } else if (type == VIGNETTE) {
        float d = length(texCoord - 0.5) * 1.41421356;
        float start = 0.15 + a.w / 100.0 * 0.75;
        c *= 1.0 - smoothstep(start - b.x / 200.0, start + b.x / 200.0, d) * (a.z / 100.0);
    } else if (type == GRAIN) {
        vec2 cell = floor(gl_FragCoord.xy / max(1.0, a.w));
        float n = noise(cell + fract(floor(Info.y * 24.0) * 0.61803) * 1000.0) - 0.5;
        c += n * (a.z / 100.0) * 0.3;
    } else if (type == SCANLINES) {
        float line = 0.5 - 0.5 * cos(gl_FragCoord.y * 6.2831853 / a.w);
        c *= 1.0 - line * (a.z / 100.0);
    } else if (type == POSTERIZE) {
        c = floor(clamp(c, 0.0, 1.0) * (a.z - 1.0) + 0.5) / (a.z - 1.0);
    } else if (type == LETTERBOX) {
        if (min(texCoord.y, 1.0 - texCoord.y) < a.z / 100.0) {
            c = vec3(0.0);
        }
    }
    return c;
}

void main() {
    vec3 c = src(texCoord);
    int count = int(Info.x);
    for (int i = 0; i < count; i++) {
        vec4 a = Data[i * 2];
        vec4 b = Data[i * 2 + 1];
        int type = int(a.x);
        vec3 next = type >= SHARPEN ? around(type, c, a, b) : grade(type, c, a, b);
        c = clamp(mix(c, next, a.y), 0.0, 1.0);
    }
    fragColor = vec4(c, 1.0);
}
