#version 330

#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <vibeaddons:hand_outline_tile.glsl>

uniform sampler2D InSampler;
uniform sampler2D TileSampler;

void main() {
    gl_Position = hand_outline_tile(TileSampler, vec2(textureSize(InSampler, 0)), gl_VertexID);
}
