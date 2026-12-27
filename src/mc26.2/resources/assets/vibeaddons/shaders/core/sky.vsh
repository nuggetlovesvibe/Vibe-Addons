#version 330

#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>

in vec3 Position;

out vec3 skyDir;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    // As far away as it gets, so it only shows where nothing else was drawn.
    gl_Position.z = TextureMat[3].z * gl_Position.w;
    skyDir = Position;
}
