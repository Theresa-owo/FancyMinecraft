package net.theresa.fancymc.hub

import net.theresa.fancymc.dsl.UiBuilder
import net.theresa.fancymc.feature.FancyFeature
import net.theresa.fancymc.feature.FeatureHost
import net.theresa.fancymc.feature.FeatureRegistry
import net.theresa.fancymc.hub.personalization.PersonalizationRegistry
import net.theresa.fancymc.hub.personalization.PersonalizationSection
import net.theresa.fancymc.i18n.I18n
import net.theresa.fancymc.layout.ContainerNode
import net.theresa.fancymc.layout.ScrollContainer
import net.theresa.fancymc.render.UiIcon
import net.theresa.fancymc.theme.ThemeManager

/**
 * 管理系统双层检索引擎：
 * 1. 页内检索：按 `UiNode.matchesFilter` 精确过滤当前页面的分组与控件；
 * 2. 跨模块全局检索：当处于总览页或当前页无命中时，跨所有已注册 [FancyFeature] 与 [PersonalizationSection]
 *    进行多语言标题/简介/关键词匹配，并生成可一键直达的结果页面。
 */
object HubSearchEngine {
	data class GlobalMatches(
		val features: List<FancyFeature>,
		val personalizationSections: List<PersonalizationSection>,
	) {
		val isEmpty: Boolean
			get() = features.isEmpty() && personalizationSections.isEmpty()
	}

	/** 对指定滚动页面执行页内节点可见性过滤，返回是否至少命中 1 个可见分组或节点。 */
	fun filterPage(scroll: ScrollContainer, query: String): Boolean {
		val q = query.trim().lowercase()
		val inner = scroll.content as? ContainerNode ?: return true
		var anyVisible = false
		for (child in inner.children) {
			if (q.isEmpty()) {
				child.visible = true
				anyVisible = true
			} else {
				val hit = child.matchesFilter(q)
				child.visible = hit
				if (hit) anyVisible = true
			}
		}
		return anyVisible
	}

	/** 跨全部已注册子功能与个性化分段检索匹配项。 */
	fun searchGlobal(query: String): GlobalMatches {
		val q = query.trim().lowercase()
		if (q.isEmpty()) return GlobalMatches(emptyList(), emptyList())

		val matchedFeatures = FeatureRegistry.all().filter { feature ->
			val m = feature.meta
			m.id.lowercase().contains(q) ||
				m.localizedTitle().lowercase().contains(q) ||
				m.localizedSummary().lowercase().contains(q) ||
				I18n.tr(m.category.labelKey).lowercase().contains(q) ||
				m.localizedKeywords().any { it.lowercase().contains(q) }
		}

		val matchedPersonalization = PersonalizationRegistry.all().filter { sec ->
			sec.id.lowercase().contains(q) ||
				sec.localizedTitle().lowercase().contains(q) ||
				sec.localizedKeywords().any { it.lowercase().contains(q) }
		}

		return GlobalMatches(matchedFeatures, matchedPersonalization)
	}

	/** 构建全局跨模块搜索结果页（命中时提供一键直达，未命中时展示简洁空态卡）。 */
	fun buildGlobalResultsPage(root: UiBuilder, query: String, matches: GlobalMatches, host: FeatureHost) {
		if (matches.isEmpty) {
			root.section(header = I18n.tr("fancyminecraft.search.empty_header")) {
				text(I18n.tr("fancyminecraft.search.empty_desc", query.trim()), muted = true)
			}
			return
		}

		if (matches.features.isNotEmpty()) {
			val gridSection = FeatureCategoryGrid(header = I18n.tr("fancyminecraft.search.features_header"))
			for (feature in matches.features) {
				gridSection.addTile(FeatureOverviewTile(feature, host))
			}
			root.add(gridSection)
		}

		if (matches.personalizationSections.isNotEmpty()) {
			root.section(header = I18n.tr("fancyminecraft.nav.personalization")) {
				for (section in matches.personalizationSections) {
					navRow(
						title = section.localizedTitle(),
						value = I18n.tr("fancyminecraft.nav.personalization"),
						icon = UiIcon.APPEARANCE,
						iconBg = ThemeManager.current.accent,
					) {
						host.navigateToPersonalization()
					}
				}
			}
		}
	}
}
