package net.theresa.fancymc.components

import net.theresa.fancymc.core.UiContext
import net.theresa.fancymc.core.UiNode
import net.theresa.fancymc.render.ColorUtil
import net.theresa.fancymc.render.TextStyle
import net.theresa.fancymc.theme.UiTokens

/**
 * 桌面级精巧状态胶囊徽标（工具栏模式下与 [FancyButton] 100% 共享 [UiTokens.drawControlSurface] 表面、圆角与整像素边界）。
 */
class FancyBadge(
	var text: String = "",
	var customColor: Int? = null,
	var filled: Boolean = false,
	var toolbarStyle: Boolean = false,
	var showStatusDot: Boolean = false,
	var alphaMultiplier: Float = 1f,
) : UiNode() {
	init {
		preferredHeight = UiTokens.CONTROL_H
	}

	override fun measureHeight(availableWidth: Float): Float = preferredHeight

	override fun measureNaturalWidth(): Float {
		val textW = if (toolbarStyle) FancyButton.estimateBodyWidth(text) else FancyButton.estimateCaptionWidth(text)
		val dotExtra = if (showStatusDot) 9.5f else 0f
		return (textW + dotExtra + 17f).coerceIn(46f, 136f)
	}

	override fun onRender(ctx: UiContext) {
		if (text.isEmpty()) return
		val r = ctx.renderer
		val t = ctx.theme
		val alphaMul = alphaMultiplier.coerceIn(0f, 1f)
		val base = customColor ?: t.accent
		val style = if (toolbarStyle) TextStyle.BODY else TextStyle.CAPTION
		val dotExtra = if (showStatusDot) 9.5f else 0f
		val textW = r.styledTextWidth(text, style)
		val radius = t.controlRadius

		if (toolbarStyle) {
			// 只读顶栏遥测胶囊：同色相柔和底色 + 高对比同色系文字（杜绝灰色暗块或彩色底配灰字），无外框与阴影噪音
			val box = UiTokens.snapRectToPixels(bounds.x, bounds.y, bounds.width, bounds.height.coerceAtMost(UiTokens.CONTROL_H))
			val slotBg = ColorUtil.withAlpha(base, if (t.lightTheme) 22 else 28)
			r.drawSquircleRect(box.x, box.y, box.width, box.height, radius, ColorUtil.multiplyAlpha(slotBg, alphaMul))

			val lineH = r.styledLineHeight(style)
			val ty = box.y + (box.height - lineH) * 0.5f
			// 保持任意语义色相纯正且高对比度（摒弃硬编码混绿，使蓝色/琥珀/绿色状态均准确保真）
			val rawFg = if (t.lightTheme) {
				ColorUtil.mix(base, 0xFF0F172A.toInt(), 0.42f)
			} else {
				ColorUtil.mix(base, 0xFFFFFFFF.toInt(), 0.42f)
			}
			val fg = ColorUtil.multiplyAlpha(rawFg, alphaMul)
			if (showStatusDot) {
				val contentW = dotExtra + textW
				val startX = box.x + (box.width - contentW) * 0.5f
				r.drawCircle(startX + 2.4f, box.centerY, 2.4f, ColorUtil.multiplyAlpha(base, alphaMul))
				r.drawStyledText(text, startX + dotExtra, ty, style, fg, shadow = false)
			} else {
				r.drawCenteredStyledText(text, box.centerX, ty, style, fg, shadow = false)
			}
			return
		}

		val padX = 7.5f
		val w = (textW + dotExtra + padX * 2f).coerceAtMost(bounds.width)
		val h = bounds.height.coerceAtMost(UiTokens.CONTROL_H)
		val bx = bounds.x + (bounds.width - w).coerceAtLeast(0f)
		val by = bounds.y + (bounds.height - h) * 0.5f

		val bg = if (filled) base else ColorUtil.withAlpha(base, if (t.lightTheme) 26 else 40)
		val fg = if (filled) {
			ColorUtil.bestForeground(base)
		} else if (t.lightTheme) {
			ColorUtil.mix(base, 0xFF0F172A.toInt(), 0.26f)
		} else {
			ColorUtil.mix(base, 0xFFFFFFFF.toInt(), 0.40f)
		}
		r.drawSquircleRect(bx, by, w, h, radius, ColorUtil.multiplyAlpha(bg, alphaMul))

		val lineH = r.styledLineHeight(style)
		val ty = by + (h - lineH) * 0.5f
		if (showStatusDot) {
			val contentW = dotExtra + textW
			val startX = bx + (w - contentW) * 0.5f
			val dotCol = if (filled) fg else base
			r.drawCircle(startX + 2.2f, by + h * 0.5f, 2.2f, ColorUtil.multiplyAlpha(dotCol, alphaMul))
			r.drawStyledText(text, startX + dotExtra, ty, style, ColorUtil.multiplyAlpha(fg, alphaMul), shadow = false)
		} else {
			r.drawCenteredStyledText(text, bx + w * 0.5f, ty, style, ColorUtil.multiplyAlpha(fg, alphaMul), shadow = false)
		}
	}
}
