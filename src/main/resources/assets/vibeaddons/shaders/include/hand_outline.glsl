// Galaxy Hand outline: one line around the whole first-person arm and item.
// The game clears the depth buffer right before it draws your hand, so every pixel with a depth belongs to the hand.
// Drawn in two steps: hand_tiles notes for every tile of the screen whether it holds hand, empty pixels or both, then
// only the tiles near an edge are drawn. The rest of the screen never runs the outline at all.
// ColorModulator = (main colour, outline brightness 0..2), ModelOffset = (style, seconds, tile size in pixels),
// first column of TextureMat = second colour (Flow only).

bool hand_at(sampler2D depth, ivec2 p, ivec2 last) {
    return texelFetch(depth, clamp(p, ivec2(0), last), 0).r > 0.0;
}

vec4 hand_outline(sampler2D depth) {
    ivec2 last = textureSize(depth, 0) - 1;
    ivec2 p = ivec2(gl_FragCoord.xy);
    float px = max(float(last.y + 1) / 1080.0, 0.75);
    int style = int(ModelOffset.x + 0.5);
    bool self = hand_at(depth, p, last);
    float reach = (style == 0 ? 3.0 : style == 1 ? 24.0 : 14.0) * px;

    // Most of the screen is nowhere near an edge: find that out with a few reads and stop.
    bool near = false;
    for (int i = 0; i < 16 && !near; i++) {
        float a = float(i) * 0.7853982 + (i < 8 ? 0.0 : 0.3926991);
        near = hand_at(depth, p + ivec2(round(vec2(cos(a), sin(a)) * reach * (i < 8 ? 1.0 : 0.5))), last) != self;
    }
    if (!near) discard;

    // Smoothed coverage: 0.5 exactly on the edge, so a band around 0.5 is a thin line without jagged steps.
    float sigma = 0.8 * px, sum = 0.0, all = 0.0;
    int r = int(ceil(2.0 * sigma));
    for (int x = -r; x <= r; x++) {
        for (int y = -r; y <= r; y++) {
            float w = exp(-float(x * x + y * y) / (2.0 * sigma * sigma));
            all += w;
            if (hand_at(depth, p + ivec2(x, y), last)) sum += w;
        }
    }
    float b = sum / all;
    float line = smoothstep(0.22, 0.85, 4.0 * b * (1.0 - b));

    // Glow and Flow: a soft halo that fades outwards. Nothing is added on top of the galaxy itself.
    float halo = 0.0;
    if (style > 0 && !self) {
        float got = 0.0, total = 0.0;
        for (int i = 0; i < 56; i++) {
            float k = sqrt((float(i) + 0.5) / 56.0), a = float(i) * 2.3999632;
            float w = (1.0 - k) * (1.0 - k) + 0.05;
            total += w;
            if (hand_at(depth, p + ivec2(round(vec2(cos(a), sin(a)) * k * reach)), last)) got += w;
        }
        float g = got / total;
        halo = min(1.0, g * 1.8) * (style == 1 ? 0.8 : 0.4);
    }

    vec3 col = ColorModulator.rgb;
    if (style == 2) {
        vec2 q = gl_FragCoord.xy / float(last.y + 1);
        float wave = 0.5 + 0.5 * sin((q.x - q.y) * 9.0 - ModelOffset.y * 1.8);
        col = mix(col, TextureMat[0].rgb, wave);
    }
    float power = ColorModulator.a;
    float alpha = max(line * min(power, 1.0), halo * power);
    return vec4(col, clamp(alpha, 0.0, 1.0));
}
