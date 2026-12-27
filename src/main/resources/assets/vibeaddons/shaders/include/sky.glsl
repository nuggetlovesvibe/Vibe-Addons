// Vibe Addons' Custom Sky: every style as plain functions of the view direction. Shared by both Minecraft versions;
// the small per-version sky.vsh / sky.fsh only differ in their in/out declarations.
//
// The settings arrive in uniforms the sky pipeline already has:
//   ColorModulator = style, seconds, brightness, star amount
//   TextureMat[0]  = top colour, detail (noise octaves)
//   TextureMat[1]  = accent colour, strength
//   TextureMat[2]  = horizon colour, scale
//   TextureMat[3]  = shooting stars (0/1), turn angle, how depth reads infinitely far away (0 or -1), unused

float vibe_hash(vec3 p) {
    p = fract(p * vec3(0.1031, 0.1030, 0.0973));
    p += dot(p, p.yxz + 33.33);
    return fract((p.x + p.y) * p.z);
}

vec3 vibe_hash3(vec3 p) {
    p = fract(p * vec3(0.1031, 0.1030, 0.0973));
    p += dot(p, p.yxz + 33.33);
    return fract((p.xxy + p.yxx) * p.zyx);
}

float vibe_noise(vec3 p) {
    vec3 i = floor(p);
    vec3 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(
        mix(mix(vibe_hash(i), vibe_hash(i + vec3(1, 0, 0)), f.x), mix(vibe_hash(i + vec3(0, 1, 0)), vibe_hash(i + vec3(1, 1, 0)), f.x), f.y),
        mix(mix(vibe_hash(i + vec3(0, 0, 1)), vibe_hash(i + vec3(1, 0, 1)), f.x), mix(vibe_hash(i + vec3(0, 1, 1)), vibe_hash(i + vec3(1, 1, 1)), f.x), f.y),
        f.z);
}

float vibe_fbm(vec3 p, int octaves) {
    float sum = 0.0;
    float amp = 0.5;
    float norm = 0.0;
    for (int i = 0; i < octaves; i++) {
        sum += amp * vibe_noise(p);
        norm += amp;
        amp *= 0.5;
        p = p * 2.03 + vec3(17.1, 9.2, 5.7);
    }
    return sum / norm;
}

vec2 vibe_rot(vec2 v, float a) {
    float s = sin(a);
    float c = cos(a);
    return vec2(c * v.x - s * v.y, s * v.x + c * v.y);
}

// One layer of round, twinkling stars: one possible star per grid cell the direction passes through.
vec3 vibe_star_layer(vec3 dir, float scale, float density, float time) {
    vec3 p = dir * scale;
    vec3 cell = floor(p);
    vec3 rnd = vibe_hash3(cell);
    if (rnd.x > density) {
        return vec3(0.0);
    }
    vec3 local = fract(p) - (0.3 + 0.4 * rnd.yzx);
    float d = dot(local, local);
    float size = 0.010 + 0.030 * rnd.z * rnd.z;
    float glow = smoothstep(size, 0.0, d);
    float twinkle = 0.75 + 0.25 * sin(time * (1.0 + 3.0 * rnd.y) + rnd.z * 40.0);
    vec3 tint = mix(vec3(0.72, 0.82, 1.0), vec3(1.0, 0.88, 0.72), rnd.y);
    return tint * glow * twinkle * (0.45 + 0.85 * rnd.z);
}

vec3 vibe_stars(vec3 dir, float amount, float time) {
    if (amount <= 0.0) {
        return vec3(0.0);
    }
    return vibe_star_layer(dir, 38.0, 0.16 * amount, time) + 0.6 * vibe_star_layer(dir.zxy, 74.0, 0.13 * amount, time);
}

// A streak every few seconds, each with its own start and heading.
vec3 vibe_shooting(vec3 dir, float time) {
    float slot = floor(time / 5.0);
    float t = fract(time / 5.0) * 5.0;
    if (t > 1.1) {
        return vec3(0.0);
    }
    vec3 r = vibe_hash3(vec3(slot, 3.7, 11.3));
    float yaw = r.x * 6.2831853;
    vec3 start = normalize(vec3(cos(yaw), 0.55 + 0.7 * r.y, sin(yaw)));
    vec3 side = normalize(cross(start, vec3(0.0, 1.0, 0.0)));
    vec3 travel = normalize(side * (r.z > 0.5 ? 1.0 : -1.0) + cross(side, start) * 0.45);
    float head = t * 0.75;
    float along = dot(dir - start, travel);
    vec3 off = dir - start - travel * along;
    float tail = smoothstep(head - 0.28, head, along) * step(along, head);
    return vec3(0.85, 0.93, 1.0) * tail * smoothstep(0.0045, 0.0, length(off)) * smoothstep(1.1, 0.7, t);
}

vec3 vibe_gradient(float h, vec3 top, vec3 mid, vec3 horizon) {
    vec3 c = mix(horizon, mid, smoothstep(0.0, 0.32, h));
    return mix(c, top, smoothstep(0.22, 0.85, h));
}

vec3 vibe_aurora(vec3 dir, vec3 low, vec3 high, float time, float scale, int octaves) {
    if (dir.y < 0.03) {
        return vec3(0.0);
    }
    vec3 sum = vec3(0.0);
    // Detail setting: 6, 10 or 14 layers.
    int STEPS = octaves < 3 ? 6 : octaves < 5 ? 10 : 14;
    float jitter = vibe_hash(dir * 911.0);
    for (int i = 0; i < STEPS; i++) {
        float k = (float(i) + jitter) / float(STEPS);
        vec2 p = dir.xz / (dir.y + 0.12) * (0.75 + 0.55 * k) * scale;
        float bend = vibe_noise(vec3(p * 0.55, time * 0.05)) * 3.0;
        float band = abs(sin(p.x * 0.9 + p.y * 0.35 + bend + time * 0.04));
        // Between the curtains there is nothing to see: skip the costly ray pattern.
        if (band > 0.6) {
            continue;
        }
        float curtain = pow(1.0 - band, 7.0);
        float rays = 0.45 + 0.55 * vibe_noise(vec3(p.x * 7.0 + bend * 2.0, p.y * 1.5, time * 0.25));
        sum += mix(low, high, k) * curtain * rays * (1.0 - k * 0.75);
    }
    return sum * (4.2 / float(STEPS)) * smoothstep(0.03, 0.28, dir.y);
}

vec3 vibe_nebula(vec3 dir, vec3 a, vec3 b, float time, float scale, int octaves) {
    vec3 p = dir * 2.1 * scale + vec3(0.0, time * 0.006, 0.0);
    float warp = vibe_fbm(p + vec3(4.0, 1.0, 9.0), octaves);
    float n = vibe_fbm(p + warp * 2.2, octaves);
    float m = vibe_fbm(p * 1.7 - warp * 1.6 + 21.0, max(octaves - 1, 2));
    float cloud = smoothstep(0.42, 0.80, n);
    float dust = smoothstep(0.45, 0.72, m);
    vec3 c = mix(b, a, smoothstep(0.35, 0.65, m)) * cloud * 1.5;
    c += vec3(1.0, 0.92, 0.95) * pow(cloud, 4.0) * 0.55;
    return c * (1.0 - 0.6 * dust * (1.0 - cloud));
}

vec3 vibe_milky(vec3 dir, vec3 a, vec3 b, float time, float scale, int octaves, out float band) {
    vec3 axis = normalize(vec3(0.55, 0.62, 0.35));
    float lat = dot(dir, axis);
    band = exp(-lat * lat * 14.0);
    if (band < 0.01) {
        return vec3(0.0);
    }
    float n = vibe_fbm(dir * 4.0 * scale, octaves);
    float lane = smoothstep(0.40, 0.66, vibe_fbm(dir * 6.5 * scale + 31.0, octaves)) * exp(-lat * lat * 60.0);
    vec3 core = mix(a, vec3(1.0, 0.93, 0.82), exp(-lat * lat * 45.0));
    vec3 c = mix(b, core, band) * band * (0.35 + 0.95 * n);
    return c * (1.0 - 0.82 * lane);
}

vec3 vibe_hole(vec3 dir, vec3 a, vec3 b, float time, float scale, vec3 bg, float stars) {
    vec3 centre = normalize(vec3(0.45, 0.62, -0.65));
    vec3 right = normalize(cross(centre, vec3(0.0, 1.0, 0.0)));
    vec3 up = cross(right, centre);
    vec2 q = vec2(dot(dir, right), dot(dir, up)) / (0.20 * scale);
    float front = dot(dir, centre);
    float r = length(q);
    if (front <= 0.0 || r > 9.0) {
        return bg + vibe_stars(dir, stars, time);
    }
    // Light bends round the hole: look up the stars a little further out.
    float pull = 0.20 * scale * 0.55 / max(r, 0.6);
    vec2 n = q / max(r, 0.001);
    vec3 bent = normalize(dir - (right * n.x + up * n.y) * pull);
    vec3 c = bg + vibe_stars(bent, stars, time);
    c *= smoothstep(0.95, 1.12, r);
    // Tilted disc, plus the lensed image of its far side wrapping over the top.
    vec2 disc = vec2(q.x, q.y * 4.2 + q.x * 0.35);
    float dr = length(disc);
    float ang = atan(disc.y, disc.x);
    float swirl = 0.55 + 0.45 * vibe_noise(vec3(cos(ang - time * 0.35 + dr) * 2.0, sin(ang - time * 0.35 + dr) * 2.0, dr * 5.0));
    float ring = smoothstep(1.25, 1.7, dr) * smoothstep(4.4, 1.9, dr);
    float inFront = q.y * 4.2 + q.x * 0.35 < 0.0 ? 1.0 : smoothstep(0.95, 1.05, r);
    vec3 hot = mix(b, a, smoothstep(3.8, 1.7, dr));
    float doppler = 1.0 + 0.55 * -q.x / max(dr, 0.5);
    c = mix(c, hot * swirl * doppler * 1.7, ring * inFront * 0.92);
    float halo = exp(-pow((r - 1.16) * 7.0, 2.0));
    c += mix(a, vec3(1.0), 0.45) * halo * 1.15;
    c += hot * 0.10 / (0.4 + r * r * 0.5);
    return c;
}

vec3 vibe_sunset(vec3 dir, vec3 top, vec3 mid, vec3 horizon, float time, float scale, int octaves) {
    vec3 c = vibe_gradient(max(dir.y, 0.0), top, mid, horizon);
    vec3 sun = normalize(vec3(-0.85, 0.10, 0.35));
    float d = max(dot(dir, sun), 0.0);
    c += mix(horizon, vec3(1.0, 0.85, 0.6), 0.5) * (pow(d, 24.0) * 0.55 + smoothstep(0.9975, 0.9985, d) * 0.9);
    if (dir.y > 0.02) {
        vec2 p = dir.xz / (dir.y + 0.16) * 0.9 * scale + vec2(time * 0.01, 0.0);
        float cloud = smoothstep(0.50, 0.78, vibe_fbm(vec3(p.x * 0.7, p.y * 2.1, time * 0.01), octaves));
        vec3 lit = mix(mid, horizon * 1.15 + 0.08, 0.35 + 0.65 * pow(d, 2.0));
        c = mix(c, lit, cloud * smoothstep(0.02, 0.20, dir.y) * 0.75);
    }
    return c;
}

vec3 vibe_retro(vec3 dir, vec3 top, vec3 mid, vec3 horizon, float time) {
    float h = dir.y;
    vec3 c = vibe_gradient(max(h, 0.0), top, mix(top, mid, 0.35), mix(top, mid, 0.8));
    vec3 sunDir = normalize(vec3(-1.0, 0.20, 0.0));
    vec2 q = vec2(dir.z, h - sunDir.y) / 0.24;
    if (dir.x < 0.0) {
        float r = length(q);
        float stripe = smoothstep(0.42, 0.50, abs(fract(q.y * 5.0 + 0.5) - 0.5) + 0.36 + q.y * 0.45);
        float body = smoothstep(1.0, 0.985, r) * (q.y > 0.15 ? 1.0 : stripe);
        c = mix(c, mix(mid, horizon, smoothstep(-0.9, 0.9, q.y)), body);
        c += mid * 0.32 * exp(-max(r - 1.0, 0.0) * 3.2) * step(1.0, r);
    }
    if (h < 0.0) {
        vec2 p = dir.xz / max(-h, 0.012) * 0.8;
        p.x -= time * 0.35;
        vec2 g = abs(fract(p) - 0.5);
        vec2 w = fwidth(p) * 1.2 + 0.018;
        float line = max(smoothstep(0.5 - w.x, 0.5, g.x), smoothstep(0.5 - w.y, 0.5, g.y));
        c = mix(top * 0.35, mid * 1.2, line * smoothstep(0.0, 0.10, -h));
    }
    c += mid * 0.55 * exp(-abs(h) * 26.0);
    return c;
}

vec3 vibe_sky(vec3 dir, vec4 params, mat4 cfg) {
    int style = int(params.x + 0.5);
    float time = params.y;
    float stars = params.w;
    vec3 top = cfg[0].rgb;
    vec3 mid = cfg[1].rgb;
    vec3 horizon = cfg[2].rgb;
    int octaves = int(cfg[0].a + 0.5);
    float strength = cfg[1].a;
    float scale = cfg[2].a;

    // The sky turns; the horizon and anything tied to it doesn't.
    vec3 turned = dir;
    turned.xz = vibe_rot(turned.xz, cfg[3].y);
    float up = max(dir.y, 0.0);
    vec3 c = vibe_gradient(up, top, mix(top, horizon, 0.45), horizon);
    float starFade = smoothstep(-0.25, 0.15, dir.y);

    if (style == 0) {
        c = vibe_gradient(up, top, mid, horizon) + vibe_stars(turned, stars, time) * smoothstep(0.05, 0.4, dir.y);
    } else if (style == 1) {
        float dust = smoothstep(0.45, 0.85, vibe_fbm(turned * 2.4 * scale, octaves));
        c += mid * dust * 0.35 * strength + vibe_stars(turned, stars, time) * starFade;
    } else if (style == 2) {
        c += vibe_stars(turned, stars, time) * starFade * 0.8 + vibe_aurora(turned, mid, mix(mid, top, 0.5) + vec3(0.18, 0.0, 0.28), time, scale, octaves) * strength;
    } else if (style == 3) {
        c += vibe_nebula(turned, mid, horizon + 0.06, time, scale, octaves) * strength + vibe_stars(turned, stars, time) * starFade;
    } else if (style == 4) {
        float band;
        vec3 way = vibe_milky(turned, mid, horizon, time, scale, octaves, band);
        c += way * strength + vibe_stars(turned, stars * (0.6 + 1.6 * band), time) * starFade;
    } else if (style == 5) {
        c = vibe_hole(turned, mid, horizon, time, scale * strength, mix(top, horizon, 0.12 * (1.0 - up)), stars);
    } else if (style == 6) {
        c = vibe_sunset(turned, top, mid, horizon, time, scale, octaves) + vibe_stars(turned, stars, time) * smoothstep(0.35, 0.8, dir.y);
    } else {
        c = vibe_retro(turned, top, mid, horizon, time) + vibe_stars(turned, stars, time) * smoothstep(0.1, 0.5, dir.y);
    }
    if (cfg[3].x > 0.5) {
        c += vibe_shooting(turned, time);
    }
    c *= params.z;
    // Half a colour step of noise hides banding in dark gradients.
    return c + (vibe_hash(dir * 1733.0) - 0.5) / 255.0;
}
