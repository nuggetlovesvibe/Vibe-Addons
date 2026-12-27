#version 330

// Galaxy Hand – fragment helpers. Needs <minecraft:globals.glsl> (GameTime, ScreenSize).
// Live settings come from the mod (see galaxyhand_vertex.glsl):
//   A = (style + 32 * look + 512 * see-through % + 65536 * outline style, brightness, vaporPhase, vaporOpacity)
//   B = (unused, yaw 0..1, pitch 0..1, valid)
//   D = (twinkleAmount 0..1, twinkleOn 0/1, starDrift 0..9 (0-7 = N..NW, 8 = random, 9 = still), outlineBrightness 0..2)
//   C = (starDensity 0..0.5, vaporAngle 0..1 (0 = up, clockwise; 1.0 = random/multi), outline 0/1, followLook 0/1)

#define GALAXY_LINE_PX 1.25        // outline thickness in screen pixels
#define GALAXY_STYLES 17
#define GALAXY_PERIOD 12.0        // galaxy units per full 360-degree turn (pattern repeats seamlessly)

// Palettes: low, high, accent (nebula), void, glow, line, vapor
const vec3 G_LOW[GALAXY_STYLES] = vec3[](
    vec3(0.26, 0.36, 0.92), vec3(0.020, 0.018, 0.075), vec3(0.02, 0.10, 0.18), vec3(0.25, 0.02, 0.02),
    vec3(0.00, 0.10, 0.30), vec3(0.90, 0.90, 0.92), vec3(0.85, 0.45, 0.65), vec3(0.26, 0.36, 0.92),
    vec3(0.000, 0.000, 0.000), vec3(0.350, 0.050, 0.300), vec3(0.000, 0.120, 0.050), vec3(0.100, 0.050, 0.200),
    vec3(0.080, 0.000, 0.000), vec3(0.550, 0.750, 1.000), vec3(0.050, 0.100, 0.000), vec3(0.550, 0.700, 0.850),
    vec3(0.150, 0.100, 0.350));
const vec3 G_HIGH[GALAXY_STYLES] = vec3[](
    vec3(0.70, 0.26, 0.82), vec3(0.075, 0.045, 0.200), vec3(0.05, 0.35, 0.35), vec3(0.80, 0.25, 0.05),
    vec3(0.00, 0.55, 0.75), vec3(1.00, 1.00, 1.00), vec3(1.00, 0.75, 0.85), vec3(0.70, 0.26, 0.82),
    vec3(0.020, 0.020, 0.030), vec3(1.000, 0.550, 0.200), vec3(0.100, 0.600, 0.300), vec3(0.550, 0.350, 0.050),
    vec3(0.450, 0.000, 0.050), vec3(1.000, 0.600, 0.850), vec3(0.350, 0.650, 0.000), vec3(0.850, 0.950, 1.000),
    vec3(0.550, 0.450, 0.850));
const vec3 G_ACCENT[GALAXY_STYLES] = vec3[](
    vec3(0.96, 0.52, 0.96), vec3(0.24, 0.13, 0.52), vec3(0.30, 1.00, 0.60), vec3(1.00, 0.70, 0.20),
    vec3(0.40, 0.95, 1.00), vec3(0.80, 0.80, 0.84), vec3(1.00, 0.95, 0.98), vec3(0.96, 0.52, 0.96),
    vec3(0.050, 0.050, 0.060), vec3(1.000, 0.350, 0.450), vec3(0.600, 1.000, 0.500), vec3(1.000, 0.850, 0.350),
    vec3(0.900, 0.100, 0.150), vec3(1.000, 0.950, 1.000), vec3(0.800, 1.000, 0.100), vec3(1.000, 1.000, 1.000),
    vec3(0.850, 0.750, 1.000));
const vec3 G_VOID[GALAXY_STYLES] = vec3[](
    vec3(0.10, 0.08, 0.38), vec3(0.000, 0.000, 0.020), vec3(0.01, 0.04, 0.10), vec3(0.08, 0.00, 0.00),
    vec3(0.00, 0.03, 0.12), vec3(0.97, 0.97, 0.98), vec3(0.55, 0.20, 0.40), vec3(0.10, 0.08, 0.38),
    vec3(0.000, 0.000, 0.000), vec3(0.150, 0.020, 0.150), vec3(0.000, 0.050, 0.020), vec3(0.050, 0.020, 0.100),
    vec3(0.000, 0.000, 0.000), vec3(0.400, 0.500, 0.850), vec3(0.020, 0.050, 0.000), vec3(0.300, 0.450, 0.650),
    vec3(0.060, 0.040, 0.180));
const vec3 G_GLOW[GALAXY_STYLES] = vec3[](
    vec3(0.95, 0.42, 0.90), vec3(0.30, 0.50, 1.00), vec3(0.30, 1.00, 0.70), vec3(1.00, 0.45, 0.10),
    vec3(0.20, 0.85, 1.00), vec3(0.35, 0.35, 0.40), vec3(1.00, 0.55, 0.75), vec3(1.00, 1.00, 1.00),
    vec3(0.900, 0.900, 1.000), vec3(1.000, 0.500, 0.300), vec3(0.300, 1.000, 0.500), vec3(1.000, 0.800, 0.300),
    vec3(1.000, 0.150, 0.200), vec3(0.600, 0.850, 1.000), vec3(0.600, 1.000, 0.000), vec3(0.700, 0.900, 1.000),
    vec3(0.750, 0.600, 1.000));
const vec3 G_LINE[GALAXY_STYLES] = vec3[](
    vec3(1.00, 0.88, 0.99), vec3(0.72, 0.84, 1.00), vec3(0.80, 1.00, 0.90), vec3(1.00, 0.90, 0.70),
    vec3(0.80, 0.97, 1.00), vec3(0.05, 0.05, 0.06), vec3(1.00, 0.95, 0.97), vec3(1.00, 1.00, 1.00),
    vec3(1.000, 1.000, 1.000), vec3(1.000, 0.900, 0.800), vec3(0.850, 1.000, 0.900), vec3(1.000, 0.950, 0.750),
    vec3(1.000, 0.700, 0.700), vec3(1.000, 1.000, 1.000), vec3(0.900, 1.000, 0.700), vec3(1.000, 1.000, 1.000),
    vec3(0.950, 0.900, 1.000));
const vec3 G_VAPOR[GALAXY_STYLES] = vec3[](
    vec3(1.00, 0.85, 1.00), vec3(0.55, 0.65, 1.00), vec3(0.70, 1.00, 0.85), vec3(1.00, 0.80, 0.55),
    vec3(0.75, 0.95, 1.00), vec3(0.70, 0.70, 0.74), vec3(1.00, 1.00, 1.00), vec3(1.00, 1.00, 1.00),
    vec3(0.600, 0.600, 0.650), vec3(1.000, 0.800, 0.700), vec3(0.750, 1.000, 0.800), vec3(1.000, 0.900, 0.600),
    vec3(0.900, 0.400, 0.400), vec3(1.000, 1.000, 1.000), vec3(0.800, 1.000, 0.500), vec3(1.000, 1.000, 1.000),
    vec3(0.900, 0.850, 1.000));

int galaxy_style(vec4 A) { return clamp(int(A.x + 0.5) % 32, 0, GALAXY_STYLES - 1); }

// 0 = Classic, 1 = Deep Nebula, 2 = Spiral Galaxies, 3 = Cosmic Silk, 4 = Constellations.
int galaxy_look(vec4 A) { return int(A.x + 0.5) / 32 % 16; }
float galaxy_see_through(vec4 A) { return float(int(A.x + 0.5) / 512 % 128) * 0.01; }

// 0 = Simple, 1 = Neon, 2 = Plasma, 3 = Crystal.
int galaxy_outline(vec4 A) { return int(A.x + 0.5) / 65536; }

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
    float v = g_fbm(vec2(q.x * 0.5 - phase * 0.8, q.y * 2.6) + w * 2.2, 0.0);
    float bands = 0.6 + 0.4 * sin(q.y * 9.0 + w.y * 8.0 - phase * 2.0);
    return clamp(smoothstep(0.45, 0.85, v) * bands, 0.0, 1.0);
}

// ---- looks 1..4 (GalaxyLooks.java draws the same patterns for the settings preview) ----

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
vec3 look_nebula(vec2 p, float t, int st) {
    float per = GALAXY_PERIOD * 1.5;
    vec2 q = p * 1.5;
    vec2 w = vec2(g_fbmN(q + vec2(t * 0.020, t * 0.012), per, 3), g_fbmN(q + vec2(5.0, 1.3) - vec2(t * 0.016, -t * 0.02), per, 3));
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

// 2: whole spiral galaxies floating in deep space.
vec3 look_spiral(vec2 p, float t, int st) {
    float per = GALAXY_PERIOD * 2.0;
    float bg = g_fbmN(p * 2.0, per, 4);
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
        float ph = ang * 2.0 + log(rr + 0.04) * 4.6 + t * 0.10;
        float n = g_fbmN(q * 11.0 + h * 50.0, 0.0, 4);
        float arm = 0.5 + 0.5 * cos(ph + (n - 0.5) * 1.1);
        arm = arm * arm;
        float lane = smoothstep(0.75, 1.0, 0.5 + 0.5 * cos(ph + 1.15 + (n - 0.5)));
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
vec3 look_silk(vec2 p, float t, int st) {
    vec2 a = p * 3.1415927 * 1.5;
    for (int i = 1; i < 5; i++) {
        float k = float(i);
        a.x += 0.85 / k * sin(k * a.y + t * 0.16 + k * 1.3);
        a.y += 0.85 / k * cos(k * a.x + t * 0.13 + k * 2.1);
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
vec3 look_constellation(vec2 p, float t, int st) {
    float bg = g_fbmN(p * 2.0 + vec2(t * 0.01, 0.0), GALAXY_PERIOD * 2.0, 4);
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

vec3 galaxy_look_color(vec2 uv, float t, vec4 A, vec4 B, vec4 C, vec4 D) {
    int st = galaxy_style(A), lk = galaxy_look(A);
    vec2 look = C.w > 0.5 ? vec2(B.y * GALAXY_PERIOD, (0.5 - B.z) * 6.0) : vec2(0.0);
    vec2 p = uv + look;
    vec3 col = lk == 1 ? look_nebula(p, t, st) : lk == 2 ? look_spiral(p, t, st) : lk == 3 ? look_silk(p, t, st) : look_constellation(p, t, st);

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
    if (st == 7) col = g_hue_rotate(col, t * 0.6 + uv.x * 0.8 + B.y * 6.2831853);
    // Soft shoulder: bright parts keep their colour instead of clipping to flat white.
    if (st != 5) col = mix(col, 1.0 - exp(-col * 1.25), smoothstep(0.55, 1.6, max(col.r, max(col.g, col.b))));
    return col * A.y;
}

// clip: interpolated clip-space position of the fragment.
vec3 galaxy_color(vec4 clip, vec4 A, vec4 B, vec4 C, vec4 D) {
    int st = galaxy_style(A);
    vec2 ndc = clip.xy / clip.w;
    float aspect = ScreenSize.x / max(ScreenSize.y, 1.0);
    vec2 uv = vec2(ndc.x * aspect, ndc.y);
    float t = galaxy_time();

    if (galaxy_look(A) > 0) return galaxy_look_color(uv, t, A, B, C, D);

    // Follow look: turning right scrolls to the part of the galaxy on your right,
    // looking up shows the part above. Still: fixed like a looping gif.
    vec2 look = C.w > 0.5 ? vec2(B.y * GALAXY_PERIOD, (0.5 - B.z) * 6.0) : vec2(0.0);
    vec2 p = uv + look;

    float gy = clamp((uv.y + uv.x * 0.35) * 0.9 + 0.55, 0.0, 1.0);
    vec3 col = mix(G_LOW[st], G_HIGH[st], smoothstep(0.0, 1.0, gy));

    float per = GALAXY_PERIOD * 1.5;
    vec2 q = p * 1.5;
    vec2 warp = vec2(g_fbm(q + vec2(t * 0.04, t * 0.025), per),
                     g_fbm(q + vec2(-t * 0.035, t * 0.05) + 5.2, per));
    float neb = g_fbm(q + warp * 1.8 + vec2(t * 0.015, -t * 0.01), per);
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

// Pixels to the nearest transparent texel (outline of a flat item sprite). Edges further than reach are ignored.
float galaxy_alpha_edge_px(sampler2D tex, vec2 uv, float reach) {
    vec2 size = vec2(textureSize(tex, 0));
    vec2 tc = uv * size;
    vec2 cell = floor(tc);
    vec2 f = tc - cell;
    vec2 w = max(fwidth(tc), vec2(1e-5));
    float best = 1e4;
    for (int x = -1; x <= 1; x++) {
        for (int y = -1; y <= 1; y++) {
            if (x == 0 && y == 0) continue;
            float dx = x > 0 ? (1.0 - f.x) : (x < 0 ? f.x : 0.0);
            float dy = y > 0 ? (1.0 - f.y) : (y < 0 ? f.y : 0.0);
            float d = length(vec2(dx / w.x, dy / w.y));
            // Only edges close enough to draw the outline matter: most pixels skip all 8 texture reads.
            if (d >= min(best, reach)) continue;
            if (textureLod(tex, (cell + vec2(x, y) + 0.5) / size, 0.0).a > 0.1) continue;
            best = d;
        }
    }
    return best;
}

// Pixel size a glow should have at this resolution (1 = 1080p).
#define GALAXY_GLOW_PX 30.0         // width of the soft edge glow on looks 1..4, at 1080p
#define GALAXY_FAR 1e4
float galaxy_px_scale() { return max(ScreenSize.y / 1080.0, 0.5); }

// Classic with the Simple outline is drawn exactly as it always was.
bool galaxy_modern(vec4 A) { return galaxy_look(A) > 0 || galaxy_outline(A) > 0; }

// How far an edge effect reaches inwards, in pixels.
float galaxy_reach_px(vec4 A) {
    return (galaxy_outline(A) == 0 ? GALAXY_GLOW_PX : 46.0) * galaxy_px_scale();
}

// Edge distances are kept in pairs: x = to the outer rim (sky or world behind it), y = to an inner edge (the next side
// of the same box is visible behind it).
vec2 galaxy_nearest(vec2 a, float dist, bool inner) {
    return inner ? vec2(a.x, min(a.y, dist)) : vec2(min(a.x, dist), a.y);
}

// Derivatives of the surface position (camera at 0,0,0) along the two axes of a coordinate on that surface.
void galaxy_axes(vec3 pos, vec2 c, out vec3 du, out vec3 dv) {
    vec3 px = dFdx(pos), py = dFdy(pos);
    vec2 cx = dFdx(c), cy = dFdy(c);
    float det = cx.x * cy.y - cx.y * cy.x;
    det = abs(det) < 1e-12 ? 1e-12 : det;
    du = (px * cy.y - py * cx.y) / det;
    dv = (py * cx.x - px * cy.x) / det;
}

// Edges of a box side. On small parts the distance grows faster, so the glow never fills them.
vec2 galaxy_part_edges(vec2 q, vec3 pos, vec4 A) {
    vec2 w = max(fwidth(q), vec2(1e-5));
    vec2 size = 1.0 / w;
    if (min(size.x, size.y) < 12.0) return vec2(GALAXY_FAR);
    vec3 du, dv;
    galaxy_axes(pos, q, du, dv);
    float px = galaxy_px_scale(), l = 2.6 * px;
    float k = max(1.0, galaxy_reach_px(A) / (0.24 * min(size.x, size.y)));
    vec4 d = vec4(q.x / w.x, (1.0 - q.x) / w.x, q.y / w.y, (1.0 - q.y) / w.y);
    d = mix(l + (d - l) * k, d, lessThan(d, vec4(l)));
    // The neighbouring side of a box points the way we leave this one: it is visible if it faces the camera.
    float fu = dot(du, -pos), fv = dot(dv, -pos);
    vec2 e = vec2(GALAXY_FAR);
    e = galaxy_nearest(e, d.x, fu < 0.0);
    e = galaxy_nearest(e, d.y, fu > 0.0);
    e = galaxy_nearest(e, d.z, fv < 0.0);
    return galaxy_nearest(e, d.w, fv > 0.0);
}

// Edges of a flat item: borders between solid and transparent texels.
vec2 galaxy_sprite_edges(sampler2D tex, vec2 uv, vec4 A) {
    float reach = galaxy_reach_px(A);
    float d = galaxy_alpha_edge_px(tex, uv, reach);
    // Items seen from far away: shorter glow and a dimmer line, or a small sword would be one white blob.
    vec2 tc = uv * vec2(textureSize(tex, 0));
    float texel = 1.0 / max(max(length(dFdx(tc)), length(dFdy(tc))), 1e-5);
    d = d * max(1.0, reach / (2.5 * texel)) + 3.0 * galaxy_px_scale() * (1.0 - smoothstep(4.0, 12.0, texel));
    return vec2(d, GALAXY_FAR);
}

// True for the side faces of flat (extruded) items: the quad covers one texel or less in one direction.
bool galaxy_is_side_quad(sampler2D tex, vec2 uv, vec2 quad) {
    vec2 tc = uv * vec2(textureSize(tex, 0));
    vec2 gx = dFdx(tc), gy = dFdy(tc), qx = dFdx(quad), qy = dFdy(quad);
    float det = qx.x * qy.y - qx.y * qy.x;
    if (abs(det) < 1e-9) return true;
    // Texels covered along the quad's own two axes.
    vec2 du = (gx * qy.y - gy * qx.y) / det;
    vec2 dv = (gy * qx.x - gx * qy.x) / det;
    return min(length(du), length(dv)) < 1.05;
}

// Adds the outline and its glow to col. solid: raised where the outline should not be see-through.
vec3 galaxy_edge_light(vec3 col, vec2 edges, vec3 pos, vec4 clip, vec4 A, vec4 B, vec4 D, out float solid) {
    int st = galaxy_style(A), kind = galaxy_outline(A);
    float t = galaxy_time(), px = galaxy_px_scale();
    vec2 at = clip.xy / clip.w;
    vec3 glowCol = G_GLOW[st], lineCol = mix(G_LINE[st], G_GLOW[st], 0.25);
    if (st == 7) {
        glowCol = g_hue_rotate(vec3(0.95, 0.42, 0.90), t * 0.6 + B.y * 6.2831853 + at.x * 1.5);
        lineCol = mix(vec3(1.0), glowCol, 0.45);
    }
    float power = D.w;
    vec2 e = edges / px;                 // in 1080p pixels
    float line, near, wide;
    if (kind == 0) {
        float m = min(e.x, e.y);
        float x = clamp(1.0 - m / GALAXY_GLOW_PX, 0.0, 1.0);
        line = 1.0 - smoothstep(1.1, 2.3, m);
        near = 0.0;
        wide = x * x * x * 0.62 * (0.88 + 0.24 * sin(at.x * 5.0 + at.y * 4.0 - t * 1.1));
    } else if (kind == 1) {
        // Neon: a white-hot tube on the rim with a tight and a wide bloom. Inner edges are thin and dim.
        float hum = 0.93 + 0.07 * sin(t * 2.3) + 0.10 * sin(at.x * 5.0 + at.y * 4.0 - t * 1.3);
        line = max(1.0 - smoothstep(2.0, 4.0, e.x), 0.34 * (1.0 - smoothstep(0.4, 1.6, e.y)));
        near = (1.25 * exp(-e.x / 7.0) + 0.22 * exp(-e.y / 4.0)) * hum;
        wide = (exp(-e.x / 17.0) * smoothstep(46.0, 25.0, e.x) + 0.10 * exp(-e.y / 10.0)) * 0.70 * hum;
        lineCol = mix(lineCol, vec3(1.0), 0.72);
    } else if (kind == 2) {
        // Plasma: the glow licks inwards like flames and bright charges run along the rim.
        vec2 q = vec2(at.x * ScreenSize.x / max(ScreenSize.y, 1.0), at.y);
        float n = g_fbmN(q * 9.0 + vec2(t * 0.25, -t * 0.55), 0.0, 3);
        float n2 = g_noise(q * 26.0 + vec2(-t * 1.1, t * 0.8), 0.0);
        float reach = 5.0 + 40.0 * smoothstep(0.30, 0.78, n) * (0.65 + 0.35 * n2);
        float x = clamp(1.0 - e.x / reach, 0.0, 1.0);
        float charge = pow(0.5 + 0.5 * sin((q.x * 0.8 + q.y) * 9.0 - t * 2.4 + n * 5.0), 6.0);
        line = max(1.0 - smoothstep(1.2 + 1.4 * charge, 2.6 + 2.2 * charge, e.x), 0.28 * (1.0 - smoothstep(0.4, 1.6, e.y)));
        near = x * x * (0.55 + 0.9 * charge) + 0.18 * exp(-e.y / 4.0);
        wide = x * 0.38;
        lineCol = mix(lineCol, vec3(1.0), 0.35 + 0.6 * charge);
    } else {
        // Crystal: a polished glass bevel. A crisp bright rim, a second hairline inside it and a gleam sweeping past.
        float sweep = fract((at.x + at.y * 0.7) * 0.42 - t * 0.16);
        float gleam = exp(-pow((sweep - 0.5) * 11.0, 2.0));
        float bevel = 1.0 - smoothstep(7.0, 9.0, e.x);
        float hair = smoothstep(6.4, 7.4, e.x) * (1.0 - smoothstep(8.0, 9.2, e.x));
        line = max(max(1.0 - smoothstep(1.3, 2.4, e.x), hair * (0.35 + 0.5 * gleam)), 0.30 * (1.0 - smoothstep(0.4, 1.5, e.y)));
        near = bevel * (0.30 + 0.85 * gleam) + 0.12 * exp(-e.y / 4.0);
        wide = exp(-e.x / 13.0) * 0.30 * smoothstep(46.0, 25.0, e.x);
        lineCol = mix(lineCol, vec3(1.0), 0.45 + 0.5 * gleam);
    }
    line = clamp(line * min(power, 1.0), 0.0, 1.0);
    if (st == 5) {
        col = mix(col, glowCol, clamp((near + wide) * power * 0.75, 0.0, 0.9));
        lineCol = vec3(0.05);
    } else {
        vec3 light = glowCol * (near * 0.95 + wide) * power;
        col = kind == 0 ? col + light : col + light * (1.0 - 0.35 * clamp(col, 0.0, 1.0));
        lineCol = mix(lineCol, vec3(1.0), clamp(power - 1.0, 0.0, 1.0));
    }
    solid = clamp(line + near, 0.0, 1.0);
    return mix(col, lineCol, line);
}

// The arm, body or item itself is see-through, never just the galaxy on it: the original texture is not mixed back in.
// Render types without blending ignore the alpha.
vec4 galaxy_finish(vec4 original, vec3 col, float solid, vec4 A) {
    float alpha = original.a;
#ifndef OIT_ACCUMULATE
    float see = galaxy_see_through(A);
    // Hide the far side of the arm and body, or its outline would show through the near side.
    if (see > 0.0 && !gl_FrontFacing) discard;
    float lum = max(col.r, max(col.g, col.b));
    if (galaxy_style(A) == 5) lum = 1.0 - lum;
    solid = max(solid, 0.6 * smoothstep(0.08, 0.80, lum));
    alpha *= (1.0 - see * (1.0 - solid));
#endif
    return vec4(col, alpha);
}

vec3 galaxy_classic(vec4 clip, float shade, float edgePx, vec4 A, vec4 B, vec4 C, vec4 D) {
    int st = galaxy_style(A);
    vec3 col = galaxy_color(clip, A, B, C, D);
    col *= mix(0.6, 1.08, shade);
    // Outline is only the thin edge line: no glow bleeding into the rest of the model.
    float line = 1.0 - smoothstep(GALAXY_LINE_PX, GALAXY_LINE_PX + 1.0, edgePx);
    vec3 lineCol = G_LINE[st];
    if (st == 7) lineCol = mix(vec3(1.0), g_hue_rotate(vec3(0.95, 0.42, 0.90), galaxy_time() * 0.6 + B.y * 6.2831853), 0.3);
    // Outline brightness D.w (0..2): below 1 fades the line out, above 1 pushes it to full white (black on Void).
    lineCol = mix(lineCol, st == 5 ? vec3(0.0) : vec3(1.0), clamp(D.w - 1.0, 0.0, 1.0));
    return mix(col, lineCol, line * min(D.w, 1.0));
}

vec4 galaxy_modern_pixel(vec4 original, vec4 clip, vec4 surface, vec2 edges, bool side, vec4 A, vec4 B, vec4 C, vec4 D) {
    if (C.z < 0.5) edges = vec2(GALAXY_FAR);   // outline turned off
    vec3 col = galaxy_color(clip, A, B, C, D) * mix(0.62, 1.12, surface.x);
    // Thickness of flat items: tinted like the edge of a glass pane when a fancy outline is on.
    if (side && galaxy_outline(A) > 0 && C.z > 0.5 && galaxy_style(A) != 5) col = col * 0.8 + G_GLOW[galaxy_style(A)] * 0.16 * D.w;
    float solid;
    col = galaxy_edge_light(col, edges, surface.yzw, clip, A, B, D, solid);
    return galaxy_finish(original, col, solid, A);
}

// ---- what the patched shaders call ----
// original: what the game would have drawn. surface: (shade 0..1, position with the camera at 0,0,0).

vec4 galaxy_part_pixel(vec4 original, vec4 clip, vec2 quad, vec4 surface, vec4 A, vec4 B, vec4 C, vec4 D) {
    if (galaxy_modern(A)) return galaxy_modern_pixel(original, clip, surface, galaxy_part_edges(quad, surface.yzw, A), false, A, B, C, D);
    return galaxy_finish(original, galaxy_classic(clip, surface.x, C.z < 0.5 ? GALAXY_FAR : galaxy_quad_edge_px(quad), A, B, C, D), 0.0, A);
}

vec4 galaxy_item_pixel(vec4 original, sampler2D tex, vec4 clip, vec2 quad, vec2 uv, vec4 surface, vec4 A, vec4 B, vec4 C, vec4 D) {
    if (galaxy_modern(A)) {
        bool side = galaxy_is_side_quad(tex, uv, quad);
        vec2 edges = vec2(GALAXY_FAR);
        if (!side) edges = min(galaxy_part_edges(quad, surface.yzw, A), galaxy_sprite_edges(tex, uv, A));
        else surface.x *= 0.8;
        return galaxy_modern_pixel(original, clip, surface, edges, side, A, B, C, D);
    }
    float shade = surface.x, edgePx = GALAXY_FAR;
    if (galaxy_is_side_strip(tex, uv)) shade *= 0.8;   // no outline on the thin sides of flat items
    else if (C.z > 0.5) edgePx = min(galaxy_alpha_edge_px(tex, uv, GALAXY_LINE_PX + 1.0), galaxy_quad_edge_px(quad));
    return galaxy_finish(original, galaxy_classic(clip, shade, edgePx, A, B, C, D), 0.0, A);
}
