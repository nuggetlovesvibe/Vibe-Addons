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

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
    vec2 GlowSize;
};

layout(location = 0) in vec2 texCoord;

layout(location = 0) out vec4 fragColor;

void main() {
    vec2 px = 1.0 / InSize;
    vec3 c = texture(InSampler, texCoord).rgb;
    if (Lens.w > 0.0) {
        vec3 around = texture(InSampler, texCoord + vec2(px.x, 0.0)).rgb + texture(InSampler, texCoord - vec2(px.x, 0.0)).rgb
            + texture(InSampler, texCoord + vec2(0.0, px.y)).rgb + texture(InSampler, texCoord - vec2(0.0, px.y)).rgb;
        c = clamp(c + (c - around * 0.25) * Lens.w, 0.0, 1.0);
    }
    if (Lens.z > 0.0) {
        vec2 off = (texCoord - 0.5) * Lens.z * 0.012;
        c.r = texture(InSampler, texCoord + off).r;
        c.b = texture(InSampler, texCoord - off).b;
    }
    if (Extra.x > 0.0) {
        vec3 glow = clamp(texture(GlowSampler, texCoord).rgb * Extra.x, 0.0, 1.0);
        c = 1.0 - (1.0 - c) * (1.0 - glow);
    }
    fragColor = vec4(vibe_grade(c, texCoord, Look, Tint, Lens.x, Lens.y, fract(GameTime * 1200.0) * 60.0), 1.0);
}
