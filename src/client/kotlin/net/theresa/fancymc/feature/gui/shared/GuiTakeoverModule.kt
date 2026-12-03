package net.theresa.fancymc.feature.gui.shared

import net.theresa.fancymc.ui.ScreenAdapter

/**
 * 原版 GUI 接管领域模块插件契约。
 *
 * 五大业务域（worlds / options / multiplayer / ingame / system）各自实现此契约，
 * 由 [net.theresa.fancymc.feature.gui.VanillaGuiFeature] 在初始化时一键挂载至全局路由，
 * 实现零耦合即插即用与并行开发零冲突。
 */
interface GuiTakeoverModule {
	/** 领域模块唯一标识（如 `worlds` / `options` / `multiplayer` / `ingame` / `system`）。 */
	val moduleId: String

	/** 返回本领域注册的全部原版 Screen 接管适配器列表。 */
	fun createAdapters(): List<ScreenAdapter>
}
