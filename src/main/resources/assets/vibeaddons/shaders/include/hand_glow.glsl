// The light around the Galaxy Hand outline (styles Glow and Flow): the hand's own colours, blurred.
// The hand is copied into a small picture, shrunk step by step and then added back up, each step twice as wide as the
// one before. That gives light which is strong at the edge and fades out over a long way, for very little work.
// ModelOffset = (step: 0 copy, 1 shrink, 2 add up; size of the picture being drawn).
// Result: rgb = the hand's colours times a, a = how much hand there is around this spot.
vec4 hand_glow(sampler2D from, sampler2D same) {
    int kind = int(ModelOffset.x + 0.5);
    if (kind == 0) {
        // from = depth (anything above 0 is hand), same = the finished picture. One pixel here is 4 by 4 there.
        ivec2 at = ivec2(gl_FragCoord.xy) * 4, last = textureSize(from, 0) - 1;
        vec4 sum = vec4(0.0);
        for (int i = 0; i < 4; i++) {
            ivec2 p = min(at + ivec2(i % 2, i / 2) * 2, last);
            if (texelFetch(from, p, 0).r > 0.0) sum += vec4(texelFetch(same, p, 0).rgb, 1.0);
        }
        return sum * 0.25;
    }
    vec2 uv = gl_FragCoord.xy / ModelOffset.yz, d = 0.5 / vec2(textureSize(from, 0));
    if (kind == 1) {
        return (texture(from, uv) * 4.0 + texture(from, uv + d) + texture(from, uv - d)
            + texture(from, uv + vec2(d.x, -d.y)) + texture(from, uv - vec2(d.x, -d.y))) * 0.125;
    }
    vec4 wide = texture(from, uv + vec2(2.0 * d.x, 0.0)) + texture(from, uv - vec2(2.0 * d.x, 0.0))
        + texture(from, uv + vec2(0.0, 2.0 * d.y)) + texture(from, uv - vec2(0.0, 2.0 * d.y))
        + 2.0 * (texture(from, uv + d) + texture(from, uv - d) + texture(from, uv + vec2(d.x, -d.y)) + texture(from, uv - vec2(d.x, -d.y)));
    return mix(texture(same, uv), wide / 12.0, 0.80);
}
