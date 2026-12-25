#version 330

#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <vibeaddons:sky.glsl>

in vec3 skyDir;

out vec4 fragColor;

void main() {
    fragColor = vec4(vibe_sky(normalize(skyDir), ColorModulator, TextureMat), 1.0);
}
