// First step of the Galaxy Hand outline (see hand_outline.glsl), drawn into a picture with one pixel per screen tile.
// red = the tile holds some hand, green = it holds some empty pixels.
vec4 hand_tiles(sampler2D depth) {
    int size = int(ModelOffset.z + 0.5);
    ivec2 from = ivec2(gl_FragCoord.xy) * size;
    ivec2 to = min(from + size, textureSize(depth, 0));
    bool hand = false, empty = false;
    for (int y = from.y; y < to.y && !(hand && empty); y++) {
        for (int x = from.x; x < to.x; x++) {
            if (texelFetch(depth, ivec2(x, y), 0).r > 0.0) hand = true;
            else empty = true;
        }
    }
    return vec4(hand ? 1.0 : 0.0, empty ? 1.0 : 0.0, 0.0, 1.0);
}
