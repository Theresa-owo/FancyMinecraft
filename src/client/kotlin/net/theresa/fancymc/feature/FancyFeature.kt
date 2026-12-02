package net.theresa.fancymc.feature

import net.minecraft.client.Minecraft
import net.theresa.fancymc.dsl.UiBuilder
import net.theresa.fancymc.i18n.I18n
import net.theresa.fancymc.render.UiIcon

/**
 * 子功能自描述元数据。
 *
 * 所有对外展示文案均采用 i18n 键名，支持中英文运行时无缝热切换与跨模块多语言搜索。
 */
data class FeatureMeta(
	val id: String,
	val titleKey: String,
	val summaryKey: String,
	val icon: UiIcon,
	val category: FeatureCategory,
	val order: Int = 100,
	val supportsToggle: Boolean = true,
	val keywordKeys: List<String> = emptyList(),
) {
	fun localizedTitle(): String = I18n.tr(titleKey)
	fun localizedSummary(): String = I18n.tr(summaryKey)
	fun localizedKeywords(): List<String> = keywordKeys.map { I18n.tr(it) }
}

/**
 * FancyMinecraft 游戏子功能统一插件契约。
 *
 * 游戏中新增的每一项功能都应实现本接口并通过 [FeatureRegistry] 注册，
 * 管理页面会自动为其生成总览卡片、快捷开关、侧栏入口、配置详情页与全局搜索索引。
 */
interface FancyFeature {
	/** 子功能元数据。 */
	val meta: FeatureMeta

	/** 子功能当前是否处于启用状态。 */
	var enabled: Boolean

	/**
	 * 切换启用状态并处理必要的运行时刷新、配置持久化与通知反馈。
	 *
	 * @param host 来自管理界面的宿主句柄；在无界面启动/测试阶段可为 `null`。
	 */
	fun setEnabled(enabled: Boolean, host: FeatureHost? = null)

	/** 可选的独立命名空间配置编解码器。 */
	fun configCodec(): FeatureConfigCodec? = null

	/** 客户端初始化阶段钩子（位于配置加载完成之后）。 */
	fun onInitialize() {}

	/** 客户端每 Tick 钩子（仅在 [enabled] 为 `true` 时由注册中心调度）。 */
	fun onClientTick(mc: Minecraft) {}

	/** 可选的游戏内 HUD 渲染图层。 */
	fun hudLayer(): FeatureHudLayer? = null

	/** 使用声明式 [UiBuilder] 构建该子功能的详情配置界面。 */
	fun buildSettings(root: UiBuilder, host: FeatureHost)
}
