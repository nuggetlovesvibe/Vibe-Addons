#version 330

#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <vibeaddons:hand_glow.glsl>

uniform sampler2D InSampler;
uniform sampler2D GlowSampler;

out vec4 fragColor;

void main() {
    fragColor = hand_glow(InSampler, GlowSampler);
}
