package net.theresa.fancymc.hub

import net.theresa.fancymc.core.Rect
import net.theresa.fancymc.feature.FeatureRegistry
import net.theresa.fancymc.i18n.I18n
import net.theresa.fancymc.render.UiIcon
import net.theresa.fancymc.theme.UiTokens

/**
 * 管理系统不可变导航路由定义。
 */
sealed class HubRoute {
	/** 首页「总览」：展示所有已注册游戏功能及快捷启停开关。 */
	data object Overview : HubRoute()

	/** 具体游戏子功能详情配置页。 */
	data class FeatureDetail(val featureId: String) : HubRoute()

	/** 底部统一「个性化」系统设置页。 */
	data object Personalization : HubRoute()

	/** 解析当前路由对应的顶栏与导航本地化标题。 */
	fun localizedTitle(): String = when (this) {
		Overview -> I18n.tr("fancyminecraft.nav.overview")
		Personalization -> I18n.tr("fancyminecraft.nav.personalization")
		is FeatureDetail -> FeatureRegistry.findById(featureId)?.meta?.localizedTitle() ?: featureId
	}

	/** 供侧栏展示的统一单色 SDF 图标。 */
	fun icon(): UiIcon = when (this) {
		Overview -> UiIcon.COMPONENTS
		Personalization -> UiIcon.APPEARANCE
		is FeatureDetail -> FeatureRegistry.findById(featureId)?.meta?.icon ?: UiIcon.SETTINGS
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
