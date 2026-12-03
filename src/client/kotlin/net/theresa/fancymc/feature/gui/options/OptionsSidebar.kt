package net.theresa.fancymc.feature.gui.options

import net.theresa.fancymc.animation.AnimatedFloat
import net.theresa.fancymc.animation.SpringFloat
import net.theresa.fancymc.core.Rect
import net.theresa.fancymc.core.UiContext
import net.theresa.fancymc.core.UiInput
import net.theresa.fancymc.feature.gui.shared.VanillaOptionBinder
import net.theresa.fancymc.i18n.I18n
import net.theresa.fancymc.render.ColorUtil
import net.theresa.fancymc.render.TextStyle
import net.theresa.fancymc.render.UiIcon
import net.theresa.fancymc.theme.UiTokens
import kotlin.math.abs

/**
 * 统一设置中心左侧精巧通透导航栏（宽 ~132px）。
 *
 * 包含顶部标题栏、中部 10 大分区导航（矮屏自动滚轮裁剪 + 平滑微光选中胶囊）
 * 以及底部「资源包」「FancyMinecraft」快捷入口。严格锁定 Hover 零字重偏移。
 */
internal class OptionsSidebar(
	private val onSelectTab: (OptionsTab) -> Unit,
	private val onOpenResourcePacks: () -> Unit,
	private val onOpenFancyManager: () -> Unit,
) {
	var bounds: Rect = Rect.EMPTY
		private set

	private var topbarHeight: Float = 34f
	private var navViewportRect: Rect = Rect.EMPTY
	private var shortcutSepY: Float = 0f
	private var resourcePacksRect: Rect = Rect.EMPTY
	private var fancyManagerRect: Rect = Rect.EMPTY
	private var navRowHeight: Float = 22f
	private var navRowGap: Float = 2.5f
	private var navScrollOffset: Float = 0f

	private val indicatorYSpring = SpringFloat.interactive(0f)
	private var indicatorInitialized: Boolean = false
	private val hoverAnims = HashMap<String, AnimatedFloat>()

	fun layout(sidebarRect: Rect, topH: Float, activeTab: OptionsTab) {
		bounds = sidebarRect
		topbarHeight = topH
		val sidePad = UiTokens.SIDEBAR_PAD
		val innerW = (sidebarRect.width - sidePad * 2f).coerceAtLeast(60f)
		val compact = sidebarRect.height < 320f
		navRowHeight = if (compact) 17.5f else 21f
		navRowGap = if (compact) 1.0f else 2.0f

		val shortcutRowH = if (compact) 18.5f else 21f
		val bottomY = sidebarRect.bottom - sidePad
		fancyManagerRect = UiTokens.snapRectToPixels(sidebarRect.x + sidePad, bottomY - shortcutRowH, innerW, shortcutRowH)
		resourcePacksRect = UiTokens.snapRectToPixels(sidebarRect.x + sidePad, fancyManagerRect.y - navRowGap - shortcutRowH, innerW, shortcutRowH)
		shortcutSepY = resourcePacksRect.y - 5f

		val navTop = sidebarRect.y + topH + 2f
		val navH = (shortcutSepY - 5f - navTop).coerceAtLeast(navRowHeight)
		navViewportRect = Rect(sidebarRect.x + sidePad, navTop, innerW, navH)
		clampNavScroll()
		ensureTabVisible(activeTab)
		if (indicatorInitialized) {
			indicatorYSpring.snap(navRowRect(activeTab.ordinal).y)
		}
	}

	fun ensureTabVisible(tab: OptionsTab) {
		val maxScroll = maxNavScroll()
		if (maxScroll <= 0.5f) return
		val rowTop = tab.ordinal * (navRowHeight + navRowGap)
		val rowBot = rowTop + navRowHeight
		if (rowTop < navScrollOffset) {
			navScrollOffset = rowTop.coerceIn(0f, maxScroll)
		} else if (rowBot > navScrollOffset + navViewportRect.height) {
			navScrollOffset = (rowBot - navViewportRect.height).coerceIn(0f, maxScroll)
		}
	}

	fun render(
		ctx: UiContext,
		activeTab: OptionsTab,
		isSearching: Boolean,
		alphaMul: Float,
		isFrosted: Boolean,
		sideMat: Int,
	) {
		val r = ctx.renderer
		val t = ctx.theme
		val wRad = t.windowRadius
		val sidePad = UiTokens.SIDEBAR_PAD
		val boxX = bounds.x + sidePad
		val axisIconCx = boxX + 12f
		val axisTextX = boxX + 23.5f

		r.pushScissor(bounds)
		if (isFrosted) {
			r.drawFrostedRect(bounds.x, bounds.y, bounds.width + wRad, bounds.height, wRad, t.sidebarBg, alphaMul, sideMat)
		} else {
			r.drawSquircleRect(bounds.x, bounds.y, bounds.width + wRad, bounds.height, wRad, ColorUtil.multiplyAlpha(t.sidebarBg, alphaMul))
		}
		r.popScissor()
		r.drawHairline(bounds.right, bounds.y + 1f, 1f, bounds.height - 2f, ColorUtil.multiplyAlpha(t.separator, alphaMul * 0.9f))

		// 左上角标头（与右侧顶栏中心线绝对水平齐平）
		val headerCy = bounds.y + topbarHeight * 0.5f
		r.drawIcon(UiIcon.SETTINGS, axisIconCx, headerCy, 11.2f, ColorUtil.multiplyAlpha(t.accent, alphaMul))
		val headH = r.styledLineHeight(TextStyle.HEADLINE)
		r.drawStyledText(
			ctx.ellipsize(VanillaOptionBinder.vanillaText("options.title"), (bounds.right - axisTextX - sidePad).coerceAtLeast(28f)),
			axisTextX,
			headerCy - headH * 0.5f,
			TextStyle.HEADLINE,
			ColorUtil.multiplyAlpha(t.textPrimary, alphaMul),
		)

		val selAccent = if (t.lightTheme) t.accent else ColorUtil.mix(t.accent, 0xFFFFFFFF.toInt(), 0.22f)
		val targetRect = navRowRect(activeTab.ordinal)
		if (!indicatorInitialized) {
			indicatorYSpring.snap(targetRect.y)
			indicatorInitialized = true
		}
		indicatorYSpring.setTarget(targetRect.y)
		val smoothY = indicatorYSpring.update(ctx.deltaSeconds, ctx.reducedMotion)

		// 中部 10 大分区导航（带平滑微光胶囊与 2.2px 左侧强调竖条）
		r.pushScissor(navViewportRect)
		if (!isSearching && smoothY + targetRect.height >= navViewportRect.y && smoothY <= navViewportRect.bottom) {
			val pillBg = if (t.lightTheme) ColorUtil.withAlpha(ColorUtil.mix(t.controlSurface, t.accent, 0.07f), 174)
			else ColorUtil.withAlpha(ColorUtil.mix(t.controlSurface, t.accent, 0.13f), 140)
			val pillBorder = ColorUtil.withAlpha(t.accent, if (t.lightTheme) 42 else 62)
			UiTokens.drawControlSurface(
				r = r,
				x = targetRect.x,
				y = smoothY,
				w = targetRect.width,
				h = targetRect.height,
				radius = t.controlRadius,
				fillArgb = ColorUtil.multiplyAlpha(pillBg, alphaMul),
				borderArgb = ColorUtil.multiplyAlpha(pillBorder, alphaMul),
				thickness = UiTokens.BORDER_HAIRLINE,
				litBorder = false,
				elevated = false,
				theme = t,
				shadowAlphaMul = 0f,
				snapPixels = abs(smoothY - targetRect.y) < 0.08f,
			)
			val barH = (targetRect.height * 0.48f).coerceIn(8.5f, 12f)
			r.drawRoundedRect(
				targetRect.x + 2.5f,
				smoothY + (targetRect.height - barH) * 0.5f,
				2.2f,
				barH,
				1.1f,
				ColorUtil.multiplyAlpha(selAccent, alphaMul * 0.92f),
			)
		}

		for (tab in OptionsTab.entries) {
			val rr = navRowRect(tab.ordinal)
			if (rr.bottom < navViewportRect.y - 2f || rr.y > navViewportRect.bottom + 2f) continue
			renderRow(ctx, "tab:${tab.name}", rr, tab.icon, tab.sidebarLabel(), !isSearching && tab == activeTab, selAccent, axisIconCx, axisTextX, alphaMul, accentIcon = false)
		}
		r.popScissor()

		// 底部快捷入口：资源包 & FancyMinecraft
		r.drawHairline(boxX + 4f, shortcutSepY, bounds.width - sidePad * 2f - 8f, 1f, ColorUtil.multiplyAlpha(t.separator, alphaMul * 0.65f))
		renderRow(
			ctx = ctx,
			key = "shortcut:resourcepacks",
			rect = resourcePacksRect,
			icon = UiIcon.PACKAGE,
			label = OptionsSectionBuilders.stripEllipsis(VanillaOptionBinder.vanillaText("options.resourcepack")),
			selected = false,
			selAccent = selAccent,
			axisIconCx = axisIconCx,
			axisTextX = axisTextX,
			alphaMul = alphaMul,
			accentIcon = false,
		)
		renderRow(
			ctx = ctx,
			key = "shortcut:fancymc",
			rect = fancyManagerRect,
			icon = UiIcon.SPARKLE,
			label = I18n.tr("fancyminecraft.app.title"),
			selected = false,
			selAccent = selAccent,
			axisIconCx = axisIconCx,
			axisTextX = axisTextX,
			alphaMul = alphaMul,
			accentIcon = true,
		)
	}

	private fun renderRow(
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
		accentIcon: Boolean,
	) {
		val r = ctx.renderer
		val t = ctx.theme
		val isHover = !selected && ctx.pointerAllowed && rect.contains(ctx.mouseX, ctx.mouseY)
		val anim = hoverAnims.getOrPut(key) { AnimatedFloat(0f, UiTokens.HOVER_SPEED) }
		anim.setTarget(if (isHover) 1f else 0f)
		val hp = anim.update(ctx.deltaSeconds, ctx.reducedMotion).coerceIn(0f, 1f)
		if (hp > 0.02f) {
			val hoverBg = if (t.lightTheme) ColorUtil.withAlpha(0xFF0F172A.toInt(), (14 * hp).toInt())
			else ColorUtil.withAlpha(0xFFFFFFFF.toInt(), (18 * hp).toInt())
			r.drawSquircleRect(rect.x, rect.y, rect.width, rect.height, t.controlRadius, ColorUtil.multiplyAlpha(hoverBg, alphaMul))
		}
		val iconCol = when {
			selected || accentIcon -> selAccent
			else -> ColorUtil.mix(t.textSecondary, t.textPrimary, 0.35f + 0.65f * hp)
		}
		r.drawIcon(icon, axisIconCx, rect.centerY, UiTokens.ICON_SM, ColorUtil.multiplyAlpha(iconCol, alphaMul))
		// 严格锁定 Hover 零字重偏移：仅持久选中为 BODY_MEDIUM，未选中悬停恒保持 BODY
		val style = if (selected) TextStyle.BODY_MEDIUM else TextStyle.BODY
		val lineH = r.styledLineHeight(style)
		val fg = if (selected) t.textPrimary else ColorUtil.mix(t.textSecondary, t.textPrimary, 0.80f + 0.20f * hp)
		r.drawStyledText(
			ctx.ellipsize(label, (rect.right - axisTextX - 5f).coerceAtLeast(24f)),
			axisTextX,
			rect.y + (rect.height - lineH) * 0.5f,
			style,
			ColorUtil.multiplyAlpha(fg, alphaMul),
		)
	}

	fun mouseClicked(mouseX: Double, mouseY: Double, button: Int): Boolean {
		if (!UiInput.isLeftButton(button)) return false
		if (navViewportRect.contains(mouseX, mouseY)) {
			for (tab in OptionsTab.entries) {
				if (navRowRect(tab.ordinal).contains(mouseX, mouseY)) {
					onSelectTab(tab)
					return true
				}
			}
		}
		if (resourcePacksRect.contains(mouseX, mouseY)) {
			onOpenResourcePacks()
			return true
		}
		if (fancyManagerRect.contains(mouseX, mouseY)) {
			onOpenFancyManager()
			return true
		}
		return false
	}

	fun mouseScrolled(mouseX: Double, mouseY: Double, vAmount: Double): Boolean {
		if (!navViewportRect.contains(mouseX, mouseY)) return false
		val maxS = maxNavScroll()
		if (maxS <= 0.5f) return false
		navScrollOffset = (navScrollOffset - vAmount.toFloat() * 18f).coerceIn(0f, maxS)
		return true
	}

	private fun maxNavScroll(): Float {
		val count = OptionsTab.entries.size
		val totalH = count * navRowHeight + (count - 1) * navRowGap
		return (totalH - navViewportRect.height).coerceAtLeast(0f)
	}

	private fun clampNavScroll() {
		navScrollOffset = navScrollOffset.coerceIn(0f, maxNavScroll())
	}

	private fun navRowRect(index: Int): Rect {
		val y = navViewportRect.y + index * (navRowHeight + navRowGap) - navScrollOffset
		return UiTokens.snapRectToPixels(navViewportRect.x, y, navViewportRect.width, navRowHeight)
	}
}
