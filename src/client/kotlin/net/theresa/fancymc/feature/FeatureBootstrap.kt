package net.theresa.fancymc.feature

import net.theresa.fancymc.feature.font.NativeFontFeature
import net.theresa.fancymc.feature.gui.VanillaGuiFeature

/**
 * 内置游戏子功能统一装配入口。
 *
 * 未来在游戏内新增的任何新功能，只需实现 [FancyFeature] 并在此注册一行，
 * 无需改动管理系统主页面、侧栏导航、搜索器、HUD 宿主或核心配置中心。
 */
object FeatureBootstrap {
	@Volatile
	private var registered: Boolean = false

	@Synchronized
	fun ensureRegistered() {
		if (registered) return
		FeatureRegistry.register(NativeFontFeature)
		FeatureRegistry.register(VanillaGuiFeature)
		registered = true
	}
}
