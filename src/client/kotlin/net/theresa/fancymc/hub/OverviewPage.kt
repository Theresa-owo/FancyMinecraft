package net.theresa.fancymc.hub

import net.theresa.fancymc.core.Rect
import net.theresa.fancymc.core.UiContext
import net.theresa.fancymc.core.UiNode
import net.theresa.fancymc.dsl.UiBuilder
import net.theresa.fancymc.feature.FeatureCategory
import net.theresa.fancymc.feature.FeatureHost
import net.theresa.fancymc.feature.FeatureRegistry
import net.theresa.fancymc.i18n.I18n
import net.theresa.fancymc.layout.ContainerNode
import net.theresa.fancymc.layout.GridLayout
import net.theresa.fancymc.render.TextStyle
import net.theresa.fancymc.theme.UiTokens

/**
 * 分类无框图标阵区块（4 列自适应排布，与分组标题保持一致的桌面留白节奏）。
 */
class FeatureCategoryGrid(
	val header: String,
	val subtitle: String? = null,
	private val trailingHeaderControl: UiNode? = null,
) : ContainerNode() {
	private val grid = GridLayout(columns = 4, colGap = 8f, rowGap = 10f)

	init {
		if (trailingHeaderControl != null) {
			addChild(trailingHeaderControl)
		}
		addChild(grid)
	}

	fun addTile(tile: FramelessFeatureTile) {
		grid.add(tile)
	}

	private fun resolveColumns(availableWidth: Float): Int = when {
		availableWidth < 250f -> 2
		availableWidth < 370f -> 3
		else -> 4
	}

	private fun headerHeight(): Float {
		var h = 13.5f
		if (!subtitle.isNullOrEmpty()) {
			h += 2.5f + UiTokens.SECTION_FOOTER_LINE_H
		}
		return h + UiTokens.SECTION_HEADER_GAP + 2f
	}

	override fun measureHeight(availableWidth: Float): Float {
		grid.columns = resolveColumns(availableWidth)
		return headerHeight() + grid.measureHeight(availableWidth)
	}

	override fun layout(bounds: Rect) {
		super.layout(bounds)
		grid.columns = resolveColumns(bounds.width)
		trailingHeaderControl?.layout(Rect(bounds.right - 130f, bounds.y - 1f, 130f, 18f))
		val hh = headerHeight()
		grid.layout(Rect(bounds.x, bounds.y + hh, bounds.width, (bounds.height - hh).coerceAtLeast(0f)))
	}

	override fun onRender(ctx: UiContext) {
		val r = ctx.renderer
		val t = ctx.theme
		val tx = bounds.x + 2f
		val reserveRight = if (trailingHeaderControl != null) 118f else 4f
		val maxW = (bounds.width - reserveRight - 2f).coerceAtLeast(32f)
		r.drawStyledText(ctx.ellipsize(header, maxW), tx, bounds.y, TextStyle.SECTION_TITLE, t.textPrimary)
		if (!subtitle.isNullOrEmpty()) {
			val subMaxW = (bounds.width - 4f).coerceAtLeast(32f)
			r.drawStyledText(ctx.ellipsize(subtitle, subMaxW), tx, bounds.y + 15.5f, TextStyle.CAPTION, t.textSecondary)
		}
		trailingHeaderControl?.render(ctx)
		grid.render(ctx)
	}

	override fun matchesFilter(queryLower: String): Boolean {
		if (queryLower.isEmpty()) return true
		if (header.lowercase().contains(queryLower)) return true
		if (subtitle?.lowercase()?.contains(queryLower) == true) return true
		return grid.children.any { it.matchesFilter(queryLower) }
	}
}

/**
 * 管理系统「总览」与「一级领域」页面构建器（无框悬浮图标阵）。
 *
 * 单个功能单元与过滤胶囊视图拆分至同包 `OverviewTiles.kt`，本文件专注分组网格与页面装配。
 */
object OverviewPage {
	/** 总览当前是否仅显示已启用功能（运行时轻量状态）。 */
	var showEnabledOnly: Boolean = false

	fun build(root: UiBuilder, host: FeatureHost) {
		val allFeatures = FeatureRegistry.all()
		if (allFeatures.isEmpty()) {
			root.section(header = I18n.tr("fancyminecraft.overview.empty_header")) {
				text(I18n.tr("fancyminecraft.overview.empty_desc"), muted = true)
			}
			return
		}

		val totalCount = allFeatures.size
		val enabledCount = allFeatures.count { it.enabled }
		val filtered = if (showEnabledOnly) allFeatures.filter { it.enabled } else allFeatures

		val filterControl = OverviewFilterPills(showEnabledOnly) { enabledOnly ->
			showEnabledOnly = enabledOnly
			host.requestRebuild()
		}

		if (filtered.isEmpty()) {
			val emptyGrid = FeatureCategoryGrid(
				header = I18n.tr("fancyminecraft.nav.overview"),
				subtitle = I18n.tr("fancyminecraft.overview.status_footer", enabledCount, totalCount),
				trailingHeaderControl = filterControl,
			)
			root.add(emptyGrid)
			root.section(header = I18n.tr("fancyminecraft.overview.empty_header")) {
				text(I18n.tr("fancyminecraft.overview.empty_enabled_desc"), muted = true)
			}
			return
		}

		val grouped = filtered.groupBy { it.meta.category }.entries.toList()
		for ((index, entry) in grouped.withIndex()) {
			val (category, list) = entry
			val subtitle = if (index == 0) {
				I18n.tr("fancyminecraft.overview.status_footer", enabledCount, totalCount)
			} else {
				null
			}
			val gridSection = FeatureCategoryGrid(
				header = I18n.tr(category.labelKey),
				subtitle = subtitle,
				trailingHeaderControl = if (index == 0) filterControl else null,
			)
			for (feature in list) {
				gridSection.addTile(FramelessFeatureTile(feature, host))
			}
			root.add(gridSection)
		}
	}

	/** 构建单个一级领域的无框图标阵视图（供左侧领域导航点击展示）。 */
	fun buildCategory(root: UiBuilder, category: FeatureCategory, host: FeatureHost) {
		val list = FeatureRegistry.byCategory(category)
		if (list.isEmpty()) {
			root.section(header = I18n.tr("fancyminecraft.overview.empty_header")) {
				text(I18n.tr("fancyminecraft.overview.empty_desc"), muted = true)
			}
			return
		}
		val enabledCount = list.count { it.enabled }
		val gridSection = FeatureCategoryGrid(
			header = I18n.tr(category.labelKey),
			subtitle = I18n.tr("fancyminecraft.overview.status_footer", enabledCount, list.size),
		)
		for (feature in list) {
			gridSection.addTile(FramelessFeatureTile(feature, host))
		}
		root.add(gridSection)
	}
}
