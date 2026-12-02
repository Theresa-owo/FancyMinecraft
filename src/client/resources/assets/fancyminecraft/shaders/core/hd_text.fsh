#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>

uniform sampler2D Sampler0;

layout(location = 2) in vec4 vertexColor;
layout(location = 3) in vec2 texCoord0;

layout(location = 0) out vec4 fragColor;

void main() {
    float cov = clamp(texture(Sampler0, texCoord0).r, 0.0, 1.0);

    // 温润清透的 sRGB 笔画密度校准曲线：
    // 适度收实笔画主干（消除单通道灰度发虚与阴影透射空心感），同时保持边缘抗锯齿纤巧锐利、多笔画汉字笔笔分明。
    float luma = dot(vertexColor.rgb, vec3(0.299, 0.587, 0.114));
    float perceptualGamma = mix(0.85, 0.90, smoothstep(0.20, 0.85, luma));
    float shaped = pow(cov, perceptualGamma);
    float solidCore = smoothstep(0.05, 0.91, shaped);
    float denseCov = mix(shaped, solidCore, 0.22);

    float opacity = clamp(vertexColor.a * ColorModulator.a, 0.0, 1.0);
    float alpha = denseCov * opacity;

    if (alpha < 0.002) {
        discard;
    }

    vec3 rgb = vertexColor.rgb * ColorModulator.rgb;
    fragColor = vec4(rgb, alpha);
}
