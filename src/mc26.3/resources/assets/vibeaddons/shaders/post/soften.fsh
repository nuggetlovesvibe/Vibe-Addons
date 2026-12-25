#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D InSampler;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
};

layout(std140) uniform SoftenConfig {
    vec2 Direction;
};

layout(location = 0) in vec2 texCoord;

layout(location = 0) out vec4 fragColor;

void main() {
    // 13-tap gaussian from 7 bilinear reads.
    vec2 d = Direction / InSize;
    vec3 c = texture(InSampler, texCoord).rgb * 0.1964826;
    c += (texture(InSampler, texCoord + d * 1.4117647).rgb + texture(InSampler, texCoord - d * 1.4117647).rgb) * 0.2969069;
    c += (texture(InSampler, texCoord + d * 3.2941176).rgb + texture(InSampler, texCoord - d * 3.2941176).rgb) * 0.0944704;
    c += (texture(InSampler, texCoord + d * 5.1764706).rgb + texture(InSampler, texCoord - d * 5.1764706).rgb) * 0.0103814;
    fragColor = vec4(c, 1.0);
}
