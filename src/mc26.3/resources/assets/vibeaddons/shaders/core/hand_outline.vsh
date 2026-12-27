#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>
#include <vibeaddons:hand_outline_tile.glsl>

uniform sampler2D InSampler;
uniform sampler2D TileSampler;

void main() {
    gl_Position = hand_outline_tile(TileSampler, vec2(textureSize(InSampler, 0)), gl_VertexIndex);
}
