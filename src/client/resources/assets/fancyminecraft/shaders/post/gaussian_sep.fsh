#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:globals.glsl>

uniform sampler2D InSampler;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
};

layout(std140) uniform BlurConfig {
    vec2 BlurDir;
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void main() {
    float strength = clamp(float(MenuBlurRadius) / 100.0, 0.0, 1.0);
    // 在 1/4 尺度执行真正钟形正态分布高斯滤波，σ 平滑可调，等效全屏 20..56px 奶油焦外景深
    float sigma = mix(1.1, 3.8, strength);
    float stepScale = mix(0.85, 1.75, strength);
    vec2 stepUv = (1.0 / InSize) * BlurDir * stepScale;

    vec3 accum = vec3(0.0);
    float wSum = 0.0;
    float invTwoSigmaSq = 1.0 / (2.0 * sigma * sigma);

    for (int i = -6; i <= 6; ++i) {
        float fi = float(i);
        float w = exp(-(fi * fi) * invTwoSigmaSq);
        accum += texture(InSampler, texCoord + stepUv * fi).rgb * w;
        wSum += w;
    }

    fragColor = vec4(accum / max(wSum, 1e-4), 1.0);
}
