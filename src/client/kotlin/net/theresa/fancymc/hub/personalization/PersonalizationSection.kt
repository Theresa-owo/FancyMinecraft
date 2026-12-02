package net.theresa.fancymc.hub.personalization

import net.theresa.fancymc.dsl.UiBuilder
import net.theresa.fancymc.feature.FeatureHost
import net.theresa.fancymc.i18n.I18n

/**
 * 管理系统底部「个性化」页面的独立配置分段契约。
 *
 * 通过分段贡献者模式将主题、材质、强调色、动效、语言、性能与配置管理拆分为高内聚微模块，
 * 避免形成臃肿的单体设置工厂，同时支持全局跨页关键词检索。
 */
interface PersonalizationSection {
	/** 分段唯一稳定标识。 */
	val id: String

	/** 分段纵向排布顺序权重（升序）。 */
	val order: Int

	/** 分段标题 i18n 键。 */
	val titleKey: String

	/** 参与全局搜索的关键词 i18n 键列表。 */
	val keywordKeys: List<String>

	fun localizedTitle(): String = I18n.tr(titleKey)
	fun localizedKeywords(): List<String> = keywordKeys.map { I18n.tr(it) }

	/** 使用声明式 [UiBuilder] 构建该分段内的分组卡片与控件。 */
	fun build(root: UiBuilder, host: FeatureHost)
}
