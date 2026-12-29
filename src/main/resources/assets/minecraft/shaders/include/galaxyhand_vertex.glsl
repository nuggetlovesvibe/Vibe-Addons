#version 330

// Galaxy Hand – vertex-shader helpers.

// Is this vertex part of your hand, held items or your own player?
// The Galaxy Hand mod tags that geometry with the low 4 bits of the
// block-light coordinate (vanilla always leaves them 0).
// Light tag 3 = your hand, 1 = your held items, 2 = your whole body. The body has its own outline toggle.
// Tags 4..15 are other Vibe users: slot = (tag - 4) / 2, odd = whole body, even = held items. Their settings live in
// overlay-texture rows 1, 2, 4, 5, 6, 7 (vanilla only samples rows 3 and 10).
float galaxy_body_flag = 0.0;
bool galaxy_is_item = false;
int galaxy_row = 0;

float galaxy_mask(ivec2 uv2, vec3 position) {
    int tag = uv2.x & 15;
    if (tag >= 4) {
        int slot = (tag - 4) / 2;
        galaxy_body_flag = ((tag - 4) & 1) == 1 ? 1.0 : 0.0;
        galaxy_is_item = galaxy_body_flag < 0.5;
        galaxy_row = slot < 2 ? slot + 1 : slot + 2;
        return 1.0;
    }
    galaxy_row = 0;
    galaxy_body_flag = tag == 2 ? 1.0 : 0.0;
    galaxy_is_item = tag == 1;
    return tag >= 1 ? 1.0 : 0.0;
}

// Corner of the quad this vertex belongs to (entities and items are drawn as quads).
vec2 galaxy_quad_corner(int vertexId) {
    int c = vertexId % 4;
    return vec2((c == 2 || c == 3) ? 1.0 : 0.0, (c == 1 || c == 2) ? 1.0 : 0.0);
}

// Face brightness from the normal, so each side of the arm/block looks different.
float galaxy_shade(vec3 normal) {
    vec3 n = normalize(normal);
    float a = max(dot(n, normalize(vec3(0.35, 1.0, -0.55))), 0.0);
    float b = max(dot(n, normalize(vec3(-0.6, 0.2, 0.75))), 0.0);
    return clamp(0.35 + 0.55 * a + 0.25 * b, 0.0, 1.0);
}

void galaxy_default_settings(out vec4 A, out vec4 B, out vec4 C, out vec4 D) {
    A = vec4(1.0, 1.0, GameTime * 1200.0, 0.35);
    B = vec4(GameTime * 1200.0, 0.0, 0.5, 0.0);
    C = vec4(0.10, 0.25, 1.0, 1.0);
    D = vec4(0.6, 1.0, 8.0, 1.0);
}

// ---- live settings, written by the mod into row 0 of the entity overlay texture (Sampler1) ----
// Each texel holds two 16-bit values (RG and BA). Texel 3's BA is a 0xABCD marker.
float galaxy_u16(float hi, float lo) {
    return (floor(hi * 255.0 + 0.5) * 256.0 + floor(lo * 255.0 + 0.5)) / 65535.0;
}

// A whole texel as one precise number, 0..4294: millionths, so slow movement has no visible steps.
float galaxy_u32(vec4 t) {
    vec4 b = floor(t * 255.0 + 0.5);
    return (b.r * 256.0 + b.g) * 0.065536 + (b.b * 256.0 + b.a) * 0.000001;
}

// A = (style + 32 * look + 2048 * see-through % + 262144 * outline style, brightness, flow phase, vaporOpacity), B = (seconds, yaw 0..1, pitch 0..1, valid)
// C = (starDensity, vaporAngle 0..1, outline, followLook)
// D = (twinkleAmount, twinkleOn, starDrift, outlineBrightness 0..2)
void galaxy_read_settings(sampler2D overlay, out vec4 A, out vec4 B, out vec4 C, out vec4 D) {
    vec4 t0 = texelFetch(overlay, ivec2(0, galaxy_row), 0);
    vec4 t1 = texelFetch(overlay, ivec2(1, galaxy_row), 0);
    vec4 t2 = texelFetch(overlay, ivec2(2, galaxy_row), 0);
    vec4 t3 = texelFetch(overlay, ivec2(3, galaxy_row), 0);
    vec4 t4 = texelFetch(overlay, ivec2(4, galaxy_row), 0);
    vec4 t5 = texelFetch(overlay, ivec2(5, galaxy_row), 0);
    vec4 t6 = texelFetch(overlay, ivec2(6, galaxy_row), 0);
    vec4 t7 = texelFetch(overlay, ivec2(7, galaxy_row), 0);
    vec4 t8 = texelFetch(overlay, ivec2(8, galaxy_row), 0);
    vec4 t9 = texelFetch(overlay, ivec2(9, galaxy_row), 0);
    vec4 t10 = texelFetch(overlay, ivec2(10, galaxy_row), 0);
    vec4 t11 = texelFetch(overlay, ivec2(11, galaxy_row), 0);
    bool valid = abs(galaxy_u16(t3.b, t3.a) * 65535.0 - 43981.0) < 0.5;   // 0xABCD
    if (!valid) {
        galaxy_default_settings(A, B, C, D);
        return;
    }
    // Held items can have a design and colour of their own.
    float design = galaxy_is_item ? galaxy_u16(t11.b, t11.a) : galaxy_u16(t11.r, t11.g);
    A = vec4(floor(design * 65535.0 + 0.5) + 2048.0 * floor(galaxy_u16(t8.b, t8.a) * 65535.0 + 0.5),
             galaxy_u16(t0.b, t0.a) * 3.0,
             galaxy_u32(t10),
             galaxy_u16(t1.b, t1.a));
    B = vec4(galaxy_u32(t9), galaxy_u16(t2.b, t2.a), galaxy_u16(t3.r, t3.g), 1.0);
    C = vec4(galaxy_u16(t4.r, t4.g) * 0.5, galaxy_u16(t4.b, t4.a),
             (galaxy_body_flag > 0.5 ? galaxy_u16(t7.b, t7.a) : galaxy_u16(t5.r, t5.g)) > 0.5 ? 1.0 : 0.0,
             galaxy_u16(t5.b, t5.a) > 0.5 ? 1.0 : 0.0);
    D = vec4(galaxy_u16(t6.r, t6.g), galaxy_u16(t6.b, t6.a) > 0.5 ? 1.0 : 0.0, floor(galaxy_u16(t7.r, t7.g) * 15.0 + 0.5), galaxy_u16(t8.r, t8.g) * 2.0);
}
