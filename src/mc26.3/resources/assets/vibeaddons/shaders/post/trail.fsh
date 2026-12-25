#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D InSampler;
uniform sampler2D PrevSampler;

layout(std140) uniform TrailConfig {
    float Keep;
};

layout(location = 0) in vec2 texCoord;

layout(location = 0) out vec4 fragColor;

void main() {
    vec3 now = texture(InSampler, texCoord).rgb;
    vec4 before = texture(PrevSampler, texCoord);
    // A freshly made history buffer has alpha 0: nothing to blend with yet.
    fragColor = vec4(mix(now, before.rgb, before.a > 0.5 ? Keep : 0.0), 1.0);
}
