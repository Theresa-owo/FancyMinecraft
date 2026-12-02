#version 330
#extension GL_ARB_separate_shader_objects : require

layout(std140) uniform DynamicTransforms {
    mat4 ModelViewMat;
    mat4 TextureMat;
    vec4 ColorModulator;
    vec3 ModelOffset;
};

layout(location = 0) in vec4 vertexColor;
layout(location = 1) in vec2 localPos;
layout(location = 2) in vec2 rectSize;
layout(location = 3) in vec2 extraParams; // x = 线宽或阴影模糊半径, y = 渲染模式 (0..6)
layout(location = 4) in float cornerRadius;

layout(location = 0) out vec4 fragColor;

// 统一桌面连续曲率圆角有符号距离场：
// 1) 直边与内部十字区严格走精确线性距离（100% 笔直平行，完全杜绝 pow(0.0, expP) 边界异常）；
// 2) 四个角象限采用 2.45 次平滑连续圆角（消除生硬切点折痕，接近半圆胶囊时平滑过渡至 2.0 标准圆弧）；
// 3) 配合欧氏梯度各向同性抗锯齿，保证 0° 直边与 45° 圆角顶点的物理像素清晰度 100% 一致。
float sdUnifiedBox(vec2 p, vec2 halfSize, float r) {
    float minHalf = min(halfSize.x, halfSize.y);
    float rr = clamp(r, 0.0, minHalf);
    if (rr < 0.25) {
        vec2 q0 = abs(p) - halfSize;
        return length(max(q0, vec2(0.0))) + min(max(q0.x, q0.y), 0.0);
    }
    vec2 q = abs(p) - (halfSize - vec2(rr));
    if (q.x <= 0.0 || q.y <= 0.0) {
        return max(q.x, q.y) - rr;
    }
    float pillBlend = smoothstep(minHalf * 0.78, minHalf * 0.98, rr);
    float expP = mix(2.45, 2.0, pillBlend);
    vec2 u = q / rr;
    float corner = pow(pow(u.x, expP) + pow(u.y, expP), 1.0 / expP) * rr;
    return corner - rr;
}

vec2 sdUnifiedNormal(vec2 p, vec2 halfSize, float r) {
    float minHalf = min(halfSize.x, halfSize.y);
    float rr = clamp(r, 0.0, minHalf);
    vec2 s = vec2(p.x < 0.0 ? -1.0 : 1.0, p.y < 0.0 ? -1.0 : 1.0);
    vec2 q = abs(p) - (halfSize - vec2(rr));
    if (q.x > 0.0 && q.y > 0.0 && rr >= 0.25) {
        float pillBlend = smoothstep(minHalf * 0.78, minHalf * 0.98, rr);
        float expMinus1 = mix(1.45, 1.0, pillBlend);
        vec2 n = max(q / rr, vec2(1e-4));
        vec2 g = pow(n, vec2(expMinus1));
        return normalize(g * s);
    }
    vec2 edge = abs(p) - halfSize;
    return (edge.x > edge.y) ? vec2(s.x, 0.0) : vec2(0.0, s.y);
}

void main() {
    vec2 halfSize = rectSize * 0.5;
    vec2 p = localPos - halfSize;
    int mode = int(extraParams.y + 0.5);
    float param = extraParams.x;

    vec4 base = vertexColor * ColorModulator;
    if (base.a <= 0.001) {
        discard;
    }

    // Mode 4: 解析式高斯柔光投影（与控件圆角 100% 同构）
    if (mode == 4) {
        float blur = max(param, 0.75);
        vec2 innerHalf = max(halfSize - vec2(blur), vec2(0.5));
        float d = sdUnifiedBox(p, innerHalf, cornerRadius);
        float sigma = max(blur * 0.44, 0.52);
        float t = max(d + sigma * 0.28, 0.0) / sigma;
        float falloff = exp(-0.5 * t * t);
        float edgeMask = smoothstep(blur, blur * 0.52, d);
        float a = base.a * falloff * edgeMask;
        if (a < 0.002) discard;
        fragColor = vec4(base.rgb, a);
        return;
    }

    // 全站所有模式共享唯一几何距离场与欧氏各向同性抗锯齿
    float d = sdUnifiedBox(p, halfSize, cornerRadius);
    float gradLen = length(vec2(dFdx(d), dFdy(d)));
    float aa = max(gradLen * 0.56, 0.12);

    // Mode 5: Refactoring UI 顶部自然光源切边（Raised Element Top Highlight）：
    // 光线从正上方垂直照射 -> 顶边受光微亮（尤其赋予深色模式精致的 Top Chiseled Edge），底边自然微沉，全周 100% 闭合无断裂
    if (mode == 5) {
        float halfThick = max(param, 0.52) * 0.5;
        float ringDist = abs(d + halfThick) - halfThick;
        float strokeMask = smoothstep(aa, -aa, ringDist);
        if (strokeMask < 0.002) discard;

        vec2 edgeN = sdUnifiedNormal(p, halfSize, cornerRadius);
        float topFacing = clamp(-edgeN.y, 0.0, 1.0);
        float botFacing = clamp(edgeN.y, 0.0, 1.0);

        float baseLuma = dot(base.rgb, vec3(0.299, 0.587, 0.114));
        vec3 finalRgb;
        float finalAlpha;
        if (baseLuma < 0.48) {
            // 深色模式岩石色受光切边（Refactoring UI Top Highlight）：
            // 仅顶边与上半圆角呈现清透受光微亮边，左右侧边柔和收敛避免线框噪音，底边压暗汇入投影
            float topHighlight = pow(topFacing, 1.35);
            finalRgb = mix(base.rgb * 0.55, mix(base.rgb, vec3(0.84, 0.90, 0.98), 0.34), topHighlight);
            float dirAlpha = mix(0.36, 1.0, topHighlight) * mix(1.0, 0.38, botFacing);
            finalAlpha = base.a * strokeMask * dirAlpha;
        } else {
            // 浅色模式冷灰边框：顶边干净微亮，底边微沉托起立体厚度
            finalRgb = mix(base.rgb, base.rgb * 0.90, botFacing * 0.65);
            finalRgb = mix(finalRgb, mix(finalRgb, vec3(1.0), 0.14), topFacing * 0.55);
            finalAlpha = base.a * strokeMask * (0.96 + 0.06 * botFacing);
        }

        finalAlpha = clamp(finalAlpha, 0.0, 1.0);
        if (finalAlpha < 0.002) discard;
        fragColor = vec4(finalRgb, finalAlpha);
        return;
    }

    float alpha;
    if (mode == 1 || mode == 3) {
        float halfThick = max(param, 0.52) * 0.5;
        float ringDist = abs(d + halfThick) - halfThick;
        alpha = base.a * smoothstep(aa, -aa, ringDist);
    } else {
        alpha = base.a * smoothstep(aa, -aa, d);
    }

    if (alpha < 0.002) {
        discard;
    }
    fragColor = vec4(base.rgb, alpha);
}
