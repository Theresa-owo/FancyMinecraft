package net.theresa.fancymc.hub

import net.minecraft.client.input.KeyEvent
import net.theresa.fancymc.animation.AnimatedFloat
import net.theresa.fancymc.components.FancyBadge
import net.theresa.fancymc.components.FancyButton
import net.theresa.fancymc.core.Rect
import net.theresa.fancymc.core.UiContext
import net.theresa.fancymc.core.UiInput
import net.theresa.fancymc.i18n.I18n
import net.theresa.fancymc.render.ColorUtil
import net.theresa.fancymc.render.TextStyle
import net.theresa.fancymc.render.UiIcon
import net.theresa.fancymc.theme.ThemeManager
import net.theresa.fancymc.theme.UiTokens

/**
 * 管理系统右侧悬浮毛玻璃动态面包屑顶栏。
 *
 * 严格遵循设计规范与多级导航架构：
 * - 第 1 层（`breadcrumbs.size <= 1`）：仅展示清晰克制的 `HEADLINE` 页面标题；
 * - 第 2/3/N 层（`breadcrumbs.size > 1`）：左侧平滑浮现无框返回图标钮 `←` + 可点击多级面包屑（如 `画面 / 界面 / 标题屏幕`），点击任意祖先段即刻返回该层；
 * - 所有悬停反馈均严格锁定字重，杜绝文字抖动。
 */
class HubTopbar(
	private val onThemeClick: (anchor: Rect) -> Unit,
	private val onCloseClick: () -> Unit,
	private val onBackClick: () -> Unit = {},
	private val onBreadcrumbClick: (Int) -> Unit = {},
) {
	private data class CrumbHit(
		val index: Int,
		val rect: Rect,
	)

	private var bounds: Rect = Rect.EMPTY
	private var backBtnRect: Rect = Rect.EMPTY
	private var canPop: Boolean = false
	private val backHoverAnim = AnimatedFloat(0f, UiTokens.HOVER_SPEED)
	private val backPressAnim = AnimatedFloat(0f, UiTokens.PRESS_SPEED)
	private var pressingBack = false
	private val crumbHits = ArrayList<CrumbHit>(4)
	private val crumbHoverAnims = HashMap<Int, AnimatedFloat>()

	private val fpsBadge = FancyBadge(
		text = I18n.tr("fancyminecraft.app.fps_badge", 60),
		customColor = ThemeManager.current.success,
		filled = false,
		toolbarStyle = true,
		showStatusDot = true,
	)

	private val themeToggleBtn: FancyButton = FancyButton(
		text = ThemeManager.target.localizedName(),
		variant = FancyButton.Variant.PLAIN,
		leadingIcon = UiIcon.APPEARANCE,
	).apply {
		tooltip = I18n.tr("fancyminecraft.app.tooltip_theme")
		onClick = { onThemeClick(this.bounds) }
	}

	private val closeBtn = FancyButton(
		text = "",
		variant = FancyButton.Variant.PLAIN,
		leadingIcon = UiIcon.CLOSE_X,
		hoverDanger = true,
		onClick = onCloseClick,
	)

	fun layout(topbarRect: Rect) {
		bounds = topbarRect
		if (topbarRect.isEmpty) return
		val btnH = UiTokens.CONTROL_H
		val btnY = topbarRect.y + (topbarRect.height - btnH) * 0.5f
		val gap = 6f
		val closeSize = UiTokens.CONTROL_H

		backBtnRect = UiTokens.snapRectToPixels(topbarRect.x + UiTokens.PAGE_PAD_X - 4f, btnY, btnH, btnH)

		val closeRect = UiTokens.snapRectToPixels(topbarRect.right - UiTokens.WINDOW_CORNER_PAD - closeSize, btnY, closeSize, closeSize)
		closeBtn.layout(closeRect)

		val themeW = themeToggleBtn.measureNaturalWidth().coerceIn(46f, 96f)
		val themeRect = UiTokens.snapRectToPixels(closeRect.x - gap - themeW, btnY, themeW, btnH)
		themeToggleBtn.layout(themeRect)

		val badgeW = fpsBadge.measureNaturalWidth().coerceIn(66f, 96f)
		val badgeRect = UiTokens.snapRectToPixels(themeRect.x - gap - badgeW, btnY, badgeW, btnH)
		fpsBadge.layout(badgeRect)
	}

	fun refreshLocalizedLabels() {
		themeToggleBtn.text = ThemeManager.target.localizedName()
		themeToggleBtn.tooltip = I18n.tr("fancyminecraft.app.tooltip_theme")
		layout(bounds)
	}

	fun updateMetrics(fps: Int) {
		val desiredFps = I18n.tr("fancyminecraft.app.fps_badge", fps)
		var needsLayout = false
		if (fpsBadge.text.length != desiredFps.length) needsLayout = true
		fpsBadge.text = desiredFps
		fpsBadge.customColor = if (fps >= 120) ThemeManager.current.success else ThemeManager.current.accent

		val desiredTheme = ThemeManager.target.localizedName()
		if (themeToggleBtn.text != desiredTheme) {
			themeToggleBtn.text = desiredTheme
			needsLayout = true
		}
		if (needsLayout) {
			layout(bounds)
		}
	}

	fun render(
		ctx: UiContext,
		breadcrumbs: List<BreadcrumbSegment>,
		alphaMul: Float,
		scrollP: Float,
	) {
		val r = ctx.renderer
		val t = ctx.theme
		val wRad = t.windowRadius
		canPop = breadcrumbs.size > 1
		crumbHits.clear()

		// 向下滚动时仅使用与窗体同半径的超椭圆微色温与柔和解析微影，100% 保护右上角 12px 连续圆角
		if (scrollP > 0.01f) {
			r.pushScissor(bounds)
			val surfaceTintAlpha = ((if (t.lightTheme) 96 else 84) * scrollP * alphaMul).toInt()
			if (surfaceTintAlpha > 1) {
				r.drawSquircleRect(
					bounds.x - wRad,
					bounds.y,
					bounds.width + wRad,
					bounds.height + wRad,
					wRad,
					ColorUtil.withAlpha(t.topbarBg, surfaceTintAlpha),
				)
			}
			r.popScissor()

			val shadowAlpha = ((if (t.lightTheme) 15 else 38) * scrollP * alphaMul).toInt()
			if (shadowAlpha > 1) {
				r.pushScissor(Rect(bounds.x, bounds.bottom, (bounds.width - 1f).coerceAtLeast(1f), 7f))
				r.drawShadow(
					bounds.x - 10f,
					bounds.y + 0.8f,
					bounds.width + 20f,
					bounds.height,
					0f,
					5.2f,
					ColorUtil.withAlpha(t.shadow, shadowAlpha),
				)
				r.popScissor()
			}
		}

		val sepAlpha = alphaMul * (0.06f + 0.86f * scrollP)
		if (sepAlpha > 0.02f) {
			r.drawHairline(bounds.x, bounds.bottom, bounds.width - 1f, 1f, ColorUtil.multiplyAlpha(t.separator, sepAlpha))
		}

		val rightLimit = (fpsBadge.bounds.x - 10f).coerceAtLeast(bounds.x + 80f)
		val titleLineH = r.styledLineHeight(TextStyle.HEADLINE)

		if (breadcrumbs.size <= 1) {
			val titleText = breadcrumbs.firstOrNull()?.label ?: ""
			val maxTitleW = (rightLimit - (bounds.x + UiTokens.PAGE_PAD_X)).coerceAtLeast(48f)
			val scaledMax = maxTitleW * (TextStyle.BODY.ptScale / TextStyle.HEADLINE.ptScale)
			r.drawStyledText(
				ctx.ellipsize(titleText, scaledMax),
				bounds.x + UiTokens.PAGE_PAD_X,
				bounds.y + (bounds.height - titleLineH) * 0.5f,
				TextStyle.HEADLINE,
				ColorUtil.multiplyAlpha(t.textPrimary, alphaMul),
			)
		} else {
			// 1. 左侧精巧无框返回按钮（←）
			val hoverBack = ctx.pointerAllowed && backBtnRect.contains(ctx.mouseX, ctx.mouseY)
			if (hoverBack) {
				ctx.overlays.requestTooltip(I18n.tr("fancyminecraft.nav.back"), backBtnRect.centerX, backBtnRect.bottom)
			}
			backHoverAnim.setTarget(if (hoverBack) 1f else 0f)
			val bhp = backHoverAnim.update(ctx.deltaSeconds, ctx.reducedMotion).coerceIn(0f, 1f)
			backPressAnim.setTarget(if (pressingBack && hoverBack) 1f else 0f)
			val bpp = backPressAnim.update(ctx.deltaSeconds, ctx.reducedMotion).coerceIn(0f, 1f)
			if (bhp > 0.02f || bpp > 0.02f) {
				val baseAlpha = (if (t.lightTheme) 15 else 22) * bhp + (if (t.lightTheme) 12 else 14) * bpp
				val fillCol = if (t.lightTheme) {
					ColorUtil.withAlpha(0xFF0F172A.toInt(), baseAlpha.toInt())
				} else {
					ColorUtil.withAlpha(0xFFFFFFFF.toInt(), baseAlpha.toInt())
				}
				r.drawSquircleRect(
					backBtnRect.x,
					backBtnRect.y,
					backBtnRect.width,
					backBtnRect.height,
					t.controlRadius,
					ColorUtil.multiplyAlpha(fillCol, alphaMul),
				)
			}
			val arrowCol = ColorUtil.mix(t.textSecondary, t.textPrimary, 0.30f + 0.70f * bhp)
			r.drawIcon(UiIcon.ARROW_LEFT, backBtnRect.centerX, backBtnRect.centerY, 10.2f, ColorUtil.multiplyAlpha(arrowCol, alphaMul))

			// 2. 多级可点击面包屑序列：祖先段（BODY 柔和灰） / 末端当前段（HEADLINE 主色）
			val bodyLineH = r.styledLineHeight(TextStyle.BODY)
			val sepText = "/"
			val sepW = r.styledTextWidth(sepText, TextStyle.CAPTION)
			val sepGap = 4.5f
			val startX = backBtnRect.right + 4f
			val availW = (rightLimit - startX).coerceAtLeast(48f)

			val currentSeg = breadcrumbs.last()
			val ancestors = breadcrumbs.dropLast(1)
			val currentW = r.styledTextWidth(currentSeg.label, TextStyle.HEADLINE)
			val ancestorWidths = ancestors.map { r.styledTextWidth(it.label, TextStyle.BODY) }
			val fullTotalW = ancestorWidths.sum() + ancestors.size * (sepW + sepGap * 2f) + currentW
			val collapseOldest = fullTotalW > availW && ancestors.size >= 2

			var cursorX = startX
			val pillH = 18f
			val pillY = bounds.y + (bounds.height - pillH) * 0.5f

			for ((idx, seg) in ancestors.withIndex()) {
				val displayLabel = if (collapseOldest && idx == 0) "…" else seg.label
				val segTextW = r.styledTextWidth(displayLabel, TextStyle.BODY)
				val maxSegAllowed = (rightLimit - cursorX - 52f).coerceAtLeast(16f)
				val shownLabel = if (segTextW > maxSegAllowed) ctx.ellipsize(displayLabel, maxSegAllowed) else displayLabel
				val actualW = r.styledTextWidth(shownLabel, TextStyle.BODY)
				val hitRect = Rect(cursorX - 3.5f, pillY, actualW + 7f, pillH)
				crumbHits.add(CrumbHit(seg.index, hitRect))

				val anim = crumbHoverAnims.getOrPut(seg.index) { AnimatedFloat(0f, UiTokens.HOVER_SPEED) }
				val isHover = ctx.pointerAllowed && hitRect.contains(ctx.mouseX, ctx.mouseY)
				anim.setTarget(if (isHover) 1f else 0f)
				val hp = anim.update(ctx.deltaSeconds, ctx.reducedMotion).coerceIn(0f, 1f)
				if (hp > 0.02f) {
					val hoverBg = if (t.lightTheme) {
						ColorUtil.withAlpha(0xFF0F172A.toInt(), (14 * hp).toInt())
					} else {
						ColorUtil.withAlpha(0xFFFFFFFF.toInt(), (20 * hp).toInt())
					}
					r.drawSquircleRect(hitRect.x, hitRect.y, hitRect.width, hitRect.height, 4.5f, ColorUtil.multiplyAlpha(hoverBg, alphaMul))
				}

				val segCol = ColorUtil.mix(t.textSecondary, t.textPrimary, hp)
				r.drawStyledText(
					shownLabel,
					cursorX,
					bounds.y + (bounds.height - bodyLineH) * 0.5f,
					TextStyle.BODY,
					ColorUtil.multiplyAlpha(segCol, alphaMul),
				)
				cursorX += actualW + sepGap

				// 分隔符 `/`
				r.drawStyledText(
					sepText,
					cursorX,
					bounds.y + (bounds.height - r.styledLineHeight(TextStyle.CAPTION)) * 0.5f,
					TextStyle.CAPTION,
					ColorUtil.multiplyAlpha(t.textMuted, alphaMul * 0.70f),
				)
				cursorX += sepW + sepGap
			}

			val remainForCurrent = (rightLimit - cursorX).coerceAtLeast(24f)
			val scaledCurrentMax = remainForCurrent * (TextStyle.BODY.ptScale / TextStyle.HEADLINE.ptScale)
			r.drawStyledText(
				ctx.ellipsize(currentSeg.label, scaledCurrentMax),
				cursorX,
				bounds.y + (bounds.height - titleLineH) * 0.5f,
				TextStyle.HEADLINE,
				ColorUtil.multiplyAlpha(t.textPrimary, alphaMul),
			)
		}

		fpsBadge.alphaMultiplier = alphaMul
		themeToggleBtn.alphaMultiplier = alphaMul
		closeBtn.alphaMultiplier = alphaMul

		fpsBadge.render(ctx)
		themeToggleBtn.render(ctx)
		closeBtn.render(ctx)
	}

	fun contains(mouseX: Double, mouseY: Double): Boolean = bounds.contains(mouseX, mouseY)

	fun mouseClicked(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean {
		if (!UiInput.isLeftButton(button)) return false
		if (closeBtn.mouseClicked(ctx, mouseX, mouseY, button)) return true
		if (themeToggleBtn.mouseClicked(ctx, mouseX, mouseY, button)) return true

		if (canPop && backBtnRect.contains(mouseX, mouseY)) {
			pressingBack = true
			return true
		}
		if (canPop) {
			for (hit in crumbHits) {
				if (hit.rect.contains(mouseX, mouseY)) {
					onBreadcrumbClick(hit.index)
					return true
				}
			}
		}

		// 顶栏空白区域直接吸收点击，绝不误触滚入顶栏玻璃背后的控件
		if (bounds.contains(mouseX, mouseY)) {
			ctx.clearFocus()
			return true
		}
		return false
	}

	fun mouseReleased(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean {
		var handled = false
		if (pressingBack && UiInput.isLeftButton(button)) {
			pressingBack = false
			if (canPop && backBtnRect.contains(mouseX, mouseY)) {
				onBackClick()
			}
			handled = true
		}
		handled = closeBtn.mouseReleased(ctx, mouseX, mouseY, button) || handled
		handled = themeToggleBtn.mouseReleased(ctx, mouseX, mouseY, button) || handled
		return handled
	}

	fun keyPressed(ctx: UiContext, event: KeyEvent): Boolean =
		themeToggleBtn.keyPressed(ctx, event)
}
