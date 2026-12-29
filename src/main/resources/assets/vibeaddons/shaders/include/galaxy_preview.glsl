// Pictures for the Galaxy Hand settings: the same designs your hand gets, drawn by the graphics card.
// Needs <minecraft:galaxyhand_designs.glsl>.
// ModelViewMat columns = the settings A, B, C and D, ColorModulator = (outline colour, outline brightness 0..2),
// ModelOffset = (which picture, width, height in pixels), TextureMat columns: 0 = (second outline colour, outline style or
// -1 for none), 1 = pictures 1 and 2: (columns, rows, how many, corner radius), picture 3: (shape before, shape now, how far
// the change is, see-through).

// The part of each design that shows up best on a small picture: middle x and y, height.
const vec3 PREVIEW_VIEW[16] = vec3[](
    vec3(0.0, 0.0, 1.10), vec3(0.0, 0.0, 1.00), vec3(0.24, 0.27, 0.55), vec3(0.0, 0.0, 0.70),
    vec3(0.0, 0.0, 0.60), vec3(0.0, 0.0, 0.55), vec3(0.0, 0.0, 0.60), vec3(0.0, 0.2, 0.75),
    vec3(0.2, 0.25, 0.75), vec3(0.0, 0.1, 0.52), vec3(0.0, 0.0, 0.60), vec3(0.0, 0.0, 0.42),
    vec3(0.0, 0.0, 0.50), vec3(0.0, 0.0, 0.70), vec3(0.372, 0.37, 0.50), vec3(0.0, 0.0, 0.62));

// A little sword, one row of 16 dots per number, from the top.
const int PREVIEW_SWORD[16] = int[](0xE000, 0xF000, 0x7800, 0x3C00, 0x1E00, 0x0F00, 0x0780, 0x03C0, 0x01E6, 0x00FE, 0x007C, 0x00F8, 0x01DC, 0x018E, 0x0007, 0x0003);

bool preview_dot(ivec2 c) {
    return c.x >= 0 && c.y >= 0 && c.x < 16 && c.y < 16 && (PREVIEW_SWORD[c.y] >> c.x & 1) == 1;
}

// Distance from p to the box a..b, negative inside.
float preview_box(vec2 p, vec2 a, vec2 b) {
    vec2 d = abs(p - (a + b) * 0.5) - (b - a) * 0.5;
    return length(max(d, 0.0)) + min(max(d.x, d.y), 0.0);
}

float preview_side(vec2 p, vec2 a, vec2 b) { return (b.x - a.x) * (p.y - a.y) - (b.y - a.y) * (p.x - a.x); }

// The card is 140 by 180, y down. x = distance to the outside of the shape (negative inside), y = brightness of the side.
vec2 preview_shape(int kind, vec2 p) {
    if (kind == 1) {
        // Whole body, seen from the front.
        float head = preview_box(p, vec2(50.0, 10.0), vec2(90.0, 50.0)), torso = preview_box(p, vec2(50.0, 50.0), vec2(90.0, 110.0));
        float arms = min(preview_box(p, vec2(30.0, 50.0), vec2(50.0, 110.0)), preview_box(p, vec2(90.0, 50.0), vec2(110.0, 110.0)));
        float legs = min(preview_box(p, vec2(50.0, 110.0), vec2(70.0, 170.0)), preview_box(p, vec2(70.0, 110.0), vec2(90.0, 170.0)));
        float d = min(min(head, torso), min(arms, legs));
        return vec2(d, head <= 0.0 ? 1.0 : torso <= 0.0 ? 0.82 : arms <= 0.0 ? 0.70 : p.x < 70.0 ? 0.62 : 0.58);
    }
    if (kind == 2) {
        // Held item: the sword, with a darker copy behind it for depth.
        const float S = 7.0;
        vec2 q = (p - vec2(13.0, 32.0)) / S;
        float d = 1e4, front = 0.0;
        for (int layer = 0; layer < 2; layer++) {
            vec2 o = q - (layer == 0 ? vec2(0.0) : vec2(0.45, 0.55));
            ivec2 c = ivec2(floor(o));
            bool in_ = preview_dot(c);
            if (in_ && layer == 0) front = 1.0;
            float e = 1e4;
            for (int y = -2; y <= 2; y++) for (int x = -2; x <= 2; x++) {
                ivec2 n = c + ivec2(x, y);
                if (preview_dot(n) != in_) e = min(e, max(preview_box(o, vec2(n), vec2(n) + 1.0), 0.0));
            }
            e *= S;
            d = min(d, in_ ? -e : e);
        }
        return vec2(d, front > 0.5 ? 0.92 : 0.35);
    }
    // Hand: the arm from below, three sides of it.
    const vec2 RIM[6] = vec2[](vec2(22.0, 84.0), vec2(43.0, 66.0), vec2(90.0, 45.0), vec2(132.0, 227.0), vec2(108.0, 246.0), vec2(64.0, 266.0));
    const vec2 NEAR = vec2(66.0, 64.0);
    float d = 1e4, s = 1.0;
    for (int i = 0; i < 6; i++) {
        vec2 a = RIM[i], b = RIM[(i + 1) % 6], e = b - a, w = p - a;
        d = min(d, length(w - e * clamp(dot(w, e) / dot(e, e), 0.0, 1.0)));
        if (preview_side(p, a, b) < 0.0) s = -1.0;
    }
    bool top = preview_side(p, RIM[0], NEAR) < 0.0 && p.x < NEAR.x || preview_side(p, NEAR, RIM[2]) < 0.0 && p.x >= NEAR.x;
    return vec2(s > 0.0 ? -d : d, top ? 1.0 : preview_side(p, NEAR, RIM[4]) > 0.0 ? 0.82 : 0.58);
}

vec4 preview_model(vec2 p, vec4 A, vec4 B, vec4 C, vec4 D) {
    int before = int(TextureMat[1].x + 0.5), now = int(TextureMat[1].y + 0.5), kind = int(floor(TextureMat[0].w + 0.5));
    float go = TextureMat[1].z, spark = 0.0, t = B.x, power = ColorModulator.a;
    int which = now;
    if (go < 1.0) {
        // Changing shape: a sparkling front sweeps down the card.
        float key = p.y / 180.0 + (g_hash(floor(p / 4.0)) - 0.5) * 0.3, front = go * 1.3 - 0.15;
        which = key < front ? now : before;
        spark = 1.0 - smoothstep(0.0, 0.05, abs(key - front));
    }
    vec2 shape = preview_shape(which, p);
    float run = (p.x + p.y) * 0.045 - t * 2.2;
    vec3 tint = kind == 2 ? mix(ColorModulator.rgb, TextureMat[0].rgb, smoothstep(0.15, 0.85, 0.5 + 0.5 * sin(run))) : ColorModulator.rgb;
    float pulse = kind == 2 ? 0.62 + 0.75 * pow(0.5 + 0.5 * sin(run * 2.0 + 1.2), 3.0) : 1.0;
    float line = kind < 0 ? 0.0 : smoothstep(1.35, 0.45, abs(shape.x)) * min(power, 1.0);
    vec3 tube = kind > 0 && galaxy_style(A) != 5 ? mix(tint, vec3(1.0), 0.55) : tint;
    if (shape.x > 0.0) {
        float near = clamp(1.0 - shape.x / 22.0, 0.0, 1.0);
        float glow = kind > 0 ? clamp((0.50 * near * near + 0.40 * pow(near, 6.0)) * power * pulse, 0.0, 1.0) : 0.0;
        return vec4(mix(tint, tube, line), max(glow, line));
    }
    vec2 uv = vec2(0.35 + p.x / 140.0 * 1.1, 0.15 - p.y / 180.0 * 1.3);
    vec3 col = galaxy_color_at(uv, A, B, C, D) * mix(0.62, 1.12, shape.y);
    if (kind > 0) col += tint * 0.30 * pow(clamp(1.0 + shape.x / 9.0, 0.0, 1.0), 2.0) * min(power, 1.5) * pulse;
    col = mix(col, tube, max(line, spark));
    // Same as galaxy_finish.
    float lum = max(col.r, max(col.g, col.b));
    float solid = max(max(line, spark), 0.6 * smoothstep(0.08, 0.80, galaxy_style(A) == 5 ? 1.0 - lum : lum));
    return vec4(col, 1.0 - TextureMat[1].w * (1.0 - solid));
}

vec4 galaxy_preview() {
    vec4 A = ModelViewMat[0], B = ModelViewMat[1], C = ModelViewMat[2], D = ModelViewMat[3];
    int picture = int(ModelOffset.x + 0.5);
    vec2 size = ModelOffset.yz, at = gl_FragCoord.xy;      // y down: the first row of a picture is its top
    if (picture == 0) {
        vec2 uv = at / size * 2.0 - 1.0;
        return vec4(galaxy_color_at(vec2(uv.x * size.x / size.y, -uv.y), A, B, C, D), 1.0);
    }
    if (picture == 3) return preview_model(at * vec2(140.0, 180.0) / size, A, B, C, D);

    // A grid of small pictures: 1 = every design in your colour, 2 = every colour.
    vec2 cell = size / TextureMat[1].xy, in_ = mod(at, cell);
    int i = int(at.x / cell.x) + int(at.y / cell.y) * int(TextureMat[1].x + 0.5);
    if (i >= int(TextureMat[1].z + 0.5)) return vec4(0.0);
    vec2 corner = max(abs(in_ - cell * 0.5) - cell * 0.5 + TextureMat[1].w, 0.0);
    float alpha = clamp(TextureMat[1].w - length(corner) + 0.5, 0.0, 1.0);
    vec2 uv = (in_ - cell * 0.5) / cell.y * vec2(1.0, -1.0);
    if (picture == 2) {
        A.x = float(i + 32 * 3);
        return vec4(galaxy_color_at(uv * 0.55 + vec2(0.1, 0.05), A, B, C, D), alpha);
    }
    A.x = float(galaxy_style(A) + 32 * i);
    vec3 view = PREVIEW_VIEW[min(i, 15)];
    uv = uv * view.z + view.xy;
    // These two are about one thing in the middle: follow it instead of letting it drift out of the picture.
    if (i == 14) uv += galaxy_flow(A, C) * 0.020;
    if (i == 2) uv += galaxy_flow(A, C) * 0.040;
    return vec4(galaxy_color_at(uv, A, B, C, D), alpha);
}
