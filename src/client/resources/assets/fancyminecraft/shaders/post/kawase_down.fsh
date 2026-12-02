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
    float spread = mix(0.65, 1.35, strength);
    vec2 d = halfPixel * spread;

    // Dual-Kawase 5-tap 无振铃降采样核：消除 1/2 缩放高频混叠并奠定柔焦基底
    vec4 sum = texture(InSampler, texCoord) * 4.0;
    sum += texture(InSampler, texCoord + vec2(-d.x, -d.y));
    sum += texture(InSampler, texCoord + vec2( d.x, -d.y));
    sum += texture(InSampler, texCoord + vec2(-d.x,  d.y));
    sum += texture(InSampler, texCoord + vec2( d.x,  d.y));

    fragColor = vec4((sum / 8.0).rgb, 1.0);
}
