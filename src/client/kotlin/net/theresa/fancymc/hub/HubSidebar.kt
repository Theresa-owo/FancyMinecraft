package net.theresa.fancymc.hub

import net.minecraft.client.input.CharacterEvent
import net.minecraft.client.input.KeyEvent
import net.theresa.fancymc.animation.AnimatedFloat
import net.theresa.fancymc.animation.SpringFloat
import net.theresa.fancymc.components.FancyTextField
import net.theresa.fancymc.core.Rect
import net.theresa.fancymc.core.UiContext
import net.theresa.fancymc.core.UiInput
import net.theresa.fancymc.feature.FeatureCategory
import net.theresa.fancymc.feature.FeatureRegistry
import net.theresa.fancymc.i18n.I18n
import net.theresa.fancymc.render.ColorUtil
import net.theresa.fancymc.render.TextStyle
import net.theresa.fancymc.render.UiIcon
import net.theresa.fancymc.theme.UiTokens
import kotlin.math.abs

/**
 * 管理系统左侧一级领域收敛导航栏（Category Sidebar）。
 *
 * 架构演进要点：
 * - 侧栏永不平铺单个子功能，始终稳定收敛为 `总览 + 动态非空一级领域 (画面 / HUD / 玩法 / 工具) + 个性化`；
 * - 无论扩展至多少功能与多级子菜单，侧栏均保持精简清爽、无空分类页面；
 * - 全侧栏维持唯一双铅垂基准轴（`axisIconCx = boxX + 12.5f`，`axisTextX = boxX + 24.5f`），悬停严禁切换字重。
 */
class HubSidebar(
	private val onSearchChanged: (String) -> Unit,
	private val onSelectRoot: (HubRoute) -> Unit,
) {
	val searchField: FancyTextField = FancyTextField(
		value = "",
		placeholder = I18n.tr("fancyminecraft.app.search_placeholder"),
		showSearchIcon = true,
		onChanged = onSearchChanged,
	)

	private var layout: HubLayout = HubLayout.EMPTY
	private var activeSidebarRoute: HubRoute = HubRoute.Overview
	private var categoryScrollOffset: Float = 0f
	private var indicatorInitialized: Boolean = false

	private val indicatorYSpring = SpringFloat.interactive(0f)
	private val hoverAnims = HashMap<String, AnimatedFloat>()

	fun updateLayout(newLayout: HubLayout) {
		layout = newLayout
		searchField.layout(newLayout.searchBoxRect)
		val categories = FeatureRegistry.activeCategories()
		clampCategoryScroll(categories.size)
		if (indicatorInitialized) {
			resolveRouteRowRect(activeSidebarRoute, categories)?.let {
				indicatorYSpring.snap(it.y)
			}
		}
	}

	fun setActiveRoot(route: HubRoute) {
		activeSidebarRoute = route
	}

	fun refreshLocalizedLabels() {
		searchField.placeholder = I18n.tr("fancyminecraft.app.search_placeholder")
	}

	private fun hoverAnimFor(key: String): AnimatedFloat =
		hoverAnims.getOrPut(key) { AnimatedFloat(0f, UiTokens.HOVER_SPEED) }

	private fun maxCategoryScroll(count: Int): Float {
		if (count <= 0) return 0f
		val totalH = count * layout.navRowHeight + (count - 1) * layout.navRowGap
		return (totalH - layout.featuresViewportRect.height).coerceAtLeast(0f)
	}

	private fun clampCategoryScroll(count: Int) {
		categoryScrollOffset = categoryScrollOffset.coerceIn(0f, maxCategoryScroll(count))
	}

	private fun categoryRowRect(index: Int): Rect {
		val vp = layout.featuresViewportRect
		val y = vp.y + index * (layout.navRowHeight + layout.navRowGap) - categoryScrollOffset
		return UiTokens.snapRectToPixels(vp.x, y, vp.width, layout.navRowHeight)
	}

	private fun resolveRouteRowRect(route: HubRoute, categories: List<FeatureCategory>): Rect? = when (route) {
		HubRoute.Overview -> layout.overviewRowRect
		HubRoute.Personalization -> layout.personalizationRowRect
		is HubRoute.Category -> {
			val idx = categories.indexOf(route.category)
			if (idx >= 0) categoryRowRect(idx) else layout.overviewRowRect
		}
		is HubRoute.FeatureDetail -> {
			val cat = FeatureRegistry.findById(route.featureId)?.meta?.category
			val idx = if (cat != null) categories.indexOf(cat) else -1
			if (idx >= 0) categoryRowRect(idx) else layout.overviewRowRect
		}
	}

	fun render(
		ctx: UiContext,
		playerName: String,
		alphaMul: Float,
		isFrosted: Boolean,
		sideMatMode: Int,
	) {
		val r = ctx.renderer
		val t = ctx.theme
		val wRad = t.windowRadius
		val sidebarRect = layout.sidebarRect
		val allFeatures = FeatureRegistry.all()
		val categories = FeatureRegistry.activeCategories()
		clampCategoryScroll(categories.size)

		// 1. 通透玻璃侧栏底板与右边界微线
		r.pushScissor(sidebarRect)
		if (isFrosted) {
			r.drawFrostedRect(sidebarRect.x, sidebarRect.y, sidebarRect.width + wRad, sidebarRect.height, wRad, t.sidebarBg, alphaMul, sideMatMode)
		} else {
			r.drawSquircleRect(sidebarRect.x, sidebarRect.y, sidebarRect.width + wRad, sidebarRect.height, wRad, ColorUtil.multiplyAlpha(t.sidebarBg, alphaMul))
		}
		r.popScissor()

		r.drawHairline(sidebarRect.right, sidebarRect.y + 1f, 1f, sidebarRect.height - 2f, ColorUtil.multiplyAlpha(t.separator, alphaMul * 0.9f))

		val sidePad = UiTokens.SIDEBAR_PAD
		val sideInnerW = sidebarRect.width - sidePad * 2f
		val boxX = sidebarRect.x + sidePad
		// 严格遵循设计规范：全侧栏唯一双铅垂基准轴 (+12.5 / +24.5)
		val axisIconCx = boxX + 12.5f
		val axisTextX = boxX + 24.5f
		val sideItemRad = t.controlRadius

		// 2. 左上角标头（与右侧顶栏中心线绝对水平齐平）
		val headerCy = layout.windowRect.y + UiTokens.TOPBAR_H * 0.5f
		r.drawIcon(UiIcon.SPARKLE, axisIconCx, headerCy, 11.5f, ColorUtil.multiplyAlpha(t.accent, alphaMul))
		r.drawStyledText(
			ctx.ellipsize(I18n.tr("fancyminecraft.app.title"), sidebarRect.right - axisTextX - sidePad),
			axisTextX,
			headerCy - r.styledLineHeight(TextStyle.HEADLINE) * 0.5f,
			TextStyle.HEADLINE,
			ColorUtil.multiplyAlpha(t.textPrimary, alphaMul),
		)

		// 3. 全局跨级搜索框
		searchField.render(ctx)

		// 4. 轻量玩家信息条
		val idRect = layout.profileRowRect
		val initial = playerName.firstOrNull()?.uppercaseChar()?.toString()
			?: I18n.tr("fancyminecraft.app.default_player").firstOrNull()?.uppercaseChar()?.toString()
			?: "F"
		val avR = if (idRect.height < 28f) 6.8f else 7.6f
		r.drawCircle(axisIconCx, idRect.centerY, avR, ColorUtil.multiplyAlpha(t.accent, alphaMul))
		r.drawCenteredStyledText(
			initial,
			axisIconCx,
			idRect.centerY - r.styledLineHeight(TextStyle.CAPTION) * 0.5f,
			TextStyle.CAPTION,
			ColorUtil.multiplyAlpha(0xFFFFFFFF.toInt(), alphaMul),
		)

		val infoW = (idRect.right - axisTextX - 6f).coerceAtLeast(24f)
		val nameH = r.styledLineHeight(TextStyle.BODY_MEDIUM)
		val subH = r.styledLineHeight(TextStyle.CAPTION)
		val infoGap = if (idRect.height < 28f) 1.0f else 1.5f
		val infoTop = idRect.y + (idRect.height - (nameH + infoGap + subH)) * 0.5f
		val enabledCount = allFeatures.count { it.enabled }
		val subtitle = I18n.tr("fancyminecraft.app.profile_subtitle", enabledCount, allFeatures.size)
		r.drawStyledText(ctx.ellipsize(playerName, infoW), axisTextX, infoTop, TextStyle.BODY_MEDIUM, ColorUtil.multiplyAlpha(t.textPrimary, alphaMul))
		r.drawStyledText(ctx.ellipsize(subtitle, infoW), axisTextX, infoTop + nameH + infoGap, TextStyle.CAPTION, ColorUtil.multiplyAlpha(t.textSecondary, alphaMul))
		r.drawHairline(boxX + 4f, idRect.bottom + 2.5f, sideInnerW - 8f, 1f, ColorUtil.multiplyAlpha(t.separator, alphaMul * 0.65f))

		// 5. 柔和微光玻璃选中胶囊 + 左侧 2.2px 精巧强调色细条（零高饱和大色块）
		val targetRect = resolveRouteRowRect(activeSidebarRoute, categories) ?: layout.overviewRowRect
		if (!indicatorInitialized) {
			indicatorYSpring.snap(targetRect.y)
			indicatorInitialized = true
		}
		indicatorYSpring.setTarget(targetRect.y)
		val smoothIndY = indicatorYSpring.update(ctx.deltaSeconds, ctx.reducedMotion)
		val selSettled = abs(smoothIndY - targetRect.y) < 0.08f
		val selPillBg = if (t.lightTheme) {
			ColorUtil.withAlpha(ColorUtil.mix(t.controlSurface, t.accent, 0.07f), 174)
		} else {
			ColorUtil.withAlpha(ColorUtil.mix(t.controlSurface, t.accent, 0.13f), 140)
		}
		val selPillBorder = ColorUtil.withAlpha(t.accent, if (t.lightTheme) 42 else 62)
		val selAccent = if (t.lightTheme) t.accent else ColorUtil.mix(t.accent, 0xFFFFFFFF.toInt(), 0.22f)

		val indVisible = when (activeSidebarRoute) {
			is HubRoute.Category -> smoothIndY + targetRect.height >= layout.featuresViewportRect.y && smoothIndY <= layout.featuresViewportRect.bottom
			else -> true
		}
		if (indVisible) {
			UiTokens.drawControlSurface(
				r = r,
				x = targetRect.x,
				y = smoothIndY,
				w = targetRect.width,
				h = targetRect.height,
				radius = sideItemRad,
				fillArgb = ColorUtil.multiplyAlpha(selPillBg, alphaMul),
				borderArgb = ColorUtil.multiplyAlpha(selPillBorder, alphaMul),
				thickness = UiTokens.BORDER_HAIRLINE,
				litBorder = false,
				elevated = false,
				theme = t,
				shadowAlphaMul = 0f,
				snapPixels = selSettled,
			)
			val barH = (targetRect.height * 0.48f).coerceIn(9f, 12.5f)
			val barY = smoothIndY + (targetRect.height - barH) * 0.5f
			r.drawRoundedRect(
				targetRect.x + 2.5f,
				barY,
				2.2f,
				barH,
				1.1f,
				ColorUtil.multiplyAlpha(selAccent, alphaMul * 0.92f),
			)
		}

		// 6. 顶部固定项：「总览」
		renderNavRow(
			ctx = ctx,
			key = "overview",
			rect = layout.overviewRowRect,
			icon = UiIcon.COMPONENTS,
			label = I18n.tr("fancyminecraft.nav.overview"),
			selected = activeSidebarRoute == HubRoute.Overview,
			selAccent = selAccent,
			axisIconCx = axisIconCx,
			axisTextX = axisTextX,
			alphaMul = alphaMul,
			trailingCount = null,
		)

		// 中部一级领域分隔线
		r.drawHairline(boxX + 4f, layout.featuresSeparatorY, sideInnerW - 8f, 1f, ColorUtil.multiplyAlpha(t.separator, alphaMul * 0.55f))

		// 7. 中部一级领域导航（仅渲染含已注册功能的非空领域，永不随功能数量膨胀）
		val vp = layout.featuresViewportRect
		val needClip = maxCategoryScroll(categories.size) > 0.5f
		if (needClip) r.pushScissor(vp)
		for ((i, category) in categories.withIndex()) {
			val rr = categoryRowRect(i)
			if (rr.bottom < vp.y - 2f || rr.y > vp.bottom + 2f) continue
			val isSel = activeSidebarRoute == HubRoute.Category(category)
			val catCount = FeatureRegistry.byCategory(category).size
			renderNavRow(
				ctx = ctx,
				key = "category:${category.name}",
				rect = rr,
				icon = category.icon,
				label = I18n.tr(category.labelKey),
				selected = isSel,
				selAccent = selAccent,
				axisIconCx = axisIconCx,
				axisTextX = axisTextX,
				alphaMul = alphaMul,
				trailingCount = catCount,
			)
		}
		if (needClip) r.popScissor()

		// 8. 底部固定项：「个性化」
		r.drawHairline(boxX + 4f, layout.personalizationSeparatorY, sideInnerW - 8f, 1f, ColorUtil.multiplyAlpha(t.separator, alphaMul * 0.55f))
		renderNavRow(
			ctx = ctx,
			key = "personalization",
			rect = layout.personalizationRowRect,
			icon = UiIcon.APPEARANCE,
			label = I18n.tr("fancyminecraft.nav.personalization"),
			selected = activeSidebarRoute == HubRoute.Personalization,
			selAccent = selAccent,
			axisIconCx = axisIconCx,
			axisTextX = axisTextX,
			alphaMul = alphaMul,
			trailingCount = null,
		)

		// 9. 底部轻量无框状态脚注（矮屏自动隐藏确保零重叠）
		if (layout.showSidebarFooter) {
			val footRect = layout.footerRowRect
			r.drawHairline(boxX + 4f, footRect.y - 3f, sideInnerW - 8f, 1f, ColorUtil.multiplyAlpha(t.separator, alphaMul * 0.55f))
			val fSubH = r.styledLineHeight(TextStyle.CAPTION)
			val fGap = 1.8f
			val fTop = footRect.y + (footRect.height - (fSubH * 2f + fGap)) * 0.5f
			val footTextW = (footRect.right - axisTextX - 4f).coerceAtLeast(24f)
			r.drawCircle(axisIconCx, footRect.centerY, 2.5f, ColorUtil.multiplyAlpha(t.success, alphaMul))
			r.drawStyledText(ctx.ellipsize(I18n.tr("fancyminecraft.app.footer_status"), footTextW), axisTextX, fTop, TextStyle.CAPTION, ColorUtil.multiplyAlpha(t.textSecondary, alphaMul))
			r.drawStyledText(ctx.ellipsize(I18n.tr("fancyminecraft.app.footer_hotkey"), footTextW), axisTextX, fTop + fSubH + fGap, TextStyle.CAPTION, ColorUtil.multiplyAlpha(t.textMuted, alphaMul))
		}
	}

	private fun renderNavRow(
		ctx: UiContext,
		key: String,
		rect: Rect,
		icon: UiIcon,
		label: String,
		selected: Boolean,
		selAccent: Int,
		axisIconCx: Float,
		axisTextX: Float,
		alphaMul: Float,
		trailingCount: Int?,
	) {
		val r = ctx.renderer
		val t = ctx.theme
		val isHover = !selected && ctx.pointerAllowed && rect.contains(ctx.mouseX, ctx.mouseY)
		val anim = hoverAnimFor(key)
		anim.setTarget(if (isHover) 1f else 0f)
		val hp = anim.update(ctx.deltaSeconds, ctx.reducedMotion).coerceIn(0f, 1f)
		if (hp > 0.02f) {
			val hoverBg = if (t.lightTheme) {
				ColorUtil.withAlpha(0xFF0F172A.toInt(), (14 * hp).toInt())
			} else {
				ColorUtil.withAlpha(0xFFFFFFFF.toInt(), (18 * hp).toInt())
			}
			r.drawSquircleRect(rect.x, rect.y, rect.width, rect.height, t.controlRadius, ColorUtil.multiplyAlpha(hoverBg, alphaMul))
		}

		val iconCol = if (selected) selAccent else ColorUtil.mix(t.textSecondary, t.textPrimary, 0.35f + 0.65f * hp)
		r.drawIcon(icon, axisIconCx, rect.centerY, UiTokens.ICON_MD, ColorUtil.multiplyAlpha(iconCol, alphaMul))

		val countText = trailingCount?.toString()
		val countW = if (countText != null) r.styledTextWidth(countText, TextStyle.CAPTION) + 10f else 6f
		val fg = if (selected) t.textPrimary else ColorUtil.mix(t.textSecondary, t.textPrimary, 0.82f + 0.18f * hp)
		// 仅持久化选中态使用 BODY_MEDIUM；未选中悬停恒保持 BODY 绝不引起字形偏移
		val navStyle = if (selected) TextStyle.BODY_MEDIUM else TextStyle.BODY
		val lineH = r.styledLineHeight(navStyle)
		r.drawStyledText(
			ctx.ellipsize(label, (rect.right - axisTextX - countW).coerceAtLeast(24f)),
			axisTextX,
			rect.y + (rect.height - lineH) * 0.5f,
			navStyle,
			ColorUtil.multiplyAlpha(fg, alphaMul),
		)

		if (countText != null) {
			val capH = r.styledLineHeight(TextStyle.CAPTION)
			val numW = r.styledTextWidth(countText, TextStyle.CAPTION)
			val numCol = if (selected) ColorUtil.mix(t.textSecondary, selAccent, 0.45f) else t.textMuted
			r.drawStyledText(
				countText,
				rect.right - 7f - numW,
				rect.y + (rect.height - capH) * 0.5f,
				TextStyle.CAPTION,
				ColorUtil.multiplyAlpha(numCol, alphaMul * 0.88f),
			)
		}
	}

	fun mouseClicked(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean {
		if (!UiInput.isLeftButton(button)) return false
		if (searchField.mouseClicked(ctx, mouseX, mouseY, button)) return true

		if (layout.overviewRowRect.contains(mouseX, mouseY)) {
			onSelectRoot(HubRoute.Overview)
			return true
		}
		if (layout.personalizationRowRect.contains(mouseX, mouseY)) {
			onSelectRoot(HubRoute.Personalization)
			return true
		}
		if (layout.featuresViewportRect.contains(mouseX, mouseY)) {
			val categories = FeatureRegistry.activeCategories()
			for ((i, category) in categories.withIndex()) {
				if (categoryRowRect(i).contains(mouseX, mouseY)) {
					onSelectRoot(HubRoute.Category(category))
					return true
				}
			}
		}
		return false
	}

	fun mouseReleased(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean =
		searchField.mouseReleased(ctx, mouseX, mouseY, button)

	fun mouseScrolled(mouseX: Double, mouseY: Double, vAmount: Double): Boolean {
		if (!layout.featuresViewportRect.contains(mouseX, mouseY)) return false
		val maxScroll = maxCategoryScroll(FeatureRegistry.activeCategories().size)
		if (maxScroll <= 0.5f) return false
		categoryScrollOffset = (categoryScrollOffset - vAmount.toFloat() * 18f).coerceIn(0f, maxScroll)
		return true
	}

	fun keyPressed(ctx: UiContext, event: KeyEvent): Boolean = searchField.keyPressed(ctx, event)

	fun charTyped(ctx: UiContext, event: CharacterEvent): Boolean = searchField.charTyped(ctx, event)
}
