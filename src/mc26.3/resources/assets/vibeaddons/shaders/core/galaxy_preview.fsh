#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>
#include <minecraft:galaxyhand_designs.glsl>
#include <vibeaddons:galaxy_preview.glsl>

layout(location = 0) out vec4 fragColor;

void main() {
    fragColor = galaxy_preview();
}
