#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:globals.glsl>
#include <vibeaddons:filters.glsl>

uniform sampler2D InSampler;
uniform sampler2D GlowSampler;

layout(std140) uniform GradeConfig {
    vec4 Look;
    vec4 Lens;
    vec4 Tint;
    vec4 Extra;
};

// Extra filters. A: blur, pixel size, colour steps, hue turn. B: gamma, bar height, focus line, focus size.
// C: blur outside focus, black and white, colour blind type (1-3), colour blind help.
layout(std140) uniform FxConfig {
    vec4 FxA;
    vec4 FxB;
    vec4 FxC;
};

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
    vec2 GlowSize;
};

layout(location = 0) in vec2 texCoord;

layout(location = 0) out vec4 fragColor;

// Box blur over a ring of 12 taps plus the centre, radius in pixels.
vec3 vibe_blurred(vec2 uv, vec2 px, float radius) {
    vec3 sum = texture(InSampler, uv).rgb;
    for (int i = 0; i < 12; i++) {
        float a = float(i) * 0.5235988;
        vec2 d = vec2(cos(a), sin(a)) * px * radius;
        sum += texture(InSampler, uv + d).rgb + texture(InSampler, uv + d * 0.5).rgb;
    }
    return sum / 25.0;
}

vec3 vibe_hue(vec3 c, float turn) {
    // Turn the colour around the grey axis in YIQ.
    float a = turn * 6.2831853;
    vec3 yiq = vec3(dot(c, vec3(0.299, 0.587, 0.114)), dot(c, vec3(0.596, -0.274, -0.322)), dot(c, vec3(0.211, -0.523, 0.312)));
    float i = yiq.y * cos(a) - yiq.z * sin(a);
    float q = yiq.y * sin(a) + yiq.z * cos(a);
    return vec3(yiq.x + 0.956 * i + 0.621 * q, yiq.x - 0.272 * i - 0.647 * q, yiq.x - 1.106 * i + 1.703 * q);
}

// Moves the colour differences a colour blind eye can't see into ones it can (daltonizing).
vec3 vibe_daltonize(vec3 c, float mode) {
    vec3 sim;
    if (mode < 1.5) {
        sim = vec3(dot(c, vec3(0.625, 0.375, 0.0)), dot(c, vec3(0.7, 0.3, 0.0)), dot(c, vec3(0.0, 0.3, 0.7)));
    } else if (mode < 2.5) {
        sim = vec3(dot(c, vec3(0.567, 0.433, 0.0)), dot(c, vec3(0.558, 0.442, 0.0)), dot(c, vec3(0.0, 0.242, 0.758)));
    } else {
        sim = vec3(dot(c, vec3(0.95, 0.05, 0.0)), dot(c, vec3(0.0, 0.433, 0.567)), dot(c, vec3(0.0, 0.475, 0.525)));
    }
    vec3 err = c - sim;
    vec3 fix = mode < 2.5 ? vec3(0.0, 0.7 * err.r + err.g, 0.7 * err.r + err.b) : vec3(err.r + 0.7 * err.b, err.g + 0.7 * err.b, 0.0);
    return clamp(c + fix, 0.0, 1.0);
}

void main() {
    vec2 px = 1.0 / InSize;
    vec2 uv = texCoord;
    if (FxA.y > 1.0) {
        vec2 cell = px * FxA.y;
        uv = (floor(uv / cell) + 0.5) * cell;
    }
    float blur = FxA.x * 6.0;
    if (FxC.x > 0.0) {
        float off = max(abs(texCoord.y - FxB.z) - FxB.w * 0.5, 0.0);
        blur = max(blur, smoothstep(0.0, 0.25, off) * FxC.x * 8.0);
    }
    vec3 c = blur > 0.05 ? vibe_blurred(uv, px, blur) : texture(InSampler, uv).rgb;
    if (Lens.w > 0.0 && blur <= 0.05) {
        vec3 around = texture(InSampler, uv + vec2(px.x, 0.0)).rgb + texture(InSampler, uv - vec2(px.x, 0.0)).rgb
            + texture(InSampler, uv + vec2(0.0, px.y)).rgb + texture(InSampler, uv - vec2(0.0, px.y)).rgb;
        c = clamp(c + (c - around * 0.25) * Lens.w, 0.0, 1.0);
    }
    if (Lens.z > 0.0) {
        vec2 off = (texCoord - 0.5) * Lens.z * 0.012;
        c.r = texture(InSampler, uv + off).r;
        c.b = texture(InSampler, uv - off).b;
    }
    if (Extra.x > 0.0) {
        vec3 glow = clamp(texture(GlowSampler, uv).rgb * Extra.x, 0.0, 1.0);
        c = 1.0 - (1.0 - c) * (1.0 - glow);
    }
    c = vibe_grade(c, texCoord, Look, Tint, Lens.x, Lens.y, fract(GameTime * 1200.0) * 60.0);
    if (FxB.x != 1.0) {
        c = pow(c, vec3(1.0 / max(FxB.x, 0.05)));
    }
    if (FxA.w != 0.0) {
        c = clamp(vibe_hue(c, FxA.w), 0.0, 1.0);
    }
    if (FxA.z >= 2.0) {
        float steps = FxA.z - 1.0;
        c = floor(c * steps + 0.5) / steps;
    }
    if (FxC.y > 0.0) {
        c = mix(c, vec3(vibe_luma(c)), FxC.y);
    }
    if (FxC.w > 0.0) {
        c = mix(c, vibe_daltonize(c, FxC.z), FxC.w);
    }
    if (FxB.y > 0.0 && (texCoord.y < FxB.y || texCoord.y > 1.0 - FxB.y)) {
        c = vec3(0.0);
    }
    fragColor = vec4(c, 1.0);
}
