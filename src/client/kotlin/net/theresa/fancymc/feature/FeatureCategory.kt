package net.theresa.fancymc.feature

/**
 * 游戏子功能分类。
 *
 * 用于「总览」页面归类展示与侧栏有序排布，所有分类名称均由内嵌语言文件驱动。
 */
enum class FeatureCategory(
	val labelKey: String,
	val order: Int,
) {
	/** 视觉与渲染增强（例如原生字体接管）。 */
	VISUAL("fancyminecraft.category.visual", 10),

	/** 游戏内 HUD 浮层组件。 */
	HUD("fancyminecraft.category.hud", 20),

	/** 玩法与交互辅助。 */
	GAMEPLAY("fancyminecraft.category.gameplay", 30),

	/** 实用工具与诊断辅助。 */
	UTILITY("fancyminecraft.category.utility", 40),
}
