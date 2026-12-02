package net.theresa.fancymc.font

import com.mojang.renderpearl.api.pipeline.RenderPipeline
import net.minecraft.client.renderer.RenderPipelines
import net.minecraft.resources.Identifier

/**
 * FancyMinecraft 高清字体专享 RenderPipeline 注册中心。
 *
 * 复用 `GUI_TEXT_SNIPPET` 的标准顶点布局与透明混合状态，但将片元着色器替换为
 * 无 `0.1` Alpha 硬丢弃 + 自适应亮暗双极感知补偿的 `fancyminecraft:core/hd_text`。
 */
object HdTextPipeline {
	@Volatile
	private var registered = false

	val GUI_HD_TEXT: RenderPipeline = RenderPipeline.builder(RenderPipelines.GUI_TEXT_SNIPPET)
		.withLocation(Identifier.fromNamespaceAndPath("fancyminecraft", "pipeline/hd_text_gui"))
		.withFragmentShader(Identifier.fromNamespaceAndPath("fancyminecraft", "core/hd_text"))
		.withShaderDefine("IS_GRAYSCALE")
		.build()

	fun ensureRegistered() {
		if (registered) return
		RenderPipelines.register(GUI_HD_TEXT)
		registered = true
	}
}
