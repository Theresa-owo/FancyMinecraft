package net.theresa.fancymc.demo

/**
 * 演示工作台与游戏内 HUD 小组件共享可变运行时状态（由 [net.theresa.fancymc.config.FancyConfig] 负责读写持久化）。
 */
object DemoState {
	var reducedMotion: Boolean = false

	// ---- 游戏内 FancyHUD 小组件 ----
	var hudEnabled: Boolean = true
	var hudShowCoords: Boolean = true
	var hudX: Float = 14f
	var hudY: Float = 14f
	var hudRadius: Float = 10f
	var hudOpacity: Float = 0.85f
	var hudScale: Float = 1.0f
	var hudTitle: String = "FancyHUD"
	var hudAccent: Int = 0xFF2563EB.toInt()

	// ---- 控件预览状态 ----
	var gallerySwitchA: Boolean = true
	var gallerySwitchB: Boolean = false
	var gallerySegmentIndex: Int = 1
	var gallerySliderA: Float = 68f
	var galleryDropdownIndex: Int = 0
	var galleryColor: Int = 0xFF2563EB.toInt()
	var galleryText: String = "Fancy Analytic SDF"

	// ---- UI 设计规范页交互辅助状态 ----
	var specShowRedlines: Boolean = true
	var specShowGuides: Boolean = true
	var specInputText: String = "12px / 6px Concentric"
	var specSegmentIndex: Int = 1
	var specDropdownIndex: Int = 0
	var specSliderValue: Float = 64f
	var specSwitchOn: Boolean = true
	var specAccentKey: String = "blue"
	var specWellColor: Int = 0xFF2563EB.toInt()
}
