#version 330

#moj_import <vibeaddons:filters.glsl>

uniform sampler2D InSampler;

layout(std140) uniform BrightConfig {
    float Threshold;
};

in vec2 texCoord;

out vec4 fragColor;

void main() {
    fragColor = vec4(vibe_bright(texture(InSampler, texCoord).rgb, Threshold), 1.0);
}
