#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>

layout(location = 0) in vec3 Position;

layout(location = 0) out vec3 skyDir;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    // As far away as it gets, so it only shows where nothing else was drawn.
    gl_Position.z = TextureMat[3].z * gl_Position.w;
    skyDir = Position;
}
