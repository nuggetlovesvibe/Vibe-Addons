#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>
#include <vibeaddons:sky.glsl>

layout(location = 0) in vec3 skyDir;

layout(location = 0) out vec4 fragColor;

void main() {
    fragColor = vec4(vibe_sky(normalize(skyDir), ColorModulator, TextureMat), 1.0);
}
