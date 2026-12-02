#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:globals.glsl>

uniform sampler2D InSampler;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void main() {
    float strength = clamp(float(MenuBlurRadius) / 100.0, 0.0, 1.0);
    vec2 halfPixel = 0.5 / InSize;
    vec2 d = halfPixel * mix(0.75, 1.45, strength);

    // 8-tap Tent 平滑上采样，输出纯净丝滑的高斯光晕至离屏 backdrop，由 frosted_surface 按明暗/云母做精准 Vibrancy
    vec3 sum = vec3(0.0);
    sum += texture(InSampler, texCoord + vec2(-d.x * 2.0, 0.0)).rgb;
    sum += texture(InSampler, texCoord + vec2( d.x * 2.0, 0.0)).rgb;
    sum += texture(InSampler, texCoord + vec2(0.0, -d.y * 2.0)).rgb;
    sum += texture(InSampler, texCoord + vec2(0.0,  d.y * 2.0)).rgb;

    sum += texture(InSampler, texCoord + vec2(-d.x, -d.y)).rgb * 2.0;
    sum += texture(InSampler, texCoord + vec2( d.x, -d.y)).rgb * 2.0;
    sum += texture(InSampler, texCoord + vec2(-d.x,  d.y)).rgb * 2.0;
    sum += texture(InSampler, texCoord + vec2( d.x,  d.y)).rgb * 2.0;

    fragColor = vec4(clamp(sum / 12.0, 0.0, 1.0), 1.0);
}
