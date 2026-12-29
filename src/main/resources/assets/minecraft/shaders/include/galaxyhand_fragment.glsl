#version 330

// Galaxy Hand – puts a design on arms, items and bodies.
// Needs <minecraft:globals.glsl> (ScreenSize) and <minecraft:galaxyhand_designs.glsl>, which also explains A, B, C and D.

// clip: interpolated clip-space position of the fragment.
vec3 galaxy_color(vec4 clip, vec4 A, vec4 B, vec4 C, vec4 D) {
    vec2 ndc = clip.xy / clip.w;
    return galaxy_color_at(vec2(ndc.x * ScreenSize.x / max(ScreenSize.y, 1.0), ndc.y), A, B, C, D);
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
#define GALAXY_FAR 1e4
float galaxy_px_scale() { return max(ScreenSize.y / 1080.0, 0.5); }

// How far an edge effect reaches inwards, in pixels.
float galaxy_reach_px(vec4 A) {
    return (galaxy_outline(A) == 0 ? 4.0 : 18.0) * galaxy_px_scale();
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

// The palette's own colour that stands out most from its glow, at full strength.
vec3 g_partner(int st) {
    vec3 all[3] = vec3[](G_LOW[st], G_HIGH[st], G_ACCENT[st]), best = G_GLOW[st];
    float far = -1.0;
    for (int i = 0; i < 3; i++) {
        vec3 c = all[i] / (max(all[i].r, max(all[i].g, all[i].b)) + 0.001);
        float d = distance(c, G_GLOW[st]);
        if (d > far) { far = d; best = c; }
    }
    return best;
}

// Adds the outline to col: a thin line in the colour's own glow tint. solid: raised where it should not be see-through.
// Your own first-person hand has this switched off and gets its line from hand_outline.glsl.
vec3 galaxy_edge_light(vec3 col, vec2 edges, vec4 clip, vec4 A, vec4 B, vec4 D, out float solid) {
    int st = galaxy_style(A), kind = galaxy_outline(A);
    float t = B.x, power = D.w;
    vec2 at = clip.xy / clip.w;
    vec3 tint = st == 5 ? vec3(0.05) : st == 7 ? g_hue_rotate(vec3(0.95, 0.42, 0.90), t * 0.6) : G_GLOW[st];
    if (kind == 2) {
        vec3 to = st == 5 ? vec3(0.5) : st == 7 ? g_hue_rotate(tint, 1.6) : g_partner(st);
        tint = mix(tint, to, 0.5 + 0.5 * sin((at.x - at.y) * 9.0 - t * 1.8));
    }
    vec2 e = edges / galaxy_px_scale();   // in 1080p pixels
    float line = max(1.0 - smoothstep(0.7, 1.7, e.x), 0.15 * (1.0 - smoothstep(0.3, 1.3, e.y)));
    float glow = kind == 0 ? 0.0 : exp(-e.x / 5.0) * (kind == 1 ? 0.35 : 0.22);
    line = clamp(line * min(power, 1.0), 0.0, 1.0);
    solid = clamp(line + glow, 0.0, 1.0);
    return mix(col, clamp(tint, 0.0, 1.0), max(line, clamp(glow * power, 0.0, 1.0)));
}

// The arm, body or item itself is see-through, never just the galaxy on it: the original texture is not mixed back in.
// Render types without blending ignore the alpha.
vec4 galaxy_finish(vec4 original, vec3 col, float solid, vec4 A) {
    float alpha = original.a;
#ifndef OIT_ACCUMULATE
    float see = galaxy_see_through(A);
    float lum = max(col.r, max(col.g, col.b));
    if (galaxy_style(A) == 5) lum = 1.0 - lum;
    solid = max(solid, 0.6 * smoothstep(0.08, 0.80, lum));
    if (galaxy_look(A) > 4) solid = max(solid, smoothstep(0.55, 0.95, lum));
    alpha *= (1.0 - see * (1.0 - solid));
#endif
    return vec4(col, alpha);
}

vec4 galaxy_pixel(vec4 original, vec4 clip, float shade, vec2 edges, vec4 A, vec4 B, vec4 C, vec4 D) {
#ifndef OIT_ACCUMULATE
    // See-through: hide the far side of the arm and body, or its outline would show through the near side.
    // Done before the galaxy is worked out, which is what costs the time.
    if (!gl_FrontFacing && galaxy_see_through(A) > 0.0) {
        discard;
        return original;
    }
#endif
    if (C.z < 0.5) edges = vec2(GALAXY_FAR);   // outline turned off
    vec3 col = galaxy_color(clip, A, B, C, D);
    float lit = mix(0.62, 1.12, shade);
    // Lava, lightning and the like shine by themselves: their brightest parts look the same on every side.
    if (galaxy_look(A) > 4) lit = mix(lit, 1.08, smoothstep(0.55, 0.95, max(col.r, max(col.g, col.b))));
    col *= lit;
    float solid;
    col = galaxy_edge_light(col, edges, clip, A, B, D, solid);
    return galaxy_finish(original, col, solid, A);
}

// ---- what the patched shaders call ----
// original: what the game would have drawn. surface: (shade 0..1, position with the camera at 0,0,0).

vec4 galaxy_part_pixel(vec4 original, vec4 clip, vec2 quad, vec4 surface, vec4 A, vec4 B, vec4 C, vec4 D) {
    return galaxy_pixel(original, clip, surface.x, galaxy_part_edges(quad, surface.yzw, A), A, B, C, D);
}

vec4 galaxy_item_pixel(vec4 original, sampler2D tex, vec4 clip, vec2 quad, vec2 uv, vec4 surface, vec4 A, vec4 B, vec4 C, vec4 D) {
    // No outline on the thin sides of flat items.
    if (galaxy_is_side_quad(tex, uv, quad)) return galaxy_pixel(original, clip, surface.x * 0.8, vec2(GALAXY_FAR), A, B, C, D);
    return galaxy_pixel(original, clip, surface.x, min(galaxy_part_edges(quad, surface.yzw, A), galaxy_sprite_edges(tex, uv, A)), A, B, C, D);
}
