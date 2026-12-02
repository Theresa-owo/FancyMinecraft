package net.theresa.fancymc.feature

import net.theresa.fancymc.components.ToastManager
import net.theresa.fancymc.core.UiContext

/**
 * 管理页面向各子功能与个性化分段注入的宿主能力句柄（依赖倒置边界）。
 *
 * 所有子功能模块与个性化分段严禁直接持有或引用具体 Screen 类，
 * 只能通过该接口请求弹窗上下文、发送通知、刷新页面、保存配置或执行路由跳转。
 */
interface FeatureHost {
	/** 返回当前用于显示弹出菜单、操作面板或确认对话框的交互上下文。 */
	fun interactionContext(): UiContext

	/** 向全局共享毛玻璃通知中心推送一条操作反馈。 */
	fun notify(
		title: String,
		message: String,
		type: ToastManager.ToastType = ToastManager.ToastType.INFO,
	)

	/** 当动态列表（如重扫字体、切换语言或重置配置）变更时，请求安全重建当前页面树并尽量保留滚动位置。 */
	fun requestRebuild()

	/** 触发模块化配置同步与落盘。 */
	fun saveConfig()

	/** 跳转至指定 ID 的子功能详情页。 */
	fun navigateToFeature(featureId: String)

	/** 跳转至底部「个性化」设置页。 */
	fun navigateToPersonalization()
}
