// Galaxy Hand outline: one line around the whole first-person arm and item, with light around it for Glow and Flow.
// The game clears the depth buffer right before it draws your hand, so every pixel with a depth belongs to the hand.
// hand_tiles first notes for every tile of the screen whether it holds hand, empty pixels or both, then only the tiles
// near an edge are drawn. The rest of the screen never runs the outline at all.
// ColorModulator = (main colour, outline brightness 0..2), ModelOffset = (style, seconds, tile size in pixels),
// TextureMat columns: 0 = second colour (Flow only), 1 = (how much the light takes on the hand's own colours, how much
// it covers what is behind it). glow: see hand_glow.glsl.
// Returns premultiplied colours: light can add to the picture without covering it.

bool hand_at(sampler2D depth, ivec2 p, ivec2 last) {
    return texelFetch(depth, clamp(p, ivec2(0), last), 0).r > 0.0;
}

// Brightness of the thin line, 0..1.
float hand_line(sampler2D depth, ivec2 p, ivec2 last, float px) {
    // Most pixels are nowhere near an edge: find that out with a few reads and stop.
    bool self = hand_at(depth, p, last), near = false;
    for (int i = 0; i < 8 && !near; i++) {
        float a = float(i) * 0.7853982;
        near = hand_at(depth, p + ivec2(round(vec2(cos(a), sin(a)) * 2.6 * px)), last) != self;
    }
    if (!near) return 0.0;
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
    return smoothstep(0.22, 0.85, 4.0 * b * (1.0 - b));
}

vec4 hand_outline(sampler2D depth, sampler2D glow) {
    ivec2 last = textureSize(depth, 0) - 1, p = ivec2(gl_FragCoord.xy);
    float px = max(float(last.y + 1) / 1080.0, 0.75), t = ModelOffset.y, power = ColorModulator.a;
    int style = int(ModelOffset.x + 0.5);
    vec3 tint = ColorModulator.rgb;
    if (style == 0) {
        float thin = hand_line(depth, p, last, px) * min(power, 1.0);
        if (thin <= 0.0) discard;
        return vec4(tint * thin, thin);
    }

    vec4 around = texture(glow, gl_FragCoord.xy / vec2(last + 1));
    float near = clamp((around.a - 0.012) / 0.45, 0.0, 1.0);        // 1 at the edge, 0 where the light ends
    if (near <= 0.0 || around.a > 0.95) discard;                    // past the light, or deep inside the hand
    float line = around.a > 0.06 ? hand_line(depth, p, last, px) * min(power, 1.0) : 0.0;
    bool self = hand_at(depth, p, last);
    vec2 q = gl_FragCoord.xy / float(last.y + 1);
    float pulse = 1.0;
    if (style == 2) {
        // Two colours chase each other around the hand, brightest where they meet.
        float run = (q.x - q.y) * 7.0 - t * 2.2, wave = 0.5 + 0.5 * sin(run);
        tint = mix(tint, TextureMat[0].rgb, smoothstep(0.15, 0.85, wave));
        pulse = 0.62 + 0.75 * pow(0.5 + 0.5 * sin(run * 2.0 + 1.2), 3.0);
    } else {
        // The light is never quite still.
        pulse = 1.0 + 0.10 * sin(q.x * 23.0 + t * 1.1 + 1.7 * sin(q.y * 17.0 - t * 0.8)) + 0.05 * sin(t * 1.6);
    }
    // The light carries the colours of the hand next to it, at full strength.
    vec3 own = around.rgb / max(around.a, 0.001);
    float top = max(own.r, max(own.g, own.b)), low = min(own.r, min(own.g, own.b));
    own = mix(vec3(top), own, 1.0 + 0.6 * smoothstep(0.02, 0.25, top - low)) / max(top, 0.30);
    vec3 light = mix(tint, clamp(own, 0.0, 1.0), TextureMat[1].x);

    vec3 col;
    float cover;
    if (self) {
        // A little of it falls back onto the rim of the hand.
        float rim = pow(clamp(1.45 - around.a * 2.0, 0.0, 1.0), 2.0) * 0.30 * min(power, 1.5) * pulse;
        col = light * rim;
        cover = rim * 0.5;
    } else {
        float glowing = (0.80 * pow(near, 1.15) + 0.40 * pow(near, 4.0)) * power * pulse;
        // Eight bits are too few for a fade this long: a little noise hides the steps.
        glowing += (fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715)))) - 0.5) / 128.0 * near;
        col = light * max(glowing, 0.0);
        cover = clamp(glowing * TextureMat[1].y, 0.0, 1.0);
    }
    // The line itself is almost white, like the tube of a neon sign.
    vec3 tube = mix(light, vec3(1.0), 0.62 * (1.0 - smoothstep(0.75, 1.0, TextureMat[1].y)));
    return vec4(mix(col, tube, line), mix(cover, 1.0, line));
}
