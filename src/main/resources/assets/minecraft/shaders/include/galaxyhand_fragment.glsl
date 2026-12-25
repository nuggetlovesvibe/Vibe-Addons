#version 330

// Galaxy Hand – fragment helpers. Needs <minecraft:globals.glsl> (GameTime, ScreenSize).
// Live settings come from the mod (see galaxyhand_vertex.glsl):
//   A = (style, brightness, vaporPhase, vaporOpacity)
//   B = (galaxyOpacity, yaw 0..1, pitch 0..1, valid)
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

int galaxy_style(vec4 A) { return clamp(int(A.x + 0.5), 0, GALAXY_STYLES - 1); }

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
            float dx = x > 0 ? (1.0 - f.x) : (x < 0 ? f.x : 0.0);
            float dy = y > 0 ? (1.0 - f.y) : (y < 0 ? f.y : 0.0);
            float d = length(vec2(dx / w.x, dy / w.y));
            // Only edges close enough to draw the outline matter: most pixels skip all 8 texture reads.
            if (d >= min(best, GALAXY_LINE_PX + 1.0)) continue;
            if (textureLod(tex, (cell + vec2(x, y) + 0.5) / size, 0.0).a > 0.1) continue;
            best = d;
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
    vec3 glowCol = G_GLOW[st];
    vec3 lineCol = G_LINE[st];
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
