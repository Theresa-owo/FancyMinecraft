package net.theresa.fancymc.hub

import net.minecraft.client.input.KeyEvent
import net.theresa.fancymc.components.FancyBadge
import net.theresa.fancymc.components.FancyButton
import net.theresa.fancymc.core.Rect
import net.theresa.fancymc.core.UiContext
import net.theresa.fancymc.i18n.I18n
import net.theresa.fancymc.render.ColorUtil
import net.theresa.fancymc.render.TextStyle
import net.theresa.fancymc.render.UiIcon
import net.theresa.fancymc.theme.ThemeManager
import net.theresa.fancymc.theme.UiTokens

/**
 * 管理系统右侧悬浮毛玻璃顶栏组件。
 *
 * 严格遵循设计规范第 01、02、05 章：
 * - 高度锁定 `UiTokens.TOPBAR_H (32px)`，右侧三控件等高 `20px`、间距 `6px`、距窗角 `6px`；
 * - 关闭按钮为物理像素严格等边的 `20×20` 圆角正方形；
 * - 向下滚动激活顶栏微色温层时，严格使用与主窗体同半径的 `drawSquircleRect` 裁剪绘制，100% 保护窗体右上角 `12px` 连续圆角。
 */
class HubTopbar(
	private val onThemeClick: (anchor: Rect) -> Unit,
	private val onCloseClick: () -> Unit,
) {
	private var bounds: Rect = Rect.EMPTY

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

	fun render(ctx: UiContext, titleText: String, alphaMul: Float, scrollP: Float) {
		val r = ctx.renderer
		val t = ctx.theme
		val wRad = t.windowRadius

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

		val maxTitleW = (fpsBadge.bounds.x - bounds.x - 22f).coerceAtLeast(48f)
		val titleLineH = r.styledLineHeight(TextStyle.HEADLINE)
		r.drawStyledText(
			ctx.ellipsize(titleText, maxTitleW),
			bounds.x + UiTokens.PAGE_PAD_X,
			bounds.y + (bounds.height - titleLineH) * 0.5f,
			TextStyle.HEADLINE,
			ColorUtil.multiplyAlpha(t.textPrimary, alphaMul),
		)

		fpsBadge.alphaMultiplier = alphaMul
		themeToggleBtn.alphaMultiplier = alphaMul
		closeBtn.alphaMultiplier = alphaMul

		fpsBadge.render(ctx)
		themeToggleBtn.render(ctx)
		closeBtn.render(ctx)
	}

	fun contains(mouseX: Double, mouseY: Double): Boolean = bounds.contains(mouseX, mouseY)

	fun mouseClicked(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean {
		if (closeBtn.mouseClicked(ctx, mouseX, mouseY, button)) return true
		if (themeToggleBtn.mouseClicked(ctx, mouseX, mouseY, button)) return true
		// 顶栏空白区域直接吸收点击，绝不误触滚入顶栏玻璃背后的控件
		if (bounds.contains(mouseX, mouseY)) {
			ctx.clearFocus()
			return true
		}
		return false
	}

	fun mouseReleased(ctx: UiContext, mouseX: Double, mouseY: Double, button: Int): Boolean {
		var handled = false
		handled = closeBtn.mouseReleased(ctx, mouseX, mouseY, button) || handled
		handled = themeToggleBtn.mouseReleased(ctx, mouseX, mouseY, button) || handled
		return handled
	}

	fun keyPressed(ctx: UiContext, event: KeyEvent): Boolean =
		themeToggleBtn.keyPressed(ctx, event)
}
