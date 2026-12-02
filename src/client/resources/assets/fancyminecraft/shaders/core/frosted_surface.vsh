#version 330
#extension GL_ARB_separate_shader_objects : require

layout(std140) uniform DynamicTransforms {
    mat4 ModelViewMat;
    mat4 TextureMat;
    vec4 ColorModulator;
    vec3 ModelOffset;
};
layout(std140) uniform Projection {
    mat4 ProjMat;
};

layout(location = 0) in vec3 Position;
layout(location = 1) in vec4 Color;
layout(location = 2) in vec2 UV0;
layout(location = 3) in ivec2 UV1;
layout(location = 4) in vec2 UV3;
layout(location = 5) in float LineWidth;

layout(location = 0) out vec4 vertexColor;
layout(location = 1) out vec2 localPos;
layout(location = 2) out vec2 rectSize;
layout(location = 3) out vec2 extraParams;
layout(location = 4) out float cornerRadius;
layout(location = 5) out vec2 screenUv;

void main() {
    vec4 clipPos = ProjMat * ModelViewMat * vec4(Position, 1.0);
    gl_Position = clipPos;
    vertexColor = Color;
    localPos = UV0;
    rectSize = UV3;
    extraParams = vec2(float(UV1.x) * 0.01, float(UV1.y));
    cornerRadius = LineWidth;
    // 将当前顶点的裁剪空间坐标直接换算为精确屏幕背景纹理坐标，窗体缩放/平移时毛玻璃背后世界 100% 锁死不漂移
    screenUv = (clipPos.xy / max(clipPos.w, 1e-4)) * 0.5 + 0.5;
}
