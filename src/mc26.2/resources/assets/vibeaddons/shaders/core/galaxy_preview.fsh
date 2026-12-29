#version 330

#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:galaxyhand_designs.glsl>
#moj_import <vibeaddons:galaxy_preview.glsl>

out vec4 fragColor;

void main() {
    fragColor = galaxy_preview();
}
