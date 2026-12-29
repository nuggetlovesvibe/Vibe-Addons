#version 330

// Galaxy Hand – colours and designs. Nothing in here knows about the thing it is drawn on: the settings screen uses it too.
// Live settings come from the mod (see galaxyhand_vertex.glsl):
//   A = (style + 32 * look + 2048 * see-through % + 262144 * outline style, brightness, flow phase, vaporOpacity)
//   B = (seconds, yaw 0..1, pitch 0..1, valid)
//   D = (twinkleAmount 0..1, twinkleOn 0/1, starDrift 0..9 (0-7 = N..NW, 8 = random, 9 = still), outlineBrightness 0..2)
//   C = (starDensity 0..0.5, vaporAngle 0..1 (0 = up, clockwise; 1.0 = random/multi), outline 0/1, followLook 0/1)

#define GALAXY_STYLES 17
#define GALAXY_PERIOD 12.0        // galaxy units per full 360-degree turn (pattern repeats seamlessly)

// Palettes: low, high, accent (nebula), void, glow, line, vapor
const vec3 G_LOW[GALAXY_STYLES] = vec3[](
    vec3(0.150, 0.260, 0.920), vec3(0.020, 0.035, 0.150), vec3(0.150, 0.050, 0.360), vec3(0.380, 0.015, 0.030),
    vec3(0.000, 0.080, 0.380), vec3(0.800, 0.800, 0.870), vec3(0.860, 0.320, 0.580), vec3(0.280, 0.200, 0.960),
    vec3(0.012, 0.015, 0.040), vec3(0.360, 0.040, 0.400), vec3(0.000, 0.170, 0.120), vec3(0.170, 0.040, 0.360),
    vec3(0.180, 0.000, 0.025), vec3(0.300, 0.600, 1.000), vec3(0.040, 0.180, 0.060), vec3(0.340, 0.600, 0.920),
    vec3(0.210, 0.120, 0.500));
const vec3 G_HIGH[GALAXY_STYLES] = vec3[](
    vec3(0.740, 0.200, 0.880), vec3(0.210, 0.090, 0.560), vec3(0.030, 0.580, 0.480), vec3(0.980, 0.270, 0.020),
    vec3(0.000, 0.500, 0.820), vec3(0.980, 0.980, 1.000), vec3(1.000, 0.580, 0.750), vec3(0.960, 0.220, 0.740),
    vec3(0.085, 0.100, 0.205), vec3(1.000, 0.340, 0.240), vec3(0.020, 0.640, 0.340), vec3(0.780, 0.450, 0.040),
    vec3(0.680, 0.010, 0.070), vec3(1.000, 0.440, 0.800), vec3(0.400, 0.820, 0.000), vec3(0.700, 0.930, 1.000),
    vec3(0.620, 0.400, 0.950));
const vec3 G_ACCENT[GALAXY_STYLES] = vec3[](
    vec3(1.000, 0.500, 0.820), vec3(0.220, 0.440, 1.000), vec3(0.420, 1.000, 0.520), vec3(1.000, 0.800, 0.180),
    vec3(0.320, 1.000, 0.860), vec3(0.600, 0.600, 0.720), vec3(1.000, 0.900, 0.880), vec3(1.000, 0.640, 0.280),
    vec3(0.340, 0.390, 0.540), vec3(1.000, 0.740, 0.260), vec3(0.640, 1.000, 0.400), vec3(1.000, 0.860, 0.320),
    vec3(1.000, 0.260, 0.100), vec3(1.000, 0.880, 0.960), vec3(0.950, 1.000, 0.080), vec3(0.980, 1.000, 1.000),
    vec3(1.000, 0.700, 0.840));
const vec3 G_VOID[GALAXY_STYLES] = vec3[](
    vec3(0.060, 0.030, 0.300), vec3(0.000, 0.000, 0.022), vec3(0.012, 0.025, 0.110), vec3(0.055, 0.000, 0.020),
    vec3(0.000, 0.018, 0.120), vec3(0.950, 0.950, 0.980), vec3(0.460, 0.120, 0.380), vec3(0.080, 0.040, 0.340),
    vec3(0.000, 0.000, 0.004), vec3(0.100, 0.020, 0.200), vec3(0.000, 0.035, 0.045), vec3(0.045, 0.010, 0.130),
    vec3(0.012, 0.000, 0.008), vec3(0.280, 0.300, 0.860), vec3(0.035, 0.015, 0.085), vec3(0.140, 0.270, 0.580),
    vec3(0.050, 0.030, 0.190));
const vec3 G_GLOW[GALAXY_STYLES] = vec3[](
    vec3(0.980, 0.400, 0.920), vec3(0.340, 0.520, 1.000), vec3(0.300, 1.000, 0.680), vec3(1.000, 0.460, 0.080),
    vec3(0.160, 0.840, 1.000), vec3(0.260, 0.260, 0.340), vec3(1.000, 0.440, 0.700), vec3(1.000, 0.660, 0.860),
    vec3(0.740, 0.820, 1.000), vec3(1.000, 0.480, 0.300), vec3(0.220, 1.000, 0.500), vec3(1.000, 0.780, 0.240),
    vec3(1.000, 0.120, 0.160), vec3(0.500, 0.820, 1.000), vec3(0.580, 1.000, 0.040), vec3(0.580, 0.900, 1.000),
    vec3(0.760, 0.560, 1.000));
const vec3 G_LINE[GALAXY_STYLES] = vec3[](
    vec3(1.000, 0.880, 0.990), vec3(0.740, 0.850, 1.000), vec3(0.820, 1.000, 0.920), vec3(1.000, 0.920, 0.700),
    vec3(0.820, 0.980, 1.000), vec3(0.050, 0.050, 0.060), vec3(1.000, 0.940, 0.960), vec3(1.000, 1.000, 1.000),
    vec3(0.950, 0.970, 1.000), vec3(1.000, 0.900, 0.780), vec3(0.860, 1.000, 0.900), vec3(1.000, 0.950, 0.750),
    vec3(1.000, 0.720, 0.660), vec3(1.000, 0.970, 1.000), vec3(0.920, 1.000, 0.700), vec3(1.000, 1.000, 1.000),
    vec3(0.970, 0.900, 1.000));
const vec3 G_VAPOR[GALAXY_STYLES] = vec3[](
    vec3(1.000, 0.800, 0.980), vec3(0.500, 0.600, 1.000), vec3(0.620, 0.800, 1.000), vec3(1.000, 0.700, 0.400),
    vec3(0.600, 1.000, 0.950), vec3(0.660, 0.660, 0.740), vec3(1.000, 0.880, 0.900), vec3(1.000, 0.920, 1.000),
    vec3(0.480, 0.540, 0.700), vec3(1.000, 0.700, 0.660), vec3(0.600, 1.000, 0.800), vec3(1.000, 0.840, 0.500),
    vec3(0.900, 0.300, 0.300), vec3(1.000, 0.920, 1.000), vec3(0.720, 1.000, 0.420), vec3(0.880, 0.980, 1.000),
    vec3(0.960, 0.780, 1.000));

int galaxy_style(vec4 A) { return clamp(int(A.x + 0.5) % 32, 0, GALAXY_STYLES - 1); }

// The design, by its place in GalaxySettings.LOOKS. 0..4 are galaxies, the rest is everything else.
int galaxy_look(vec4 A) { return int(A.x + 0.5) / 32 % 64; }
float galaxy_see_through(vec4 A) { return float(int(A.x + 0.5) / 2048 % 128) * 0.01; }

// 0 = Thin, 1 = Glow, 2 = Flow (GalaxySettings.OUTLINES).
int galaxy_outline(vec4 A) { return int(A.x + 0.5) / 262144; }

// Which way the clouds flow, times how far they have come. C.y is the direction (1 = random: a slowly wandering diagonal).
vec2 galaxy_flow(vec4 A, vec4 C) {
    if (C.y > 0.99) return vec2(0.8, 0.6) * A.z + vec2(sin(A.z * 0.11), cos(A.z * 0.083)) * 3.0;
    float a = C.y * 6.2831853;
    return vec2(sin(a), cos(a)) * A.z;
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

float g_fbm(vec2 p, float per) {
    float v = 0.0;
    float a = 0.5;
    for (int i = 0; i < 5; i++) {
        v += a * g_noise(p, per);
        p = p * 2.0 + vec2(17.0, 9.2);
        per *= 2.0;
        a *= 0.5;
    }
    return v;
}

// g_fbm without wrapping, for callers that only care about values above `least`: stops as soon as it can't get there.
float g_fbm_over(vec2 p, float least) {
    float v = 0.0;
    float a = 0.5;
    for (int i = 0; i < 5; i++) {
        v += a * g_noise(p, 0.0);
        a *= 0.5;
        if (v + 2.0 * a <= least) return 0.0;   // the octaves left add up to less than this
        p = p * 2.0 + vec2(17.0, 9.2);
    }
    return v;
}

// One layer of stars. drift: 0-7 = all stars travel towards a compass direction (0 = up,
// clockwise) at their own speeds, 8 = random (every star its own direction), 9 = still.
// Moving stars fade in, travel, and fade out, each on its own timing.
float g_stars(vec2 uv, float scale, float t, float size, float density, float per, float tw, float drift) {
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
            best = max(best, (smoothstep(size, 0.0, d) + smoothstep(size * 5.0, 0.0, d) * 0.45) * twinkle * fade);
        }
    }
    return best;
}

// Rainbow: every hue at full strength. a: position in the spectrum. The picture's own colours shift it a little.
vec3 g_rainbow(vec3 c, float a) {
    float hi = max(c.r, max(c.g, c.b)), lo = min(c.r, min(c.g, c.b));
    a += (c.r - c.b) / (hi + 0.001) * 0.9;
    vec3 pure = clamp(0.5 + 0.6 * cos(a - vec3(0.0, 2.0943951, 4.1887902)), 0.0, 1.0);
    return hi * mix(vec3(1.0), pure, (hi - lo) / (hi + 0.001));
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
    vec2 w = vec2(g_fbm(q * vec2(0.7, 1.8) + vec2(-phase * 0.9, 0.0), 0.0),
                  g_fbm(q * vec2(0.7, 1.8) + vec2(-phase * 0.7 + 4.0, 2.3), 0.0));
    float v = g_fbm_over(vec2(q.x * 0.5 - phase * 0.8, q.y * 2.6) + w * 2.2, 0.45);
    if (v <= 0.45) return 0.0;
    float bands = 0.6 + 0.4 * sin(q.y * 9.0 + w.y * 8.0 - phase * 2.0);
    return clamp(smoothstep(0.45, 0.85, v) * bands, 0.0, 1.0);
}

// ---- designs 1..4: more galaxies ----

// Fractal noise scaled to 0..1, with a chosen number of octaves.
float g_fbmN(vec2 p, float per, int oct) {
    float v = 0.0, a = 0.5;
    for (int i = 0; i < oct; i++) {
        v += a * g_noise(p, per);
        p = p * 2.0 + vec2(17.0, 9.2);
        per *= 2.0;
        a *= 0.5;
    }
    return v / (1.0 - 2.0 * a);
}

// Stars with real brightness spread, colour temperature and four-point flares on the brightest ones.
vec3 g_stars2(vec2 uv, float scale, float t, float size, float density, float per, float tw, float drift, float flare, vec3 tint) {
    vec2 p = uv * scale;
    vec2 cb = floor(p);
    int mode = int(drift + 0.5);
    vec3 sum = vec3(0.0);
    for (int j = -1; j <= 1; j++) {
        for (int i = -1; i <= 1; i++) {
            vec2 cell = cb + vec2(i, j);
            vec2 hc = vec2(per > 0.0 ? mod(cell.x, per * scale) : cell.x, cell.y);
            float h = g_hash(hc);
            if (h < 1.0 - density) continue;
            float r = fract(h * 13.7), r2 = fract(h * 71.3), r3 = fract(h * 157.9);
            vec2 pos = cell + 0.5 + vec2(g_hash(hc + 3.1) - 0.5, g_hash(hc + 7.7) - 0.5) * 0.6;
            float fade = 1.0;
            if (mode < 9) {
                float ang = mode == 8 ? r * 6.2831853 + 0.4 * sin(t * (0.05 + r2 * 0.08) + r * 20.0)
                                      : float(mode) / 8.0 * 6.2831853 + (r - 0.5) * 0.35;
                float life = fract(t * (0.10 + 0.20 * r2) / 2.4 + r2 * 7.0 + r);
                pos += vec2(sin(ang), cos(ang)) * (life - 0.5) * 0.9;
                fade = smoothstep(0.0, 0.25, life) * smoothstep(1.0, 0.75, life);
            }
            vec2 d = p - pos;
            float l = length(d);
            if (l > 1.0) continue;
            float mag = 0.25 + 1.5 * r3 * r3 * r3 * r3;
            float s = 0.5 + 0.5 * sin(t * (1.2 + r * 2.5) + r * 40.0);
            mag *= mix(1.0, 0.35 + 1.1 * s, tw);
            float sz = size * (0.6 + 0.7 * r3);
            float b = exp(-l * l / (sz * sz)) * 1.6 + 0.35 * exp(-l / (sz * 2.2));
            if (flare > 0.0 && r3 > 0.72) {
                vec2 a = abs(d) / sz;
                b += flare * (exp(-a.x * 2.6 - a.y * 0.32) + exp(-a.y * 2.6 - a.x * 0.32)) * (r3 - 0.72) * 4.0;
            }
            vec3 temp = mix(vec3(1.0, 0.78, 0.60), vec3(0.68, 0.82, 1.0), r2);
            sum += mix(temp, tint, 0.45) * b * mag * fade * smoothstep(1.0, 0.6, l);
        }
    }
    return sum;
}

vec3 g_ramp(int st, float d) {
    vec3 c = mix(mix(G_VOID[st], G_LOW[st], 0.35), G_LOW[st] * 1.15, smoothstep(0.0, 0.30, d));
    c = mix(c, G_HIGH[st], smoothstep(0.22, 0.55, d));
    // Bright palettes use less of their accent, so the clouds keep contrast instead of turning pastel.
    float lum = dot(G_ACCENT[st], vec3(0.3, 0.6, 0.1));
    return mix(c, G_ACCENT[st], smoothstep(0.50, 0.95, d) * mix(1.0, 0.45, smoothstep(0.3, 0.7, lum)));
}

// 1: lit gas clouds with filaments, dust lanes and hot cores.
vec3 look_nebula(vec2 p, vec2 flow, float ph, int st) {
    float per = GALAXY_PERIOD * 1.5;
    // The gas streams along the flow, while the currents that bend it move at their own pace: it curls instead of sliding.
    vec2 q = (p - flow * 0.100) * 1.5;
    vec2 w = vec2(g_fbmN(q + flow * 0.05 + vec2(ph * 0.020, ph * 0.045), per, 3), g_fbmN(q + vec2(5.0, 1.3) + flow * 0.03 - vec2(ph * 0.040, ph * 0.025), per, 3));
    float f = g_fbmN(q + w * 2.2, per, 5);
    float d = smoothstep(0.25, 0.64, f);
    float r = 1.0 - abs(2.0 * g_fbmN(q * 2.0 + w * 3.0 + vec2(7.0, 3.1), per * 2.0, 4) - 1.0);
    r = smoothstep(0.80, 1.0, r);
    float dust = smoothstep(0.50, 0.70, g_fbmN(q * 2.0 + w * 1.6 + vec2(31.0, 11.7), per * 2.0, 4));
    vec3 c = g_ramp(st, d);
    if (st == 5) return mix(c, G_GLOW[st], r * 0.35 * d + dust * 0.25);
    c += G_GLOW[st] * r * r * (0.10 + 0.75 * d);
    float fine = g_fbmN(q * 5.0 + w * 5.0, per * 5.0, 3);
    c *= mix(1.0, 0.45 + 1.15 * fine, d);
    c = mix(c, G_VOID[st] * 0.75 + c * 0.22, 0.78 * dust);
    c += mix(G_GLOW[st], vec3(1.0), 0.30) * pow(d, 5.0) * mix(0.55, 0.25, smoothstep(0.2, 0.6, dot(G_HIGH[st], vec3(0.33)))) * smoothstep(0.35, 0.75, fine) * (1.0 - 0.6 * dust);
    return c;
}

// The gently curling gas behind looks 2 and 4.
float g_backdrop(vec2 p, float ph) {
    vec2 w = vec2(g_noise(p + vec2(ph * 0.05, ph * 0.07), GALAXY_PERIOD), g_noise(p + vec2(9.0 - ph * 0.06, ph * 0.04), GALAXY_PERIOD));
    return g_fbmN(p * 2.0 + 0.9 * w, GALAXY_PERIOD * 2.0, 4);
}

// 2: whole spiral galaxies floating in deep space.
vec3 look_spiral(vec2 p, vec2 flow, float ph, float t, int st) {
    float bg = g_backdrop(p - flow * 0.105, ph);
    p -= flow * 0.040;   // the galaxies drift slower than the gas behind them and keep turning
    vec3 c = mix(mix(G_VOID[st], G_LOW[st], 0.4), G_HIGH[st], smoothstep(0.30, 0.80, bg) * 0.65);
    if (st != 5) c = c * 0.9 + G_ACCENT[st] * 0.16 * smoothstep(0.50, 0.85, bg);
    const float CELL = 0.50;
    vec2 cb = floor(p / CELL);
    for (int j = -1; j <= 1; j++) for (int i = -1; i <= 1; i++) {
        vec2 cell = cb + vec2(i, j);
        vec2 hc = vec2(mod(cell.x, GALAXY_PERIOD / CELL), cell.y);
        float h = g_hash(hc + 0.7), h2 = g_hash(hc + 4.3), h3 = g_hash(hc + 9.1);
        vec2 q = p - (cell + 0.5 + (vec2(h2, h3) - 0.5) * 0.45) * CELL;
        float R = CELL * (0.58 + 0.36 * h);
        float a0 = h * 6.2831853;
        q = mat2(cos(a0), sin(a0), -sin(a0), cos(a0)) * q;
        q.y /= 0.38 + 0.45 * h2;
        float rr = length(q) / R;
        if (rr > 1.0) continue;
        float dir = h3 > 0.5 ? 1.0 : -1.0;
        float ang = atan(q.y, q.x) * dir;
        float turn = ang * 2.0 + log(rr + 0.04) * 4.6 + ph * 0.45;
        float n = g_fbmN(q * 11.0 + h * 50.0, 0.0, 4);
        float arm = 0.5 + 0.5 * cos(turn + (n - 0.5) * 1.1);
        arm = arm * arm;
        float lane = smoothstep(0.75, 1.0, 0.5 + 0.5 * cos(turn + 1.15 + (n - 0.5)));
        float disk = exp(-rr * 2.6) * smoothstep(1.0, 0.55, rr);
        float core = exp(-rr * rr * 90.0) * 1.1 + exp(-rr * 11.0) * 0.8;
        vec3 armCol = mix(mix(G_ACCENT[st], G_GLOW[st], smoothstep(0.1, 0.6, rr)), vec3(1.0), 0.12);
        if (st == 5) { c = mix(c, vec3(0.12), clamp(disk * arm * (0.4 + n) * 1.3 + core, 0.0, 1.0)); continue; }
        c *= 1.0 - lane * disk * 0.8;
        c += armCol * 1.35 * disk * (arm * (0.25 + 2.2 * n * n) * 2.3 + 0.20);
        c += mix(vec3(1.0, 0.90, 0.74), G_LINE[st], 0.35) * core;
        // Young stars sparkling along the arms.
        float spark = g_hash(floor(q * 95.0) + h * 40.0);
        c += G_LINE[st] * smoothstep(0.965, 1.0, spark) * smoothstep(0.5, 0.0, length(fract(q * 95.0) - 0.5)) * 1.8 * arm * disk * (0.7 + 0.5 * sin(t * 2.0 + spark * 900.0));
    }
    return c;
}

// 3: slow folds of glowing silk.
vec3 look_silk(vec2 p, vec2 flow, float t, int st) {
    vec2 a = (p - flow * 0.060) * 3.1415927 * 1.5;
    for (int i = 1; i < 5; i++) {
        float k = float(i);
        a.x += 0.85 / k * sin(k * a.y + t * 0.42 + k * 1.3);
        a.y += 0.85 / k * cos(k * a.x + t * 0.35 + k * 2.1);
    }
    float v = sin(a.x) + cos(a.y);
    float fold = 0.5 + 0.5 * sin(v * 2.6 + a.y * 0.5);
    float lit = 0.5 + 0.5 * sin(v * 2.6 + a.y * 0.5 + 1.1);
    float edge = pow(1.0 - abs(sin(v * 1.3 + a.y * 0.25)), 9.0);
    vec3 c = g_ramp(st, 0.16 + fold * fold * 0.62);
    if (st == 5) return mix(c * mix(0.82, 1.0, lit), G_GLOW[st], edge * 0.6);
    c = c * mix(0.45, 1.25, lit) + G_ACCENT[st] * 0.22 * lit * lit;
    c += G_GLOW[st] * edge * 0.55 + mix(G_GLOW[st], vec3(1.0), 0.6) * pow(edge, 4.0) * 0.45;
    return c;
}

float g_seg(vec2 p, vec2 a, vec2 b, out float h) {
    vec2 pa = p - a, ba = b - a;
    h = clamp(dot(pa, ba) / dot(ba, ba), 0.0, 1.0);
    return length(pa - ba * h);
}

vec2 g_node(vec2 cell, float per, float t) {
    vec2 hc = vec2(mod(cell.x, per), cell.y);
    float a = g_hash(hc + 2.2), b = g_hash(hc + 8.4);
    return cell + 0.5 + 0.34 * vec2(sin(t * 0.12 * (0.5 + a) + a * 40.0), cos(t * 0.12 * (0.5 + b) + b * 40.0));
}

// 4: star map, bright stars joined by thin light lines.
vec3 look_constellation(vec2 p, vec2 flow, float ph, float t, int st) {
    float bg = g_backdrop(p - flow * 0.100, ph);
    p -= flow * 0.012;
    vec3 c = mix(G_VOID[st], mix(G_LOW[st], G_HIGH[st], 0.55), smoothstep(0.30, 0.75, bg));
    if (st != 5) c += G_ACCENT[st] * 0.13 * smoothstep(0.45, 0.85, bg);
    float per = GALAXY_PERIOD * 4.0;
    vec2 q = p * 4.0;
    vec2 cb = floor(q);
    vec2 n[9];
    for (int k = 0; k < 9; k++) n[k] = g_node(cb + vec2(k % 3 - 1, k / 3 - 1), per, t);
    float ln = 0.0, pt = 0.0;
    for (int k = 0; k < 9; k++) {
        float d = length(q - n[k]);
        vec2 e = abs(q - n[k]);
        pt += 0.0011 / (d * d + 0.0007) * smoothstep(0.6, 0.0, d) * 0.75;
        pt += (exp(-e.x * 60.0 - e.y * 9.0) + exp(-e.y * 60.0 - e.x * 9.0)) * 0.55;
    }
    const ivec2 PAIR[12] = ivec2[](ivec2(4,0), ivec2(4,1), ivec2(4,2), ivec2(4,3), ivec2(4,5), ivec2(4,6), ivec2(4,7), ivec2(4,8), ivec2(1,3), ivec2(1,5), ivec2(7,3), ivec2(7,5));
    for (int k = 0; k < 12; k++) {
        vec2 a = n[PAIR[k].x], b = n[PAIR[k].y];
        float len = length(a - b);
        float on = smoothstep(1.15, 0.75, len);
        if (on <= 0.0) continue;
        float h;
        float d = g_seg(q, a, b, h);
        float pulse = exp(-abs(fract(t * 0.22 + len * 7.0) * 1.6 - 0.3 - h) * 9.0);
        ln += (smoothstep(0.022, 0.004, d) * 0.55 + 0.10 * exp(-d * 22.0)) * on * (0.6 + 1.6 * pulse);
    }
    if (st == 5) return mix(c, vec3(0.05), clamp(ln + pt, 0.0, 1.0));
    return c + G_GLOW[st] * ln + mix(G_GLOW[st], vec3(1.0), 0.65) * min(pt, 1.4);
}

// Now and then a shooting star crosses: one possible streak per cell, each on its own timer.
float g_shooting(vec2 uv, float t) {
    vec2 cell = floor(uv / 1.1);
    float best = 0.0;
    for (int k = 0; k < 2; k++) {
        float fk = float(k);
        float clock = t / (9.0 + 4.0 * fk) + g_hash(cell + 3.7 + fk * 5.1);
        float turn = floor(clock), go = fract(clock) * (9.0 + 4.0 * fk) / 0.9;
        if (go > 1.0) continue;
        float a = g_hash(cell + turn * 0.37 + 1.9), b = g_hash(cell + turn * 0.71 + 6.3);
        vec2 dir = normalize(vec2(a > 0.5 ? 1.0 : -1.0, -0.35 - 0.6 * b));
        vec2 p = uv - (cell + 0.5 + vec2(b - 0.5, a - 0.5) * 0.4) * 1.1 - dir * (go - 0.5) * 0.75;
        float along = dot(p, -dir), side = abs(dot(p, vec2(-dir.y, dir.x)));
        float tail = smoothstep(0.26, 0.0, along) * smoothstep(-0.006, 0.0, along);
        best = max(best, tail * exp(-side * mix(700.0, 260.0, tail)) * sin(go * 3.1415927));
    }
    return best;
}

// ---- designs 5..15: the ones that aren't galaxies ----

// Colours of a design, dark to bright. Void works on greys and is turned into ink on white at the very end.
struct GPal { vec3 dark, low, high, accent, glow, line; };

GPal g_palette(int st) {
    if (st == 5) return GPal(vec3(0.030), vec3(0.10), vec3(0.34), vec3(0.62), vec3(0.85), vec3(1.0));
    // Pastel colours have a bright "void": bring it down, so every design has real shadows to glow against.
    vec3 v = G_VOID[st];
    v *= min(1.0, 0.055 / (dot(v, vec3(0.3, 0.6, 0.1)) + 0.0001));
    vec3 l = G_LOW[st];
    l *= min(1.0, 0.30 / (dot(l, vec3(0.3, 0.6, 0.1)) + 0.0001));
    return GPal(v, l, G_HIGH[st], G_ACCENT[st], G_GLOW[st], G_LINE[st]);
}

// Dark, through the colour, to white hot.
vec3 g_heat(GPal c, float x) {
    vec3 o = mix(c.dark, c.low, smoothstep(0.0, 0.28, x));
    o = mix(o, c.high, smoothstep(0.20, 0.50, x));
    o = mix(o, c.accent, smoothstep(0.45, 0.78, x));
    return mix(o, mix(c.line, vec3(1.0), 0.5), smoothstep(0.78, 1.15, x));
}

// Cells (Voronoi). x = distance to the nearest border, y = the cell's own random number. away: direction to that border.
vec2 g_cells(vec2 p, float per, float jitter, float t, out vec2 away, out vec2 centre) {
    vec2 ip = floor(p), fp = p - ip, mg = vec2(0.0), mr = vec2(0.0);
    float best = 8.0, id = 0.0;
    for (int j = -1; j <= 1; j++) for (int i = -1; i <= 1; i++) {
        vec2 g = vec2(i, j), hc = vec2(mod(ip.x + g.x, per), ip.y + g.y);
        float h = g_hash(hc + 1.7), h2 = g_hash(hc + 5.9);
        vec2 r = g + 0.5 + jitter * 0.5 * sin(vec2(h, h2) * 6.2831853 + t * (0.6 + 0.8 * vec2(h2, h))) - fp;
        float d = dot(r, r);
        if (d < best) { best = d; mr = r; mg = g; id = h; }
    }
    float edge = 8.0;
    away = vec2(0.0, 1.0);
    centre = mr;
    for (int j = -1; j <= 1; j++) for (int i = -1; i <= 1; i++) {
        if (i == 0 && j == 0) continue;
        vec2 g = mg + vec2(i, j), hc = vec2(mod(ip.x + g.x, per), ip.y + g.y);
        float h = g_hash(hc + 1.7), h2 = g_hash(hc + 5.9);
        vec2 r = g + 0.5 + jitter * 0.5 * sin(vec2(h, h2) * 6.2831853 + t * (0.6 + 0.8 * vec2(h2, h))) - fp;
        vec2 n = normalize(r - mr);
        float d = dot(0.5 * (mr + r), n);
        if (d < edge) { edge = d; away = n; }
    }
    return vec2(edge, id);
}

// 5: dark crust drifting on molten rock.
vec3 look_lava(vec2 p, vec2 flow, float ph, GPal c) {
    float per = GALAXY_PERIOD;
    vec2 q = p - flow * 0.035;
    vec2 w = vec2(g_fbmN(q * 3.0 + vec2(0.0, ph * 0.06), per * 3.0, 3), g_fbmN(q * 3.0 + vec2(8.3, 2.1 - ph * 0.05), per * 3.0, 3)) - 0.5;
    vec2 n, m;
    vec2 a = g_cells((q + w * 0.30) * 4.0, per * 4.0, 0.85, ph * 0.22, n, m);
    vec2 n2, m2;
    vec2 b = g_cells((q + w * 0.22) * 13.0 + vec2(0.0, 40.0), per * 13.0, 0.9, 0.0, n2, m2);
    float heat = g_fbmN(q * 1.7 + w * 1.2 + vec2(ph * 0.03, -ph * 0.05), per * 1.7, 3);        // where the rock runs hotter
    float open = 0.02 + 0.16 * smoothstep(0.42, 0.72, heat);
    float d = a.x - open * (0.55 + 0.45 * sin(ph * 0.7 + a.y * 20.0));
    // Crust: rough, lit from above, warmer near the cracks.
    float rough = g_fbmN(q * 26.0 + w * 6.0, per * 26.0, 3);
    float rim = smoothstep(0.16, 0.02, d);
    float lit = 0.5 + 0.5 * dot(n, vec2(-0.35, -0.94));
    vec3 crust = mix(c.dark, c.low, 0.22 + 0.25 * rough) * (0.35 + 0.95 * rough) * (0.75 + 0.6 * lit * rim);
    float fine = smoothstep(0.055, 0.0, b.x) * smoothstep(0.35, 0.62, heat + 0.22 * rim);
    crust += c.high * fine * 0.55 + c.low * exp(-max(d, 0.0) * 9.0) * 0.55;
    crust += c.high * exp(-max(d, 0.0) * 26.0) * 0.75;
    // Melt: brightest along the middle of a crack, with skin swimming on it.
    float swirl = g_fbmN(q * 9.0 + w * 9.0 + vec2(ph * 0.10, ph * 0.16), per * 9.0, 3);
    float hot = 0.62 + 1.9 * clamp(-d, 0.0, 0.2) + 0.55 * (swirl - 0.5) + 0.20 * smoothstep(0.03, 0.0, a.x);
    vec3 melt = g_heat(c, hot);
    return mix(melt, crust, smoothstep(-0.012, 0.018, d));
}

// One layer of light refracted through moving water: bright where neighbouring ripples meet.
float g_caustic(vec2 q, float per, float t) {
    vec2 ip = floor(q), fp = q - ip;
    float f1 = 8.0, f2 = 8.0;
    for (int j = -1; j <= 1; j++) for (int i = -1; i <= 1; i++) {
        vec2 g = vec2(i, j), hc = vec2(mod(ip.x + g.x, per), ip.y + g.y);
        float h = g_hash(hc + 1.7), h2 = g_hash(hc + 5.9);
        vec2 r = g + 0.5 + 0.42 * sin(vec2(h, h2) * 6.2831853 + t * (0.7 + 0.6 * vec2(h2, h))) - fp;
        float d = dot(r, r);
        if (d < f1) { f2 = f1; f1 = d; } else if (d < f2) f2 = d;
    }
    return 1.0 - smoothstep(0.0, 0.30, sqrt(f2) - sqrt(f1));
}

// 6: sunlit water with bubbles rising through it.
vec3 look_water(vec2 p, vec2 flow, float ph, GPal c) {
    float per = GALAXY_PERIOD;
    vec2 q = p - flow * 0.050;
    vec2 w = vec2(g_noise(q * 3.0 + vec2(ph * 0.12, ph * 0.2), per * 3.0), g_noise(q * 3.0 + vec2(5.0 - ph * 0.15, ph * 0.1), per * 3.0)) - 0.5;
    float deep = g_fbmN(q * 1.5 + w * 0.6, per * 1.5, 4);
    vec3 col = mix(mix(c.dark, c.low, 0.55), mix(c.low, c.high, 0.75), smoothstep(0.25, 0.75, deep));
    float a = g_caustic((q + w * 0.20) * 4.0, per * 4.0, ph * 0.55);
    float b = g_caustic((q - w * 0.16) * 7.0 + vec2(3.0, 17.0), per * 7.0, ph * 0.70);
    float web = a * a * (0.62 + 0.38 * b) + 0.26 * b * b * b;
    col += c.glow * web * 0.42 + c.accent * a * a * a * b * 0.55;
    col += c.line * (pow(a, 7.0) * 0.30 + pow(a * b, 5.0) * 0.35);
    // Long soft rays from above.
    float ray = g_noise(vec2((q.x + q.y * 0.35) * 5.0, ph * 0.12), per * 5.0) * g_noise(vec2((q.x + q.y * 0.35) * 11.0, 9.0 - ph * 0.1), per * 11.0);
    col += c.glow * smoothstep(0.25, 0.75, ray) * 0.28;
    for (int l = 0; l < 2; l++) {
        float s = l == 0 ? 5.0 : 11.0, fl = float(l);
        vec2 u = vec2(p.x, p.y - ph * (0.10 + 0.05 * fl)) * s + vec2(0.0, 31.0 * fl);
        vec2 cell = floor(u);
        float h = g_hash(vec2(mod(cell.x, per * s), cell.y) + 2.9);
        if (h < (l == 0 ? 0.62 : 0.72)) continue;
        float r1 = fract(h * 31.7), r2 = fract(h * 97.3), r = 0.10 + 0.20 * r1;
        vec2 o = u - cell - 0.5 - vec2(sin(ph * (0.8 + r2) + r1 * 30.0) * 0.12 + (r2 - 0.5) * 0.35, (r1 - 0.5) * 0.35);
        float k = length(o) / r;
        if (k > 1.15) continue;
        float body = smoothstep(1.06, 0.98, k);
        float ring = body * smoothstep(0.62, 1.0, k);
        float shine = smoothstep(0.30, 0.10, length(o / r - vec2(-0.38, 0.42))) + 0.5 * smoothstep(0.22, 0.06, length(o / r - vec2(0.42, -0.45)));
        float dim = l == 0 ? 1.0 : 0.6;
        col = mix(col, col * 1.15 + c.glow * 0.06, body * dim);
        col += (mix(c.glow, c.line, 0.45) * ring * ring * 0.85 + c.line * shine * body * 0.9) * dim;
    }
    return col;
}

// Random line made of straight pieces, for sharp kinks. x = value -0.5..0.5, y = its slope.
vec2 g_jag(float y, float seed) {
    float i = floor(y), a = g_hash(vec2(i, seed)), b = g_hash(vec2(i + 1.0, seed));
    return vec2(mix(a, b, y - i) - 0.5, b - a);
}

vec2 g_bolt(float y, float seed) {
    vec2 a = g_jag(y * 3.1, seed), b = g_jag(y * 8.7, seed + 3.1), d = g_jag(y * 23.0, seed + 6.7);
    return vec2(a.x * 0.26 + b.x * 0.105 + d.x * 0.034, a.y * 0.26 * 3.1 + b.y * 0.105 * 8.7 + d.y * 0.034 * 23.0);
}

// 7: a thunderstorm, with bolts that strike, crackle and fade.
vec3 look_lightning(vec2 p, vec2 flow, float ph, GPal c) {
    float per = GALAXY_PERIOD;
    vec2 q = p - flow * 0.045;
    vec2 w = vec2(g_fbmN(q * 1.6 + vec2(0.0, ph * 0.05), per * 1.6, 3), g_fbmN(q * 1.6 + vec2(4.7, -ph * 0.04), per * 1.6, 3));
    float cloud = g_fbmN(q * 3.0 + w * 2.3, per * 3.0, 5);
    vec3 col = mix(c.dark * 0.8, mix(c.low, c.high, 0.25), smoothstep(0.36, 0.86, cloud) * 0.75);
    const float W = 0.40;
    float x0 = floor(p.x / W), core = 0.0, halo = 0.0, flash = 0.0;
    for (int i = -1; i <= 1; i++) {
        float cell = x0 + float(i), id = g_hash(vec2(mod(cell, per / W), 7.3));
        float clock = ph * (0.30 + 0.22 * id) + id * 17.0, strike = floor(clock), f = clock - strike;
        float seed = floor(id * 91.0) + mod(strike, 64.0) * 1.37 + 0.5;
        // A hard strike, a second one right after, then the channel glows on until the next.
        float on = exp(-f * 7.0) + 0.75 * smoothstep(0.16, 0.19, f) * exp(-max(f - 0.19, 0.0) * 5.0);
        float power = (0.30 + 1.05 * on) * smoothstep(1.0, 0.86, f) * smoothstep(0.0, 0.015, f);
        power *= 0.86 + 0.14 * sin(ph * 31.0 + id * 40.0) * sin(ph * 17.0 + id * 11.0);
        float mid = (cell + 0.5 + (fract(id * 57.3) - 0.5) * 0.5) * W;
        vec2 b = g_bolt(p.y, seed);
        // The line has the same width however steep it runs. The glow can't use that distance: it would jump at every kink.
        float far = abs(p.x - mid - b.x), d = far / sqrt(1.0 + b.y * b.y);
        core += smoothstep(0.0080, 0.0015, d) * power;
        halo += (0.0080 / (far + 0.0080) + 0.45 * exp(-far * 12.0)) * power * 0.55;
        flash += exp(-far * 4.5) * power;
        // Forks leave the main channel, run down and away from it and thin out.
        float yb = ceil((p.y + id) / 0.46) * 0.46 - id, h = g_hash(vec2(yb * 7.0, seed)), run = (yb - p.y) / 0.42;
        if (run > 0.0 && run < 1.0) {
            float side = h > 0.5 ? 1.0 : -1.0;
            vec2 e = g_bolt(p.y * 1.3 + 11.0, seed + 2.0), at = g_bolt(yb, seed), e0 = g_bolt(yb * 1.3 + 11.0, seed + 2.0);
            float slope = 1.3 * e.y - side * (0.45 + 0.5 * h);
            float ff = abs(p.x - mid - at.x - (e.x - e0.x) - side * (yb - p.y) * (0.45 + 0.5 * h)), df = ff / sqrt(1.0 + slope * slope);
            float thin = (1.0 - run) * 0.75;
            core += smoothstep(0.0060, 0.0010, df) * power * thin;
            halo += (0.0050 / (ff + 0.0050) + 0.25 * exp(-ff * 16.0)) * power * thin * 0.45;
        }
    }
    float lit = 0.12 + 0.88 * smoothstep(0.34, 0.74, cloud);
    col += (mix(c.low, c.high, 0.6) * 0.55 + c.glow * 0.20) * flash * lit;
    col += c.glow * halo * 0.75 + mix(c.line, vec3(1.0), 0.6) * min(core, 1.5);
    return col;
}

// 8: curtains of northern lights.
vec3 look_aurora(vec2 p, vec2 flow, float ph, GPal c) {
    float per = GALAXY_PERIOD;
    vec3 col = mix(c.dark * 0.7, c.low, 0.10 + 0.20 * g_fbmN(p * 1.5 - flow * 0.02, per * 1.5, 3));
    const float ROW = 0.56;
    for (int k = 0; k < 3; k++) {
        float fk = float(k);
        vec2 q = vec2(p.x - flow.x * (0.030 + 0.015 * fk), p.y + fk * 0.23);
        // Rows of curtains above each other. Each one hangs from below its row up through the next.
        float bend = 0.13 * sin(q.x * 3.1415927 * (1.0 + 0.5 * fk) + ph * 0.13 + fk * 2.1) + 0.055 * sin(q.x * 3.1415927 * (3.0 + fk) - ph * 0.19 + fk)
                   + (g_noise(vec2(q.x * 5.0 - ph * 0.10, fk * 3.0 + ph * 0.10), per * 5.0) - 0.5) * 0.10;
        float y = (q.y + bend) / ROW, row = floor(y), up = y - row;
        for (int r = 0; r < 2; r++) {
            float id = row - float(r), high = (up + float(r)) / 1.55;
            if (high > 1.0) continue;
            float seed = id * 3.7 + fk * 11.0;
            // Folds of the curtain squeeze the rays together.
            float fold = q.x + 0.10 * sin(q.x * 6.2831853 * 1.5 + seed + ph * 0.21) + 0.04 * sin(q.x * 6.2831853 * 4.0 - ph * 0.33 + seed * 2.0);
            float rays = 0.45 * g_noise(vec2(fold * 14.0, seed + ph * 0.16), per * 14.0) + 0.55 * g_noise(vec2(fold * 46.0, seed * 1.7 + ph * 0.25), per * 46.0);
            float patchy = smoothstep(0.28, 0.72, g_noise(vec2(q.x * 2.0 + seed * 3.1, seed + ph * 0.09), 0.0));
            float edge = smoothstep(0.0, 0.035 + 0.05 * rays, high);
            float body = edge * exp(-high * (5.2 - 3.2 * rays)) * (0.30 + 1.15 * rays * rays) * patchy;
            vec3 tone = mix(mix(c.accent, c.glow, smoothstep(0.0, 0.10, high)), mix(c.high, c.low, smoothstep(0.35, 0.95, high)), smoothstep(0.10, 0.50, high));
            float hem = edge * exp(-high * 38.0) * patchy;
            col += (tone * body * 1.45 + mix(c.glow, c.line, 0.55) * hem * (0.25 + 0.75 * rays)) * (1.0 - 0.22 * fk);
        }
    }
    return col;
}

// 9: flames licking upwards, with sparks.
vec3 look_fire(vec2 p, float ph, GPal c) {
    // Small enough to see whole flames on the arm.
    const float SIZE = 1.75;
    p *= SIZE;
    float per = GALAXY_PERIOD * SIZE;
    float smoke = g_fbmN(vec2(p.x * 2.0, p.y * 1.3 - ph * 0.30) + 0.5, per * 2.0, 4);
    float hot = 0.22 * smoothstep(0.35, 0.80, smoke);        // everything is mixed as heat and coloured once, so nothing turns grey
    // Rows of flames, one behind the other. The lowest one is the nearest.
    const float ROW = 0.34, TALL = 1.20;
    float low = floor(p.y / ROW);
    for (int k = 0; k < 5; k++) {
        float row = low - float(k), seed = mod(row, 97.0) * 7.31;
        float y = (p.y - row * ROW) / TALL - 0.34 * g_noise(vec2(p.x * 3.0, seed), per * 3.0);
        // The higher, the more the air throws the flame about.
        float x = p.x + mod(row, 7.0) * 1.7;
        x += (g_noise(vec2(x * 3.0, p.y * 3.2 - ph * 1.25 + seed), per * 3.0) - 0.5) * 0.52 * y
           + (g_noise(vec2(x * 9.0, p.y * 7.5 - ph * 2.10 + seed), per * 9.0) - 0.5) * 0.17 * smoothstep(0.0, 0.5, y);
        // Pointed tongues of very different heights, growing and falling back.
        float n = 1.0 - abs(2.0 * g_noise(vec2(x * 5.0, seed + ph * 0.32), per * 5.0) - 1.0);
        float n2 = 1.0 - abs(2.0 * g_noise(vec2(x * 12.0, seed * 1.3 - ph * 0.50), per * 12.0) - 1.0);
        float tip = 0.12 + 0.62 * n * n + 0.26 * n2 * n;
        float v = tip - y;
        if (v <= 0.0) continue;
        float streak = g_noise(vec2(x * 22.0, p.y * 5.0 - ph * 3.0 + seed), per * 22.0);
        // Flames start out of the dark, and let what burns behind them shine through a little.
        float f = (0.27 + 1.30 * v * (0.60 + 0.80 * streak)) * smoothstep(-0.02, 0.24, y);
        hot = mix(hot, max(f, hot * 0.62), smoothstep(0.0, 0.05, v) * smoothstep(0.0, 0.10, y));
    }
    vec3 col = g_heat(c, hot);
    // Sparks: carried up faster than the flames, wobbling and burning out.
    for (int l = 0; l < 2; l++) {
        float s = l == 0 ? 9.0 : 17.0;
        vec2 e = vec2(p.x + 0.03 * sin(p.y * 9.0 + ph * 1.3 + float(l) * 2.0), p.y - ph * (0.34 + 0.13 * float(l))) * s;
        vec2 cell = floor(e);
        float h = g_hash(vec2(mod(cell.x, per * s), cell.y) + 4.1 + float(l));
        if (h < 0.84) continue;
        vec2 o = e - cell - 0.5 - (vec2(fract(h * 61.0), fract(h * 137.0)) - 0.5) * 0.4;
        float d = length(o * vec2(1.25, 0.75));
        col += (mix(c.accent, vec3(1.0), 0.5) * smoothstep(0.10, 0.02, d) + c.glow * 0.35 * smoothstep(0.28, 0.0, d)) * (0.6 + 0.4 * sin(ph * 9.0 + h * 80.0));
    }
    return col;
}

vec3 g_spectrum(float x) { return clamp(0.52 + 0.52 * cos(6.2831853 * (x - vec3(0.0, 0.333, 0.667))), 0.0, 1.0); }

// 10: holographic foil. Its colours come from the angle, so they slide when you turn.
vec3 look_holo(vec2 p, vec2 uv, vec2 flow, float ph, GPal c) {
    vec2 a = (p - flow * 0.045) * 3.1415927 * 1.5;
    for (int i = 1; i < 5; i++) {
        float k = float(i);
        a.x += 0.75 / k * sin(k * a.y + ph * 0.16 + k * 1.9);
        a.y += 0.75 / k * cos(k * a.x + ph * 0.13 + k * 0.7);
    }
    float fold = sin(a.x) + cos(a.y);
    vec2 slope = vec2(cos(a.x), -sin(a.y));
    float steep = length(slope), light = 0.5 + 0.5 * dot(slope / max(steep, 0.001), vec2(-0.503, 0.864)) * smoothstep(0.0, 0.5, steep);
    float hue = fold * 0.80 + light * 0.35 + dot(p, vec2(0.55, 0.85)) * 1.1 + (p.x - uv.x) * 1.5 + ph * 0.045;
    // Thin film: two sets of colours on top of each other, never quite in step.
    vec3 foil = mix(g_spectrum(hue), g_spectrum(hue * 1.9 + 0.27), 0.30);
    // The chosen colour runs through the foil, so every preset gets its own.
    vec3 own = mix(mix(c.high, c.glow, smoothstep(0.15, 0.85, foil.g)), c.accent, smoothstep(0.55, 1.0, foil.r) * 0.6);
    vec3 col = mix(foil, own * (0.60 + 0.80 * foil), 0.40);
    col = mix(col, vec3(0.92, 0.95, 1.0), 0.04 + 0.13 * light);                     // silver under the colours
    float valley = smoothstep(0.75, 0.0, light);
    col *= 0.78 + 0.42 * light;
    col = mix(col, col * mix(c.low, c.high, 0.5) * 1.9 + c.low * 0.10, valley * 0.45);
    col = max(mix(vec3(dot(col, vec3(0.30, 0.59, 0.11))), col, 1.30), 0.0);
    // Fine engraved lines, and glitter that lights up as the colours slide past.
    col *= 0.955 + 0.075 * sin((p.x * 0.8 - p.y) * 520.0);
    vec2 g = p * 42.0, cell = floor(g);
    float h = g_hash(vec2(mod(cell.x, GALAXY_PERIOD * 42.0), cell.y));
    float glint = pow(max(0.0, cos(6.2831853 * (hue * 1.5 + h * 7.0 + ph * 0.05))), 24.0) * step(0.62, h);
    vec2 o = abs(g - cell - 0.5);
    col += glint * (smoothstep(0.34, 0.0, length(o)) * 0.75 + 0.6 * smoothstep(0.05, 0.0, min(o.x, o.y)) * smoothstep(0.5, 0.0, max(o.x, o.y)));
    return col + vec3(0.85, 0.92, 1.0) * pow(light, 14.0) * smoothstep(0.4, 1.0, steep) * 0.50;
}

// Signs of 5 by 5 dots, one bit each, from the bottom left.
const int G_SIGNS[24] = int[](
    0x1F83082, 0x08218A4, 0x04FC504, 0x1F2109F, 0x02FCA59, 0x04F93E4, 0x1E94506, 0x01FA504,
    0x1F8421F, 0x0AFA904, 0x0384D07, 0x1E97506, 0x0213A42, 0x04F9082, 0x0E0001F, 0x0A54A31,
    0x01C9C3E, 0x1F27C98, 0x0E4211F, 0x1F87E1F, 0x0E07E0C, 0x094A504, 0x1F8C63F, 0x1F8C106);

float g_sign(vec2 f, float pick) {
    // f: 0..1 inside a cell, with a gap around the sign.
    vec2 d = (f - vec2(0.10, 0.09)) / vec2(0.80, 0.82) * 5.0;
    if (d.x < 0.0 || d.y < 0.0 || d.x >= 5.0 || d.y >= 5.0) return 0.0;
    ivec2 at = ivec2(d);
    int bits = G_SIGNS[int(pick * 23.99)];
    if ((bits >> (at.y * 5 + at.x) & 1) == 0) return 0.0;
    vec2 o = abs(fract(d) - 0.5);
    return smoothstep(0.56, 0.40, max(o.x, o.y));
}

// 11: rain of glowing signs.
vec3 look_matrix(vec2 p, float ph, GPal c) {
    float per = GALAXY_PERIOD;
    vec3 col = c.dark * 0.45 + c.low * 0.07;
    for (int l = 0; l < 3; l++) {
        float fl = float(l), s = l == 0 ? 30.0 : l == 1 ? 21.0 : 15.0;     // far to near
        vec2 u = vec2(p.x * s, p.y * s * 0.86);
        float column = floor(u.x), h = g_hash(vec2(mod(column, per * s), 3.3 + fl * 9.0));
        if (h < (l == 0 ? 0.25 : l == 1 ? 0.45 : 0.62)) continue;
        float h2 = fract(h * 77.7), row = floor(u.y);
        float len = 15.0 + 13.0 * h2;
        float drop = (row + ph * (2.6 + 4.4 * h2) * (0.7 + 0.25 * fl)) / len + h * 23.0;
        float turn = floor(drop), tail = drop - turn;       // 0 at the head of a drop, 1 at its end
        float gone = 1.0 - tail;
        float shade = pow(gone, 1.7) * smoothstep(0.0, 0.02, gone);
        float head = step(tail, 1.0 / len);
        // Signs change now and then, the head's constantly.
        float swap = floor(ph * (head > 0.5 ? 9.0 : 0.6 + 1.2 * h2) + g_hash(vec2(column, row)) * 9.0);
        float g = g_sign(fract(u), g_hash(vec2(mod(column, per * s) + swap * 0.13, row + swap * 0.71)));
        float dim = l == 0 ? 0.26 : l == 1 ? 0.70 : 1.0;
        vec3 tone = mix(mix(c.low, c.high, smoothstep(0.0, 0.35, shade)), c.glow, smoothstep(0.25, 0.9, shade));
        col *= 1.0 - (l == 2 ? 0.75 : 0.45) * smoothstep(0.0, 0.25, shade);     // nearer rain covers what is behind it
        col += (tone * g * shade * 1.15 + c.glow * 0.07 * shade + mix(c.line, vec3(1.0), 0.6) * g * head) * dim;
        vec2 o = fract(u) - 0.5;
        col += c.glow * head * dim * 0.30 * exp(-dot(o, o) * 6.0);
    }
    return col;
}

// 12: cut crystal. Every stone has bevelled edges that catch the light as you move.
vec3 look_crystal(vec2 p, vec2 uv, vec2 flow, float ph, GPal c) {
    float per = GALAXY_PERIOD;
    vec2 q = p - flow * 0.020, n, m, n2, m2;
    vec2 a = g_cells(q * 4.5, per * 4.5, 0.92, ph * 0.05, n, m);
    float id = a.y, id2 = fract(id * 57.31), id3 = fract(id * 131.7);
    vec2 tilt = vec2(id2, id3) - 0.5;
    float light = ph * 0.16 + (p.x - uv.x) * 1.4;
    vec2 sun = vec2(cos(light), sin(light));
    // Every stone has a flat top. The faces around it slope down to one border each.
    float top = 0.17 + 0.07 * id3, side = smoothstep(top + 0.006, top - 0.006, a.x);
    float turn = 0.5 + 0.5 * dot(n, sun), face = 0.5 + 0.5 * dot(normalize(tilt + 0.0001), sun);
    // Inside: the faces of the far side, bent differently in every stone and by every face.
    vec2 look = q * 6.0 + tilt * 2.6 + n * side * 0.85 + vec2(0.0, 23.0);
    vec2 b = g_cells(look, per * 6.0, 0.95, ph * 0.04, n2, m2);
    float inner = 0.5 + 0.5 * dot(n2, vec2(sun.y, -sun.x));
    float tone = 0.10 + 0.30 * id2 + 0.34 * inner * inner + mix(0.16 * face, 0.36 * turn - 0.08, side);
    vec3 col = g_heat(c, clamp(tone, 0.05, 0.80)) * (0.66 + 0.50 * mix(face, turn, side));
    col += mix(c.high, c.glow, fract(b.y * 13.0)) * smoothstep(0.045, 0.0, b.x) * 0.22;
    col += mix(c.glow, c.line, 0.5) * pow(turn, 7.0) * side * 0.50;
    // Edges: a bright cut between two stones, a finer one around the flat top.
    float edge = smoothstep(0.020, 0.004, a.x), ridge = smoothstep(0.013, 0.002, abs(a.x - top));
    col = mix(col, c.dark, smoothstep(0.045, 0.015, a.x) * 0.45);
    col += mix(c.glow, c.line, 0.6) * (edge * (0.25 + 0.80 * turn) + ridge * (0.12 + 0.45 * turn));
    // A flash runs over a stone when it lines up with the light.
    float flash = pow(max(0.0, sin(light * 1.7 + id * 40.0)), 24.0);
    float band = smoothstep(0.13, 0.0, abs(dot(m, vec2(0.8, 0.6)) + 0.30 - 0.6 * fract(light * 0.27 + id * 6.4)));
    col += mix(c.line, vec3(1.0), 0.5) * flash * band * (1.0 - side * 0.5) * 0.45;
    vec2 star = abs(m + tilt * 0.6);
    return col + flash * flash * (exp(-star.x * 70.0 - star.y * 8.0) + exp(-star.y * 70.0 - star.x * 8.0)) * 1.2;
}

// 13: slow curls of lit smoke.
vec3 look_smoke(vec2 p, vec2 flow, float ph, GPal c) {
    float per = GALAXY_PERIOD * 2.0;
    vec2 q = (p - flow * 0.050) * 2.0 - vec2(0.0, ph * 0.070);
    vec2 w = vec2(g_fbmN(q + vec2(ph * 0.03, -ph * 0.05), per, 3), g_fbmN(q + vec2(5.2, 1.3 + ph * 0.04), per, 3)) - 0.5;
    vec2 v = vec2(g_fbmN(q + w * 2.4 + vec2(1.7, 9.2 - ph * 0.03), per, 3), g_fbmN(q + w * 2.4 + vec2(8.3 + ph * 0.02, 2.8), per, 3)) - 0.5;
    vec2 u = q + v * 2.3;
    float f = g_fbmN(u, per, 5), e = g_fbmN(u + vec2(-0.07, 0.13), per, 5);
    float thick = smoothstep(0.22, 0.60, f);
    float lit = clamp(0.42 + (f - e) * 4.2, 0.0, 1.0);         // light from above, through what is in the way
    float fold = smoothstep(0.80, 1.0, 1.0 - abs(2.0 * g_fbmN(u * 1.7 + w * 2.0 + vec2(3.0, 7.0), per * 1.7, 3) - 1.0));
    vec3 body = mix(mix(c.low, c.high, 0.30), mix(c.high, c.glow, 0.60), lit);
    vec3 col = mix(c.dark * 0.55, body * (0.36 + 1.05 * lit), thick * 0.95);
    col += mix(c.glow, c.line, 0.40) * lit * lit * lit * thick * thick * 0.55;
    return col + mix(c.glow, c.accent, 0.35) * fold * (0.05 + 0.33 * thick * lit);
}

// 14: black holes bending the starlight around them.
vec3 look_blackhole(vec2 p, vec2 flow, float ph, float t, float dens, float tw, GPal c) {
    float per = GALAXY_PERIOD;
    const float CELL = 0.75;
    vec2 q = p - flow * 0.020, bent = vec2(0.0);
    vec2 cb = floor(q / CELL);
    vec3 add = vec3(0.0);
    float hide = 1.0;
    for (int j = -1; j <= 1; j++) for (int i = -1; i <= 1; i++) {
        vec2 cell = cb + vec2(i, j), hc = vec2(mod(cell.x, per / CELL), cell.y);
        float h = g_hash(hc + 0.7), h2 = g_hash(hc + 4.3), h3 = g_hash(hc + 9.1);
        float R = CELL * (0.105 + 0.055 * h);                   // the shadow
        vec2 o = q - (cell + 0.5 + (vec2(h2, h3) - 0.5) * 0.36) * CELL;
        float r = length(o), k = r / R;
        if (k > 6.5) continue;
        float fade = smoothstep(6.5, 3.5, k);
        bent -= o / max(r, 0.0001) * R * 1.7 / max(k, 0.8) * fade;
        float a0 = (h3 - 0.5) * 1.5, ca = cos(a0), sa = sin(a0);
        o = mat2(ca, -sa, sa, ca) * o / R;
        // The disc in front of and behind the hole, seen almost from the side.
        float flat_ = 0.20 + 0.10 * h2;
        vec2 d = vec2(o.x, o.y / flat_);
        float dr = length(d), ang = atan(d.y, d.x);
        float swirl = g_noise(vec2(ang * 5.0929582 + dr * 1.5 - ph * (2.6 / (0.6 + dr)) * 1.4 + 64.0, dr * 3.4 + h * 20.0), 0.0);
        float seam = smoothstep(0.0, 0.35, 3.1415927 - abs(ang));
        swirl = mix(0.5, swirl, seam);
        float streak = 0.35 + 0.95 * swirl * (0.55 + 0.9 * g_noise(vec2(dr * 11.0 + h * 9.0, ph * 0.2 + swirl), 0.0));
        float beam = 1.0 + 0.62 * o.x / max(dr, 0.001);          // the side turning towards you is brighter
        float disc = smoothstep(1.35, 1.75, dr) * smoothstep(5.2, 2.0, dr) * streak * beam;
        float front = o.y < 0.0 ? 1.0 : smoothstep(0.98, 1.06, k);
        // Its far side, lifted over the top and bottom of the hole by gravity.
        float arch = smoothstep(1.02, 1.16, k) * exp(-(k - 1.12) * 3.4) * (0.55 + 0.75 * g_noise(vec2(atan(o.y, o.x) * 5.0929582 + 64.0 + ph * 0.9, k * 6.0), 0.0)) * (1.0 + 0.40 * o.x / max(k, 0.001)) * (o.y > 0.0 ? 1.0 : 0.55);
        float ring = exp(-pow((k - 1.05) * 26.0, 2.0)) * 1.1;
        hide *= smoothstep(0.96, 1.04, k);
        vec3 warm = mix(c.high, c.glow, smoothstep(4.0, 1.6, dr));
        vec3 discCol = mix(warm, mix(c.accent, c.line, 0.4), smoothstep(0.55, 1.35, disc));
        add = add * mix(1.0, smoothstep(0.96, 1.04, k), 1.0);
        add += discCol * disc * front * 1.30 + mix(c.glow, c.line, 0.35) * arch * 0.95 + mix(c.line, vec3(1.0), 0.4) * ring;
        add += c.glow * 0.10 * exp(-max(k - 1.0, 0.0) * 0.9) * smoothstep(1.0, 1.1, k) * fade;
    }
    vec2 s = p + bent;
    float gas = g_backdrop(s - flow * 0.060, ph);
    vec3 col = mix(c.dark * 0.6, mix(c.low, c.high, 0.55), smoothstep(0.36, 0.88, gas) * 0.62);
    col += g_stars2(s - flow * 0.018, 8.0, t, 0.045, dens * 3.4, per, tw, 9.0, 1.0, c.line) * 0.85;
    col += g_stars2(s - flow * 0.018 + vec2(0.0, 9.1), 24.0, t, 0.080, dens * 3.0, per, tw, 9.0, 0.0, c.line) * 0.65;
    return col * hide + add;
}

// Smooth hills for the neon lines.
float g_hills(vec2 p, float ph) {
    vec2 a = p * 3.1415927 * 1.5;
    for (int i = 1; i < 4; i++) {
        float k = float(i);
        a.x += 0.80 / k * sin(k * a.y + ph * 0.17 + k * 1.3);
        a.y += 0.80 / k * cos(k * a.x + ph * 0.14 + k * 2.1);
    }
    return sin(a.x) + cos(a.y);
}

// 15: glowing contour lines, like a map of neon hills.
vec3 look_neon(vec2 p, vec2 flow, float ph, GPal c) {
    vec2 q = p - flow * 0.040;
    float f = g_hills(q, ph), steep = length(vec2(g_hills(q + vec2(0.003, 0.0), ph), g_hills(q + vec2(0.0, 0.003), ph)) - f) / 0.003;
    const float N = 3.0;
    float v = f * N - ph * 0.30, below = floor(v);
    vec3 col = mix(c.dark * 0.55, c.low, 0.06 + 0.24 * smoothstep(-1.4, 1.8, f));
    // The nearest line on either side, so their light meets without a seam.
    for (int i = 0; i < 2; i++) {
        float id = below + float(i), away = abs(v - id), d = away / (steep * N + 0.6);
        float pick = g_hash(vec2(mod(id, 64.0), 5.0));
        vec3 tone = pick < 0.40 ? c.glow : pick < 0.72 ? c.high * 1.15 : c.accent;
        // A pulse of light runs along each line.
        float run = 0.5 + 0.5 * sin((q.x * 2.0 + q.y * 2.3) * 3.1415927 + ph * (0.8 + pick) + id * 2.1);
        float strong = (pick > 0.55 ? 1.0 : 0.70) * (0.45 + 0.75 * run * run);
        col += tone * (exp(-d * 60.0) * 0.60 + exp(-d * 15.0) * 0.30) * strong * smoothstep(1.0, 0.55, away);
        col += mix(tone, vec3(1.0), 0.62) * smoothstep(0.0075, 0.0022, d) * strong * 1.2;
    }
    return col;
}

vec3 galaxy_design_color(vec2 uv, float t, vec4 A, vec4 B, vec4 C, vec4 D) {
    int st = galaxy_style(A), lk = galaxy_look(A);
    vec2 p = C.w > 0.5 ? uv + vec2(B.y * GALAXY_PERIOD, (0.5 - B.z) * 6.0) : uv;
    vec2 flow = galaxy_flow(A, C);
    float ph = A.z, tw = D.y > 0.5 ? D.x : 0.0;
    GPal c = g_palette(st);
    vec3 col;
    if (lk == 5) col = look_lava(p, flow, ph, c);
    else if (lk == 6) col = look_water(p, flow, ph, c);
    else if (lk == 7) col = look_lightning(p, flow, ph, c);
    else if (lk == 8) {
        col = look_aurora(p, flow, ph, c);
        if (C.x > 0.0) col += g_stars2(p, 9.0, t, 0.045, C.x * 2.2, GALAXY_PERIOD, tw, 9.0, 1.0, c.line) * 0.8;
    }
    else if (lk == 9) col = look_fire(p, ph, c);
    else if (lk == 10) col = look_holo(p, uv, flow, ph, c);
    else if (lk == 11) col = look_matrix(p, ph, c);
    else if (lk == 12) col = look_crystal(p, uv, flow, ph, c);
    else if (lk == 13) col = look_smoke(p, flow, ph, c);
    else if (lk == 14) col = look_blackhole(p, flow, ph, t, C.x, tw, c);
    else col = look_neon(p, flow, ph, c);
    if (st == 5 && lk != 10) return max(vec3(0.97, 0.97, 0.985) - col * vec3(0.90, 0.90, 0.87), 0.0) * A.y;    // Void: ink on white
    if (st == 7 && lk != 10) col = g_rainbow(col, t * 0.6 + uv.x * 3.6 + uv.y * 2.7 + B.y * 6.2831853);
    // Soft shoulder: bright parts keep their colour instead of clipping to flat white.
    return mix(col, 1.0 - exp(-col * 1.25), smoothstep(0.55, 1.6, max(col.r, max(col.g, col.b)))) * A.y;
}

vec3 galaxy_look_color(vec2 uv, float t, vec4 A, vec4 B, vec4 C, vec4 D) {
    int st = galaxy_style(A), lk = galaxy_look(A);
    vec2 look = C.w > 0.5 ? vec2(B.y * GALAXY_PERIOD, (0.5 - B.z) * 6.0) : vec2(0.0);
    vec2 p = uv + look;
    vec2 flow = galaxy_flow(A, C);
    vec3 col = lk == 1 ? look_nebula(p, flow, A.z, st) : lk == 2 ? look_spiral(p, flow, A.z, t, st)
             : lk == 3 ? look_silk(p, flow, A.z, st) : look_constellation(p, flow, A.z, t, st);
    p -= flow * 0.018;   // far stars barely follow

    if (st != 5) col += G_GLOW[st] * 0.05;   // faint light in empty space, so dark colours never go flat black

    float dens = C.x, tw = D.y > 0.5 ? D.x : 0.0;
    if (dens > 0.0) {
        float k = lk == 3 ? 0.55 : 1.0;
        vec3 s = g_stars2(p, 6.0, t, 0.040, dens * 1.4 * k, GALAXY_PERIOD, tw, D.z, 1.0, G_LINE[st]) * 1.1;
        s += g_stars2(p + vec2(0.0, 9.1), 22.0, t, 0.075, dens * 2.2 * k, GALAXY_PERIOD, tw, D.z, 0.0, G_LINE[st]) * 0.75;
        // Closest layer moves with your hand instead of the sky, so the galaxy has depth when you turn.
        s += g_stars2(uv + vec2(3.0, 5.3), 9.0, t, 0.045, dens * 0.7 * k, 0.0, tw, D.z, 0.0, G_GLOW[st]) * 0.8;
        if (st == 5) col = mix(col, vec3(0.0), clamp(dot(s, vec3(0.5)), 0.0, 1.0));
        else col += s;
    }
    float shoot = g_shooting(uv, t);
    col = st == 5 ? mix(col, vec3(0.0), shoot) : col + mix(G_GLOW[st], vec3(1.0), 0.7) * shoot * 1.3;
    if (A.w > 0.0) {
        float ang = C.y > 0.99 ? fract(0.13 + 0.10 * sin(t * 0.05)) : C.y;
        float vap = g_vapor(uv, A.z * 0.6, ang);
        if (st == 5) col = mix(col, G_VAPOR[st], vap * A.w);
        else col += mix(G_VAPOR[st], G_GLOW[st], 0.5) * vap * A.w * 0.20;
    }
    if (st == 7) col = g_rainbow(col, t * 0.6 + uv.x * 1.5 + uv.y * 1.1 + B.y * 6.2831853);
    // Soft shoulder: bright parts keep their colour instead of clipping to flat white.
    if (st != 5) col = mix(col, 1.0 - exp(-col * 1.25), smoothstep(0.55, 1.6, max(col.r, max(col.g, col.b))));
    return col * A.y;
}

// The chosen design at one point of the screen. uv: middle = 0, top = 1, right edge = the screen's width / height.
vec3 galaxy_color_at(vec2 uv, vec4 A, vec4 B, vec4 C, vec4 D) {
    int st = galaxy_style(A);
    float t = B.x;

    if (galaxy_look(A) > 4) return galaxy_design_color(uv, t, A, B, C, D);
    if (galaxy_look(A) > 0) return galaxy_look_color(uv, t, A, B, C, D);

    // Follow look: turning right scrolls to the part of the galaxy on your right,
    // looking up shows the part above. Still: fixed like a looping gif.
    vec2 look = C.w > 0.5 ? vec2(B.y * GALAXY_PERIOD, (0.5 - B.z) * 6.0) : vec2(0.0);
    vec2 p = uv + look;

    float per = GALAXY_PERIOD * 1.5;
    vec2 flow = galaxy_flow(A, C);
    vec2 q = (p - flow * 0.100) * 1.5;
    vec2 warp = vec2(g_fbm(q + flow * 0.05 + vec2(A.z * 0.03, A.z * 0.045), per),
                     g_fbm(q + flow * 0.03 + vec2(-A.z * 0.04, A.z * 0.035) + 5.2, per));
    float neb = g_fbm(q + warp * 1.8, per);
    // The two main colours run into each other along the clouds, so they flow too.
    float gy = clamp((uv.y + uv.x * 0.35) * 0.9 + 0.55 + (neb - 0.48) * 2.4, 0.0, 1.0);
    vec3 col = mix(G_LOW[st], G_HIGH[st], smoothstep(0.0, 1.0, gy));
    col = mix(col, G_ACCENT[st], smoothstep(0.50, 0.85, neb) * 0.55);
    col = mix(col, G_VOID[st], smoothstep(0.50, 0.15, neb) * 0.60);

    float dens = C.x;
    float tw = D.y > 0.5 ? D.x : 0.0;
    float drift = D.z;
    float s = 0.0;
    if (dens > 0.0) {
        s += g_stars(p, 7.0, t, 0.045, dens, GALAXY_PERIOD, tw, drift) * 1.1;
        s += g_stars(p + vec2(0.0, 3.7), 13.0, t, 0.050, dens, GALAXY_PERIOD, tw, drift);
        s += g_stars(p + vec2(0.0, 9.1), 24.0, t, 0.060, dens, GALAXY_PERIOD, tw, drift) * 0.6;
    }
    if (st == 5) col = mix(col, vec3(0.0), clamp(s, 0.0, 1.0));   // Void: black stars on white
    else col += mix(vec3(1.0), G_LINE[st], 0.3) * s;

    float vap = 0.0;
    if (A.w <= 0.0) {
        // Vapour turned off: skip its noise, the most expensive part of the pattern.
    } else if (C.y > 0.99) {
        // Random: several streams crossing in different directions, each slowly veering.
        for (int i = 0; i < 3; i++) {
            float fi = float(i);
            float ang = fract(0.13 + fi * 0.37 + 0.06 * sin(t * (0.05 + fi * 0.021) + fi * 2.1));
            vec2 off = vec2(fi * 7.3, fi * 3.1);
            vap = max(vap, g_vapor(uv + off, A.z * (0.8 + fi * 0.2), ang) * (1.0 - fi * 0.15));
        }
    } else {
        vap = g_vapor(uv, A.z, C.y);
    }
    col = mix(col, G_VAPOR[st], vap * A.w);

    if (st == 7) col = g_rainbow(col, t * 0.6 + uv.x * 1.5 + uv.y * 1.1 + B.y * 6.2831853);   // rainbow
    return col * A.y;
}
