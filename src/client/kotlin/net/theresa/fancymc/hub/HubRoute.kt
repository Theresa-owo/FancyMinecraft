package net.theresa.fancymc.hub

import net.theresa.fancymc.core.Rect
import net.theresa.fancymc.feature.FeatureCategory
import net.theresa.fancymc.feature.FeatureRegistry
import net.theresa.fancymc.i18n.I18n
import net.theresa.fancymc.render.UiIcon
import net.theresa.fancymc.theme.UiTokens

/**
 * 管理系统不可变导航路由定义（支持一级领域、二级功能详情及任意深度子页面）。
 */
sealed class HubRoute {
	/** 首页「总览」：聚合展示所有已注册游戏功能。 */
	data object Overview : HubRoute()

	/** 左侧栏一级领域分类视图（仅展示归属该领域的功能图标阵）。 */
	data class Category(val category: FeatureCategory) : HubRoute()

	/**
	 * 具体游戏子功能详情或嵌套子页面。
	 *
	 * - `pagePath` 为空时代表该功能的根配置页；
	 * - `pagePath` 非空时逐级解析 [net.theresa.fancymc.feature.FeaturePage] 树。
	 */
	data class FeatureDetail(
		val featureId: String,
		val pagePath: List<String> = emptyList(),
	) : HubRoute()

	/** 底部统一「个性化」系统设置页。 */
	data object Personalization : HubRoute()

	/** 解析当前路由对应的顶栏与面包屑本地化标题。 */
	fun localizedTitle(): String = when (this) {
		Overview -> I18n.tr("fancyminecraft.nav.overview")
		is Category -> I18n.tr(category.labelKey)
		Personalization -> I18n.tr("fancyminecraft.nav.personalization")
		is FeatureDetail -> {
			val feature = FeatureRegistry.findById(featureId)
			if (pagePath.isEmpty()) {
				feature?.meta?.localizedTitle() ?: featureId
			} else {
				feature?.resolveSubPage(pagePath)?.localizedTitle() ?: pagePath.last()
			}
		}
	}

	/** 供侧栏展示的统一单色 SDF 图标。 */
	fun icon(): UiIcon = when (this) {
		Overview -> UiIcon.COMPONENTS
		is Category -> category.icon
		Personalization -> UiIcon.APPEARANCE
		is FeatureDetail -> {
			val feature = FeatureRegistry.findById(featureId)
			val pageIcon = if (pagePath.isNotEmpty()) feature?.resolveSubPage(pagePath)?.icon else null
			pageIcon ?: feature?.meta?.icon ?: UiIcon.SETTINGS
		}
	}
}

/** 顶栏面包屑单个可交互节点。 */
data class BreadcrumbSegment(
	val index: Int,
	val label: String,
	val route: HubRoute,
	val isCurrent: Boolean,
)

/**
 * 不可变多级导航栈（驱动面包屑顶栏、返回按键与水平 Push/Pop 过渡动效）。
 */
data class HubNavStack(
	val entries: List<HubRoute>,
) {
	init {
		require(entries.isNotEmpty()) { "HubNavStack 至少包含 1 个根路由" }
	}

	val root: HubRoute get() = entries.first()
	val current: HubRoute get() = entries.last()
	val depth: Int get() = entries.size
	val canPop: Boolean get() = entries.size > 1

	/** 解析当前栈应高亮的侧栏一级项（恒为一阶根：`Overview` / `Category` / `Personalization`）。 */
	fun sidebarRoute(): HubRoute = when (val r = root) {
		HubRoute.Overview, is HubRoute.Category, HubRoute.Personalization -> r
		is HubRoute.FeatureDetail -> {
			val cat = FeatureRegistry.findById(r.featureId)?.meta?.category
			if (cat != null) HubRoute.Category(cat) else HubRoute.Overview
		}
	}

	/** 生成当前导航栈对应的顶栏面包屑序列。 */
	fun breadcrumbs(): List<BreadcrumbSegment> = entries.mapIndexed { idx, route ->
		BreadcrumbSegment(
			index = idx,
			label = route.localizedTitle(),
			route = route,
			isCurrent = idx == entries.lastIndex,
		)
	}

	/** 切换一级领域根节点（重置为单层根栈）。 */
	fun switchRoot(newRoot: HubRoute): HubNavStack = HubNavStack(listOf(newRoot))

	/** 向栈顶压入下级路由（避免连续重复压入相同路由）。 */
	fun push(route: HubRoute): HubNavStack =
		if (route == current) this else HubNavStack(entries + route)

	/** 弹出栈顶返回上一级；若已在栈底则原样返回。 */
	fun pop(): HubNavStack =
		if (entries.size <= 1) this else HubNavStack(entries.dropLast(1))

	/** 点击面包屑指定层级直接回退至该层。 */
	fun popToIndex(index: Int): HubNavStack {
		val target = index.coerceIn(0, entries.lastIndex)
		return if (target == entries.lastIndex) this else HubNavStack(entries.subList(0, target + 1))
	}

	/** 一键退回当前所属一级领域顶层。 */
	fun popToRoot(): HubNavStack =
		if (entries.size <= 1) this else HubNavStack(listOf(entries.first()))

	/**
	 * 导航至指定子功能或其任意深度的嵌套子页面。
	 *
	 * - 若当前根为 [HubRoute.Overview] 或目标功能所属 [HubRoute.Category] 且非跨级搜索跳转，保留当前根便于返回；
	 * - 否则自动以目标功能所属 [HubRoute.Category] 作为语义根，逐级压入每一层以呈现完整面包屑链路。
	 */
	fun navigateToFeature(
		featureId: String,
		pagePath: List<String> = emptyList(),
		useCategoryRoot: Boolean = false,
	): HubNavStack {
		val feature = FeatureRegistry.findById(featureId) ?: return this
		val baseRoot = if (!useCategoryRoot && (root == HubRoute.Overview || root == HubRoute.Category(feature.meta.category))) {
			root
		} else {
			HubRoute.Category(feature.meta.category)
		}
		val chain = ArrayList<HubRoute>(2 + pagePath.size)
		chain.add(baseRoot)
		chain.add(HubRoute.FeatureDetail(featureId))
		val acc = ArrayList<String>(pagePath.size)
		for (seg in pagePath) {
			acc.add(seg)
			if (feature.resolveSubPage(acc) != null) {
				chain.add(HubRoute.FeatureDetail(featureId, acc.toList()))
			} else {
				break
			}
		}
		return HubNavStack(chain)
	}

	companion object {
		/** 根据初始目标路由构建合理且可返回的导航栈。 */
		fun initial(initialRoute: HubRoute = HubRoute.Overview): HubNavStack = when (initialRoute) {
			HubRoute.Overview, is HubRoute.Category, HubRoute.Personalization -> HubNavStack(listOf(initialRoute))
			is HubRoute.FeatureDetail -> {
				val feature = FeatureRegistry.findById(initialRoute.featureId)
				if (feature == null) {
					HubNavStack(listOf(HubRoute.Overview))
				} else {
					HubNavStack(listOf(HubRoute.Category(feature.meta.category)))
						.navigateToFeature(initialRoute.featureId, initialRoute.pagePath, useCategoryRoot = true)
				}
			}
		}
	}
}

/**
 * 管理系统主窗口与双栏骨架几何布局快照。
 *
 * 严格遵循设计规范第 01 章：
 * - 最大窗口 `656×420`，侧栏 `152..162px`，顶栏 `32px`，窗角内距 `6px`；
 * - 所有矩形均经过 [UiTokens.snapRectToPixels] 量化至物理像素栅格。
 */
data class HubLayout(
	val windowRect: Rect,
	val sidebarRect: Rect,
	val topbarRect: Rect,
	val contentViewportRect: Rect,
	val toastAnchorRect: Rect,
	val searchBoxRect: Rect,
	val profileRowRect: Rect,
	val overviewRowRect: Rect,
	val featuresSeparatorY: Float,
	val featuresViewportRect: Rect,
	val personalizationSeparatorY: Float,
	val personalizationRowRect: Rect,
	val footerRowRect: Rect,
	val showSidebarFooter: Boolean,
	val navRowHeight: Float,
	val navRowGap: Float,
) {
	companion object {
		val EMPTY = HubLayout(
			windowRect = Rect.EMPTY,
			sidebarRect = Rect.EMPTY,
			topbarRect = Rect.EMPTY,
			contentViewportRect = Rect.EMPTY,
			toastAnchorRect = Rect.EMPTY,
			searchBoxRect = Rect.EMPTY,
			profileRowRect = Rect.EMPTY,
			overviewRowRect = Rect.EMPTY,
			featuresSeparatorY = 0f,
			featuresViewportRect = Rect.EMPTY,
			personalizationSeparatorY = 0f,
			personalizationRowRect = Rect.EMPTY,
			footerRowRect = Rect.EMPTY,
			showSidebarFooter = true,
			navRowHeight = 25f,
			navRowGap = 3f,
		)

		fun compute(screenWidth: Int, screenHeight: Int): HubLayout {
			val maxW = (screenWidth - 28f).coerceAtLeast(340f)
			val maxH = (screenHeight - 26f).coerceAtLeast(260f)
			val rawWinW = maxW.coerceAtMost(UiTokens.WINDOW_MAX_W)
			val rawWinH = maxH.coerceAtMost(UiTokens.WINDOW_MAX_H)
			val windowRect = UiTokens.snapRectToPixels(
				(screenWidth - rawWinW) * 0.5f,
				(screenHeight - rawWinH) * 0.5f,
				rawWinW,
				rawWinH,
			)
			val wx = windowRect.x
			val wy = windowRect.y
			val winW = windowRect.width
			val winH = windowRect.height

			val rawSideW = (winW * 0.238f).coerceIn(UiTokens.SIDEBAR_MIN_W, UiTokens.SIDEBAR_MAX_W)
			val sidebarRect = UiTokens.snapRectToPixels(wx, wy, rawSideW, winH)
			val sideW = sidebarRect.width
			val topH = UiTokens.TOPBAR_H
			val sidePad = UiTokens.SIDEBAR_PAD
			val sideInnerW = sideW - sidePad * 2f

			val topbarRect = UiTokens.snapRectToPixels(wx + sideW, wy, winW - sideW, topH)
			val contentViewportRect = Rect(wx + sideW, wy, winW - sideW, (winH - 2f).coerceAtLeast(48f))
			val toastAnchorRect = Rect(wx + sideW, topbarRect.bottom, winW - sideW, (winH - topbarRect.height).coerceAtLeast(48f))

			val compactHeight = winH < 312f
			val navRowH = if (compactHeight) 22f else 25f
			val navRowGap = if (compactHeight) 2f else 3f

			val searchBoxRect = UiTokens.snapRectToPixels(wx + sidePad, wy + 34f, sideInnerW, UiTokens.CONTROL_H)
			val profileH = if (compactHeight) 26f else 30f
			val profileRowRect = Rect(wx + sidePad, searchBoxRect.bottom + (if (compactHeight) 4f else 6f), sideInnerW, profileH)

			val overviewY = profileRowRect.bottom + (if (compactHeight) 6f else 8f)
			val overviewRowRect = UiTokens.snapRectToPixels(wx + sidePad, overviewY, sideInnerW, navRowH)

			val featuresSeparatorY = overviewRowRect.bottom + (if (compactHeight) 4.5f else 6f)
			val featuresTop = featuresSeparatorY + (if (compactHeight) 4.5f else 6f)

			val footH = 24f
			val footerRowRect = Rect(wx + sidePad, wy + winH - sidePad - footH, sideInnerW, footH)
			val reservedBottomWithFooter = sidePad + footH + 8f + navRowH + 10f
			val showFooter = (wy + winH - reservedBottomWithFooter - featuresTop) >= (navRowH + 6f)

			val personalizationBottom = if (showFooter) {
				footerRowRect.y - 8f
			} else {
				wy + winH - sidePad
			}
			val personalizationRowRect = UiTokens.snapRectToPixels(
				wx + sidePad,
				personalizationBottom - navRowH,
				sideInnerW,
				navRowH,
			)
			val personalizationSeparatorY = personalizationRowRect.y - (if (compactHeight) 4.5f else 6f)
			val featuresBottom = (personalizationSeparatorY - (if (compactHeight) 4.5f else 6f)).coerceAtLeast(featuresTop + navRowH)
			val featuresViewportRect = Rect(wx + sidePad, featuresTop, sideInnerW, (featuresBottom - featuresTop).coerceAtLeast(navRowH))

			return HubLayout(
				windowRect = windowRect,
				sidebarRect = sidebarRect,
				topbarRect = topbarRect,
				contentViewportRect = contentViewportRect,
				toastAnchorRect = toastAnchorRect,
				searchBoxRect = searchBoxRect,
				profileRowRect = profileRowRect,
				overviewRowRect = overviewRowRect,
				featuresSeparatorY = featuresSeparatorY,
				featuresViewportRect = featuresViewportRect,
				personalizationSeparatorY = personalizationSeparatorY,
				personalizationRowRect = personalizationRowRect,
				footerRowRect = footerRowRect,
				showSidebarFooter = showFooter,
				navRowHeight = navRowH,
				navRowGap = navRowGap,
			)
		}
	}
}
