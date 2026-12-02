package net.theresa.fancymc.hub

import net.theresa.fancymc.dsl.UiBuilder
import net.theresa.fancymc.feature.FancyFeature
import net.theresa.fancymc.feature.FeatureHost
import net.theresa.fancymc.feature.FeaturePage
import net.theresa.fancymc.feature.FeatureRegistry
import net.theresa.fancymc.hub.personalization.PersonalizationRegistry
import net.theresa.fancymc.hub.personalization.PersonalizationSection
import net.theresa.fancymc.i18n.I18n
import net.theresa.fancymc.layout.ContainerNode
import net.theresa.fancymc.layout.ScrollContainer
import net.theresa.fancymc.render.UiIcon
import net.theresa.fancymc.theme.ThemeManager

/**
 * 管理系统双层跨级检索引擎：
 * 1. 页内检索：按 `UiNode.matchesFilter` 精确过滤当前页面的分组与控件；
 * 2. 跨模块跨层级全局检索：递归遍历所有已注册 [FancyFeature]、任意深度 [FeaturePage] 树及 [PersonalizationSection]，
 *    清晰展示路径并支持一步直达目标二级/三级页面。
 */
object HubSearchEngine {
	data class SubPageMatch(
		val feature: FancyFeature,
		val pagePath: List<String>,
		val page: FeaturePage,
		val breadcrumbPath: String,
	)

	data class GlobalMatches(
		val features: List<FancyFeature>,
		val subPages: List<SubPageMatch>,
		val personalizationSections: List<PersonalizationSection>,
	) {
		val isEmpty: Boolean
			get() = features.isEmpty() && subPages.isEmpty() && personalizationSections.isEmpty()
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

	/** 跨全部已注册子功能、递归子页面与个性化分段检索匹配项。 */
	fun searchGlobal(query: String): GlobalMatches {
		val q = query.trim().lowercase()
		if (q.isEmpty()) return GlobalMatches(emptyList(), emptyList(), emptyList())

		val allFeatures = FeatureRegistry.all()
		val matchedFeatures = allFeatures.filter { feature ->
			val m = feature.meta
			m.id.lowercase().contains(q) ||
				m.localizedTitle().lowercase().contains(q) ||
				m.localizedSummary().lowercase().contains(q) ||
				I18n.tr(m.category.labelKey).lowercase().contains(q) ||
				m.localizedKeywords().any { it.lowercase().contains(q) }
		}

		val matchedSubPages = ArrayList<SubPageMatch>()
		for (feature in allFeatures) {
			val prefix = listOf(I18n.tr(feature.meta.category.labelKey), feature.meta.localizedTitle())
			collectSubPageMatches(
				feature = feature,
				pages = feature.subPages(),
				idPrefix = emptyList(),
				labelPrefix = prefix,
				queryLower = q,
				out = matchedSubPages,
			)
		}

		val matchedPersonalization = PersonalizationRegistry.all().filter { sec ->
			sec.id.lowercase().contains(q) ||
				sec.localizedTitle().lowercase().contains(q) ||
				sec.localizedKeywords().any { it.lowercase().contains(q) }
		}

		return GlobalMatches(matchedFeatures, matchedSubPages, matchedPersonalization)
	}

	private fun collectSubPageMatches(
		feature: FancyFeature,
		pages: List<FeaturePage>,
		idPrefix: List<String>,
		labelPrefix: List<String>,
		queryLower: String,
		out: MutableList<SubPageMatch>,
	) {
		for (page in pages) {
			val nextIds = idPrefix + page.id
			val nextLabels = labelPrefix + page.localizedTitle()
			val hit = page.id.lowercase().contains(queryLower) ||
				page.localizedTitle().lowercase().contains(queryLower) ||
				page.localizedSummary().lowercase().contains(queryLower) ||
				page.localizedKeywords().any { it.lowercase().contains(queryLower) }
			if (hit) {
				out.add(
					SubPageMatch(
						feature = feature,
						pagePath = nextIds,
						page = page,
						breadcrumbPath = nextLabels.joinToString(" / "),
					),
				)
			}
			if (page.subPages.isNotEmpty()) {
				collectSubPageMatches(feature, page.subPages, nextIds, nextLabels, queryLower, out)
			}
		}
	}

	/** 构建全局跨级搜索结果页（命中时提供一键直达，未命中时展示简洁空态）。 */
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
				gridSection.addTile(FramelessFeatureTile(feature, host))
			}
			root.add(gridSection)
		}

		if (matches.subPages.isNotEmpty()) {
			root.section(header = I18n.tr("fancyminecraft.search.pages_header")) {
				for (hit in matches.subPages) {
					navRow(
						title = hit.page.localizedTitle(),
						value = hit.breadcrumbPath,
						icon = hit.page.icon ?: hit.feature.meta.icon,
						iconBg = ThemeManager.current.accent,
					) {
						host.navigateToFeaturePage(hit.feature.meta.id, hit.pagePath)
					}
				}
			}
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
