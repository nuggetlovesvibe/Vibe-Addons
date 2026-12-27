#version 330

#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <vibeaddons:hand_tiles.glsl>

uniform sampler2D InSampler;

in vec2 texCoord;

out vec4 fragColor;

void main() {
    fragColor = hand_tiles(InSampler);
}
