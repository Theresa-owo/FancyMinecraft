package net.theresa.fancymc.render

import com.mojang.blaze3d.vertex.DefaultVertexFormat
import com.mojang.renderpearl.api.GpuFormat
import com.mojang.renderpearl.api.pipeline.RenderPipeline
import com.mojang.renderpearl.api.vertex.VertexFormat
import net.minecraft.client.renderer.RenderPipelines
import net.minecraft.resources.Identifier

/**
 * FancyMinecraft GPU 解析式圆角/超椭圆 SDF 与窗体局部毛玻璃/云母着色器管线注册中心。
 *
 * - [GUI_SDF_SHAPE]：4 顶点单 Quad 合批解析式超椭圆填充、绝对等宽描边与高斯柔和阴影；
 * - [GUI_FROSTED_SURFACE]：屏幕空间采样离屏高斯模糊背景纹理 + 解析式超椭圆裁切，呈现局部窗体毛玻璃与云母材质。
 */
object UiShaders {
	@Volatile
	private var registered = false

	val SDF_QUAD_FORMAT: VertexFormat = VertexFormat.builder(0)
		.addAttribute(DefaultVertexFormat.POSITION_SEMANTIC_NAME, GpuFormat.RGB32_FLOAT)
		.addAttribute(DefaultVertexFormat.COLOR_SEMANTIC_NAME, GpuFormat.RGBA8_UNORM)
		.addAttribute(DefaultVertexFormat.UV0_SEMANTIC_NAME, GpuFormat.RG32_FLOAT)
		.addAttribute(DefaultVertexFormat.UV1_SEMANTIC_NAME, GpuFormat.RG16_SINT)
		.addAttribute(DefaultVertexFormat.UV3_SEMANTIC_NAME, GpuFormat.RG32_FLOAT)
		.addAttribute(DefaultVertexFormat.LINE_WIDTH_SEMANTIC_NAME, GpuFormat.R32_FLOAT)
		.build()

	val GUI_SDF_SHAPE: RenderPipeline = run {
		val base = RenderPipelines.GUI
		val builder = RenderPipeline.builder()
			.withLocation(Identifier.fromNamespaceAndPath("fancyminecraft", "pipeline/sdf_rect"))
			.withVertexShader(Identifier.fromNamespaceAndPath("fancyminecraft", "core/sdf_rect"))
			.withFragmentShader(Identifier.fromNamespaceAndPath("fancyminecraft", "core/sdf_rect"))
			.withVertexBinding(0, SDF_QUAD_FORMAT)
			.withPrimitiveTopology(base.primitiveTopology)
			.withPolygonMode(base.polygonMode)
			.withCull(false)
		base.depthStencilState?.let { builder.withDepthStencilState(it) }
		for (layout in base.bindGroupLayouts) {
			builder.withBindGroupLayout(layout)
		}
		base.colorTargetStates.firstOrNull()?.let { builder.withColorTargetState(it) }
		builder.build()
	}

	val GUI_FROSTED_SURFACE: RenderPipeline = run {
		val base = RenderPipelines.GUI_TEXTURED
		val builder = RenderPipeline.builder()
			.withLocation(Identifier.fromNamespaceAndPath("fancyminecraft", "pipeline/frosted_surface"))
			.withVertexShader(Identifier.fromNamespaceAndPath("fancyminecraft", "core/frosted_surface"))
			.withFragmentShader(Identifier.fromNamespaceAndPath("fancyminecraft", "core/frosted_surface"))
			.withVertexBinding(0, SDF_QUAD_FORMAT)
			.withPrimitiveTopology(base.primitiveTopology)
			.withPolygonMode(base.polygonMode)
			.withCull(false)
		base.depthStencilState?.let { builder.withDepthStencilState(it) }
		for (layout in base.bindGroupLayouts) {
			builder.withBindGroupLayout(layout)
		}
		base.colorTargetStates.firstOrNull()?.let { builder.withColorTargetState(it) }
		builder.build()
	}

	fun ensureRegistered() {
		if (registered) return
		RenderPipelines.register(GUI_SDF_SHAPE)
		RenderPipelines.register(GUI_FROSTED_SURFACE)
		registered = true
	}
}
