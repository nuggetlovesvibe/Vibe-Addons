#version 330

#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <vibeaddons:hand_outline.glsl>

uniform sampler2D InSampler;
uniform sampler2D GlowSampler;

out vec4 fragColor;

void main() {
    fragColor = hand_outline(InSampler, GlowSampler);
}
