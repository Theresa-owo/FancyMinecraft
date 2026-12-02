#version 330
#extension GL_ARB_separate_shader_objects : require

layout(std140) uniform DynamicTransforms {
    mat4 ModelViewMat;
    mat4 TextureMat;
    vec4 ColorModulator;
    vec3 ModelOffset;
};

uniform sampler2D Sampler0;

layout(location = 0) in vec4 vertexColor; // Tint 半透明底色 (rgb = 玻璃底色, a = 底色覆层不透明度)
layout(location = 1) in vec2 localPos;
layout(location = 2) in vec2 rectSize;
layout(location = 3) in vec2 extraParams; // x = 整体淡入 alpha (0..1), y = 材质类型 (0 = 亚克力毛玻璃, 1 = 云母 Mica, 2 = 侧栏通透毛玻璃, 3 = 悬浮微玻璃 HUD/通知/浮窗)
layout(location = 4) in float cornerRadius;
layout(location = 5) in vec2 screenUv;

layout(location = 0) out vec4 fragColor;

// 与 sdf_rect.fsh 100% 共享唯一连续圆角距离场，确保窗体毛玻璃裁切边缘与外框描边零误差重合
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

void main() {
    vec2 halfSize = rectSize * 0.5;
    vec2 p = localPos - halfSize;
    float d = sdUnifiedBox(p, halfSize, cornerRadius);
    float gradLen = length(vec2(dFdx(d), dFdy(d)));
    float aa = max(gradLen * 0.56, 0.12);
    float shapeMask = smoothstep(aa, -aa, d);

    float masterAlpha = clamp(extraParams.x, 0.0, 1.0) * ColorModulator.a;
    float finalAlpha = shapeMask * masterAlpha;
    if (finalAlpha < 0.002) {
        discard;
    }

    int matMode = int(extraParams.y + 0.5);
    vec2 uv = clamp(screenUv, vec2(0.001), vec2(0.999));

    vec3 blurred;
    if (matMode == 1) {
        // 云母材质（Mica）：在离屏高斯纹理上叠加宽域低频柔散，提取温润环境桌面色韵
        vec2 spread = vec2(0.018, 0.028);
        vec3 s0 = texture(Sampler0, uv).rgb * 0.36;
        vec3 s1 = texture(Sampler0, clamp(uv + vec2(-spread.x, -spread.y), 0.002, 0.998)).rgb * 0.16;
        vec3 s2 = texture(Sampler0, clamp(uv + vec2( spread.x, -spread.y), 0.002, 0.998)).rgb * 0.16;
        vec3 s3 = texture(Sampler0, clamp(uv + vec2(-spread.x,  spread.y), 0.002, 0.998)).rgb * 0.16;
        vec3 s4 = texture(Sampler0, clamp(uv + vec2( spread.x,  spread.y), 0.002, 0.998)).rgb * 0.16;
        blurred = s0 + s1 + s2 + s3 + s4;
    } else if (matMode == 3) {
        // 悬浮微玻璃（HUD / Notification / 浮窗）：5-tap 奶油柔焦散景，消除小面积卡片上的半分辨率颗粒感
        vec2 texel = vec2(0.0030, 0.0048);
        blurred = texture(Sampler0, uv).rgb * 0.40
            + texture(Sampler0, clamp(uv + vec2(-texel.x, -texel.y), 0.001, 0.999)).rgb * 0.15
            + texture(Sampler0, clamp(uv + vec2( texel.x, -texel.y), 0.001, 0.999)).rgb * 0.15
            + texture(Sampler0, clamp(uv + vec2(-texel.x,  texel.y), 0.001, 0.999)).rgb * 0.15
            + texture(Sampler0, clamp(uv + vec2( texel.x,  texel.y), 0.001, 0.999)).rgb * 0.15;
    } else {
        // 毛玻璃（Frosted / Sidebar）：5-tap 微精细散景消除半分辨率采样纹
        vec2 texel = vec2(0.0022, 0.0036);
        blurred = texture(Sampler0, uv).rgb * 0.44
            + texture(Sampler0, clamp(uv + vec2(-texel.x, -texel.y), 0.001, 0.999)).rgb * 0.14
            + texture(Sampler0, clamp(uv + vec2( texel.x, -texel.y), 0.001, 0.999)).rgb * 0.14
            + texture(Sampler0, clamp(uv + vec2(-texel.x,  texel.y), 0.001, 0.999)).rgb * 0.14
            + texture(Sampler0, clamp(uv + vec2( texel.x,  texel.y), 0.001, 0.999)).rgb * 0.14;
    }

    float tintLuma = dot(vertexColor.rgb, vec3(0.299, 0.587, 0.114));
    bool isLightSurface = tintLuma > 0.52;
    float bgLuma = dot(blurred, vec3(0.299, 0.587, 0.114));

    float satBoost = (matMode == 1) ? 1.24 : (matMode == 3 ? (isLightSurface ? 1.26 : 1.22) : (matMode == 2 ? 1.22 : 1.15));
    vec3 vibrantBg = clamp(mix(vec3(bgLuma), blurred, satBoost), 0.0, 1.0);

    if (isLightSurface) {
        // 浅色玻璃赋予晶莹明度托底：既保留背后彩色方块的柔和光晕，又防止暗黑方块/夜景把浅色冰霜浮卡拽成灰暗块
        float lift = (matMode == 1) ? 0.46 : (matMode == 3 ? 0.42 : ((matMode == 2) ? 0.42 : 0.34));
        vibrantBg = mix(vibrantBg, vec3(0.975, 0.982, 0.994), lift);
    } else {
        vibrantBg = vibrantBg * (matMode == 1 ? 0.62 : (matMode == 3 ? 0.80 : 0.72));
    }

    float tintWeight = clamp(vertexColor.a, 0.0, 1.0);
    if (matMode == 1) {
        tintWeight = clamp(tintWeight * 0.88 + 0.08, 0.15, 0.94);
    } else if (matMode == 2) {
        if (isLightSurface) {
            tintWeight = clamp(tintWeight * 0.88 + 0.10, 0.56, 0.90);
        } else {
            tintWeight = clamp(tintWeight * 0.78, 0.24, 0.86);
        }
    } else if (matMode == 3) {
        tintWeight = clamp(tintWeight, 0.14, 0.90);
    }
    vec3 composed = mix(vibrantBg, vertexColor.rgb, tintWeight);

    if (matMode == 3) {
        // 顶部柔和自然顶光镜面微晕，赋予悬浮毛玻璃卡片细腻光学厚度
        float vNorm = clamp(localPos.y / max(rectSize.y, 1.0), 0.0, 1.0);
        float topSheen = smoothstep(0.48, 0.0, vNorm);
        vec3 sheenCol = isLightSurface ? vec3(1.0, 1.0, 1.0) : vec3(0.76, 0.85, 0.98);
        float sheenAmt = isLightSurface ? 0.13 : 0.06;
        composed = mix(composed, sheenCol, topSheen * sheenAmt);
    }

    fragColor = vec4(composed * ColorModulator.rgb, finalAlpha);
}
