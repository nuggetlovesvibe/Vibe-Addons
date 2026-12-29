#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>
#include <vibeaddons:hand_outline.glsl>

uniform sampler2D InSampler;
uniform sampler2D GlowSampler;

layout(location = 0) out vec4 fragColor;

void main() {
    fragColor = hand_outline(InSampler, GlowSampler);
}
