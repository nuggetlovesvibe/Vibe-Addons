// Vibe Addons' Screen Filters and Motion Blur, shared by both Minecraft versions.

float vibe_luma(vec3 c) {
    return dot(c, vec3(0.2126, 0.7152, 0.0722));
}

float vibe_grain(vec2 p) {
    vec3 q = fract(vec3(p.xyx) * 0.1031);
    q += dot(q, q.yzx + 33.33);
    return fract((q.x + q.y) * q.z);
}

// Keeps only what is brighter than the threshold, with a soft knee.
vec3 vibe_bright(vec3 c, float threshold) {
    float l = vibe_luma(c);
    return c * smoothstep(threshold, threshold + 0.25, l);
}

// Pulls colours that got too strong back towards grey instead of cutting them off, so a blue sky doesn't turn cyan.
vec3 vibe_fit(vec3 c) {
    float l = clamp(vibe_luma(c), 0.0, 1.0);
    float hi = max(c.r, max(c.g, c.b));
    float lo = min(c.r, min(c.g, c.b));
    if (hi > 1.0) c = l + (c - l) * (1.0 - l) / max(hi - l, 0.0001);
    if (lo < 0.0) c = l + (c - l) * l / max(l - lo, 0.0001);
    return c;
}

// Look: brightness, contrast, saturation, warmth. Lens: vignette, grain, colour split, sharpen. Tint: rgb, amount.
vec3 vibe_grade(vec3 c, vec2 uv, vec4 look, vec4 tint, float vignette, float grain, float time) {
    // Brightening lifts the dark parts and leaves white where it is.
    c = look.x > 1.0 ? 1.0 - pow(1.0 - clamp(c, 0.0, 1.0), vec3(look.x)) : c * look.x;
    c = (c - 0.5) * look.y + 0.5;
    c = mix(vec3(vibe_luma(c)), c, look.z);
    c *= vec3(1.0 + look.w * 0.18, 1.0 + look.w * 0.02, 1.0 - look.w * 0.18);
    c = vibe_fit(c);
    c = mix(c, min(vibe_luma(c) * tint.rgb * 1.3, 1.0), tint.a);
    vec2 q = uv - 0.5;
    c *= 1.0 - vignette * smoothstep(0.12, 0.62, dot(q, q) * 1.6);
    c += (vibe_grain(uv * 913.0 + time) - 0.5) * grain;
    return clamp(c, 0.0, 1.0);
}
