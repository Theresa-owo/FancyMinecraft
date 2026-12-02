package net.theresa.fancymc.feature

import net.minecraft.client.Minecraft
import net.theresa.fancymc.render.UiRenderer
import net.theresa.fancymc.theme.UiTheme

/**
 * 子功能可选的游戏内 HUD 渲染扩展契约。
 *
 * 任何需要在游戏主画面叠加浮岛/信息层的未来子功能，只需在其 [FancyFeature.hudLayer] 返回本接口实现，
 * 即可由全局 `FancyHudHost` 统一调度渲染、自动遵循原版 `F1` 隐藏开关并按需触发 0 延迟离屏毛玻璃。
 */
interface FeatureHudLayer {
	/** 图层唯一标识（通常与所属功能 ID 一致）。 */
	val id: String

	/** 该 HUD 图层是否需要采样实时 3D 世界离屏高斯模糊纹理。 */
	val requiresBackdropBlur: Boolean
		get() = true

	/** 判断当前帧该图层是否可见（调用方已保证所属功能启用且未触发原版 `F1` 隐藏）。 */
	fun isVisible(mc: Minecraft): Boolean

	/** 绘制该 HUD 图层。 */
	fun render(
		mc: Minecraft,
		renderer: UiRenderer,
		theme: UiTheme,
		deltaSeconds: Float,
	)
}
