package net.theresa.fancymc.feature

import net.theresa.fancymc.render.UiIcon

/**
 * 游戏子功能一级领域分类。
 *
 * 左侧栏按一级领域收敛展示（空分类自动隐藏），所有分类名称均由内嵌语言文件驱动。
 */
enum class FeatureCategory(
	val labelKey: String,
	val icon: UiIcon,
	val order: Int,
) {
	/** 视觉与渲染增强（例如字体、界面接管）。 */
	VISUAL("fancyminecraft.category.visual", UiIcon.PALETTE, 10),

	/** 游戏内 HUD 浮层组件。 */
	HUD("fancyminecraft.category.hud", UiIcon.WIDGET, 20),

	/** 玩法与交互辅助。 */
	GAMEPLAY("fancyminecraft.category.gameplay", UiIcon.SLIDERS, 30),

	/** 实用工具与诊断辅助。 */
	UTILITY("fancyminecraft.category.utility", UiIcon.SETTINGS, 40),
}
