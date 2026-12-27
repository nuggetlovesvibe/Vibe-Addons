// Second step of the Galaxy Hand outline: six vertices per screen tile. Tiles with no edge in them or right next to
// them shrink to nothing, so only the ones around your hand's outline are drawn. A tile is wider than the outline
// reaches, which makes the neighbours enough to look at.
vec4 hand_outline_tile(sampler2D tiles, vec2 screen, int vertex) {
    int size = int(ModelOffset.z + 0.5);
    ivec2 count = textureSize(tiles, 0);
    ivec2 tile = ivec2(vertex / 6 % count.x, vertex / 6 / count.x);
    vec2 has = vec2(0.0);
    for (int y = -1; y <= 1; y++) {
        for (int x = -1; x <= 1; x++) {
            has = max(has, texelFetch(tiles, clamp(tile + ivec2(x, y), ivec2(0), count - 1), 0).rg);
        }
    }
    if (min(has.x, has.y) < 0.5) return vec4(-2.0, -2.0, 0.0, 1.0);
    int corner = vertex % 6;
    ivec2 at = tile + ivec2(corner == 1 || corner == 2 || corner == 4 ? 1 : 0, corner == 2 || corner == 4 || corner == 5 ? 1 : 0);
    return vec4(min(vec2(at * size), screen) / screen * 2.0 - 1.0, 0.0, 1.0);
}
